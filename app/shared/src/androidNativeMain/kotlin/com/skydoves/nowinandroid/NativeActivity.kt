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
    androidx.compose.ui.ExperimentalComposeUiApi::class,
    androidx.compose.ui.InternalComposeUiApi::class,
    kotlin.experimental.ExperimentalNativeApi::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
    kotlinx.cinterop.UnsafeNumber::class,
)

package com.skydoves.nowinandroid

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.internal.AndroidJni
import androidx.compose.ui.window.ComposeNativeActivity
import com.skydoves.nowinandroid.core.common.AppDirectories
import com.skydoves.nowinandroid.core.database.NIA_DATABASE_NAME
import com.skydoves.nowinandroid.core.network.installNativeHttp
import com.skydoves.nowinandroid.core.notifications.DEEP_LINK_BASE_PATH
import com.skydoves.nowinandroid.di.NativeAppGraph
import com.skydoves.nowinandroid.ui.NiaAppRoot
import dev.zacsweers.metro.createGraphFactory
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.pointed
import platform.android.ANativeActivity

// ComposeNativeActivity installs the Android process services and main dispatcher before
// composing. Retain the graph across activity recreation without retaining the activity.
private val appGraph: NativeAppGraph by lazy {
    val directories = checkNotNull(
        AndroidJni.withEnv {
            val files = call(application, "getFilesDir", "()Ljava/io/File;")
            val cache = call(application, "getCacheDir", "()Ljava/io/File;")
            val db = call(application, "getDatabasePath", "(Ljava/lang/String;)Ljava/io/File;", NIA_DATABASE_NAME)
            val databases = call(db, "getParentFile", "()Ljava/io/File;")
            boolean(databases, "mkdirs")
            AppDirectories(
                files = checkNotNull(text(files, "getAbsolutePath")),
                databases = checkNotNull(text(databases, "getAbsolutePath")),
                cache = checkNotNull(text(cache, "getAbsolutePath")),
            )
        },
    )
    createGraphFactory<NativeAppGraph.Factory>().create(directories).also { it.syncManager.requestSync() }
}

fun launchNativeApp(activity: CPointer<ANativeActivity>, saved: COpaquePointer?, size: Long) {
    installNativeHttp(checkNotNull(activity.pointed.vm))
    val fresh = saved == null
    ComposeNativeActivity(activity, saved, size) {
        val graph = appGraph
        LaunchedEffect(activity) {
            if (fresh) {
                val link = AndroidJni.withEnv {
                    val intent = call(activity.pointed.clazz, "getIntent", "()Landroid/content/Intent;")
                    text(intent, "getDataString")
                }
                if (link?.startsWith("$DEEP_LINK_BASE_PATH/") == true) {
                    graph.deepLinkStore.submit(link.removePrefix("$DEEP_LINK_BASE_PATH/").takeIf { it.isNotEmpty() })
                }
            }
        }
        val parent = checkNotNull(LocalSaveableStateRegistry.current)
        val registry = remember(parent) { NativeStateRegistry(parent) }
        CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
            NiaAppRoot(graph)
        }
    }
}

// The alpha host decodes saved maps as immutable. Nested saveable state holders
// remove their restored entries as the corresponding destinations are composed.
private class NativeStateRegistry(private val parent: SaveableStateRegistry) : SaveableStateRegistry by parent {
    override fun consumeRestored(key: String): Any? = mutableStateMaps(parent.consumeRestored(key))

    private fun mutableStateMaps(value: Any?): Any? = when (value) {
        is Map<*, *> -> value.mapValuesTo(mutableMapOf()) { mutableStateMaps(it.value) }
        is List<*> -> value.map { mutableStateMaps(it) }
        else -> value
    }
}
