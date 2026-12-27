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

@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package com.skydoves.nowinandroid.core.data.util

import androidx.compose.ui.internal.AndroidJni
import com.skydoves.nowinandroid.core.common.network.ApplicationScope
import com.skydoves.nowinandroid.core.common.network.IoDispatcher
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class NativeNetworkMonitor(@ApplicationScope scope: CoroutineScope, @IoDispatcher io: CoroutineDispatcher) :
    NetworkMonitor {
    override val isOnline: Flow<Boolean> = flow {
        while (true) {
            emit(connected())
            delay(5_000)
        }
    }.distinctUntilChanged().flowOn(io).shareIn(scope, SharingStarted.WhileSubscribed(), replay = 1)

    private fun connected() = AndroidJni.withEnv {
        val manager = call(application, "getSystemService", "(Ljava/lang/String;)Ljava/lang/Object;", "connectivity")
        val network = call(manager, "getActiveNetwork", "()Landroid/net/Network;") ?: return@withEnv false
        val capabilities = call(
            manager,
            "getNetworkCapabilities",
            "(Landroid/net/Network;)Landroid/net/NetworkCapabilities;",
            network,
        ) ?: return@withEnv false
        boolean(capabilities, "hasCapability", "(I)Z", 12) // NET_CAPABILITY_INTERNET
    } ?: false
}
