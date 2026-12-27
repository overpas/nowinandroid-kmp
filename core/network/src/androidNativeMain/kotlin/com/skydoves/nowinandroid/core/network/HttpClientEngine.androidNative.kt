/*
 * Designed and developed by 2026 skydoves (Jaewoong Eum)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(
    androidx.compose.ui.InternalComposeUiApi::class,
    io.ktor.utils.io.InternalAPI::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
)

package com.skydoves.nowinandroid.core.network

import androidx.compose.ui.internal.AndroidJni
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.callContext
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HttpMethod
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.ensureActive
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.readByteArray
import platform.android.JNIEnvVar
import platform.android.JNI_OK
import platform.android.JNI_VERSION_1_6
import platform.android.JavaVMVar
import platform.android.jobject
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext

private const val MAX_BYTES = 8 * 1024 * 1024

// Keep the process VM only. AndroidJni attaches each worker and manages its local references.
@Volatile
private var processVm: CPointer<JavaVMVar>? = null

fun installNativeHttp(vm: CPointer<JavaVMVar>) {
    processVm = vm
}

actual fun httpClientEngineFactory(): HttpClientEngineFactory<*> = NativeHttp

private object NativeHttp : HttpClientEngineFactory<HttpClientEngineConfig> {
    override fun create(block: HttpClientEngineConfig.() -> Unit): HttpClientEngine =
        AndroidGetEngine(HttpClientEngineConfig().apply(block), checkNotNull(processVm))
}

/** The app and its images use GET. Use the Android TLS provider and the app's network policy. */
private class AndroidGetEngine(override val config: HttpClientEngineConfig, private val vm: CPointer<JavaVMVar>) :
    HttpClientEngineBase("NiaAndroid") {
    override suspend fun execute(data: HttpRequestData): HttpResponseData {
        require(data.method == HttpMethod.Get)
        require(data.url.protocol == URLProtocol.HTTPS || data.url.protocol == URLProtocol.HTTP)
        val started = GMTDate()
        val context = callContext()
        return AndroidJni.withEnv {
            val address = construct("java/net/URL", "(Ljava/lang/String;)V", data.url.toString())
            val connection = call(address, "openConnection", "()Ljava/net/URLConnection;")
            try {
                void(connection, "setConnectTimeout", "(I)V", 5_000)
                void(connection, "setReadTimeout", "(I)V", 10_000)
                void(connection, "setInstanceFollowRedirects", "(Z)V", false)
                data.headers.forEach { key, values ->
                    for (value in values) {
                        void(connection, "addRequestProperty", "(Ljava/lang/String;Ljava/lang/String;)V", key, value)
                    }
                }
                val code = int(connection, "getResponseCode")
                val headers = responseHeaders(connection)
                if (int(connection, "getContentLength") > MAX_BYTES) throw IOException("Response too large")
                val input = call(
                    connection,
                    if (code >=
                        400
                    ) {
                        "getErrorStream"
                    } else {
                        "getInputStream"
                    },
                    "()Ljava/io/InputStream;",
                )
                val body = if (input == null) {
                    ByteArray(0)
                } else {
                    try {
                        val channel = static(
                            "java/nio/channels/Channels",
                            "newChannel",
                            "(Ljava/io/InputStream;)Ljava/nio/channels/ReadableByteChannel;",
                            input,
                        ) ?: throw IOException("Missing response channel")
                        readChannel(vm, channel, context)
                    } finally {
                        void(input, "close", "()V")
                    }
                }
                HttpResponseData(
                    HttpStatusCode.fromValue(code),
                    started,
                    headers,
                    HttpProtocolVersion.HTTP_1_1,
                    ByteReadChannel(body),
                    context,
                )
            } finally {
                void(connection, "disconnect", "()V")
            }
        } ?: throw IOException("HTTP request to ${data.url.host} failed")
    }
}

private fun AndroidJni.responseHeaders(connection: jobject?) = Headers.build {
    // Use a new local frame for each pair so the JNI reference count stays bounded.
    for (index in 1..128) {
        val header = AndroidJni.withEnv {
            val key =
                string(call(connection, "getHeaderFieldKey", "(I)Ljava/lang/String;", index)) ?: return@withEnv null
            val value =
                string(call(connection, "getHeaderField", "(I)Ljava/lang/String;", index)) ?: return@withEnv null
            key to value
        } ?: break
        append(header.first, header.second)
    }
}

private fun AndroidJni.readChannel(vm: CPointer<JavaVMVar>, channel: jobject, context: CoroutineContext): ByteArray =
    memScoped {
        val ptr = alloc<CPointerVar<JNIEnvVar>>()
        val invoker = checkNotNull(vm.pointed.value).pointed
        check(invoker.GetEnv!!(vm, ptr.ptr.reinterpret(), JNI_VERSION_1_6) == JNI_OK)
        val env = checkNotNull(ptr.value)
        val jni = checkNotNull(env.pointed.value).pointed
        val chunk = ByteArray(32 * 1024)
        val result = Buffer()
        chunk.usePinned { pinned ->
            val buffer = checkNotNull(jni.NewDirectByteBuffer!!(env, pinned.addressOf(0), chunk.size.toLong()))
            while (true) {
                context.ensureActive()
                val count = int(channel, "read", "(Ljava/nio/ByteBuffer;)I", buffer)
                if (count == -1) break
                if (count <= 0 || result.size + count > MAX_BYTES) throw IOException("Invalid response size")
                result.write(chunk, 0, count)
                jni.DeleteLocalRef!!(env, call(buffer, "clear", "()Ljava/nio/Buffer;"))
            }
        }
        result.readByteArray()
    }
