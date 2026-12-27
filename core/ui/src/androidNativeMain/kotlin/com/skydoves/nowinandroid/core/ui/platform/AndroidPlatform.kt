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
    kotlinx.cinterop.ExperimentalForeignApi::class,
)

package com.skydoves.nowinandroid.core.ui.platform

import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.internal.AndroidJni
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.window.LocalAndroidNativeActivity
import kotlinx.cinterop.pointed
import kotlinx.coroutines.flow.first

@Composable
actual fun ReportFullyDrawnWhen(predicate: () -> Boolean) {
    val activity = LocalAndroidNativeActivity.current ?: return
    val ready by rememberUpdatedState(predicate)
    LaunchedEffect(activity) {
        snapshotFlow { ready() }.first { it }
        withFrameNanos { }
        AndroidJni.withEnv { void(activity.pointed.clazz, "reportFullyDrawn", "()V") }
    }
}

@Composable
actual fun NotificationPermissionEffect() {
    val activity = LocalAndroidNativeActivity.current ?: return
    if (AndroidJni.sdkVersion < 33) return
    LaunchedEffect(activity) {
        AndroidJni.withEnv {
            val permission = "android.permission.POST_NOTIFICATIONS"
            val owner = activity.pointed.clazz
            if (int(owner, "checkSelfPermission", "(Ljava/lang/String;)I", permission) != 0 &&
                !boolean(owner, "shouldShowRequestPermissionRationale", "(Ljava/lang/String;)Z", permission)
            ) {
                void(owner, "requestPermissions", "([Ljava/lang/String;I)V", stringArray(listOf(permission)), 1)
            }
        }
    }
}

@Composable
actual fun Modifier.newsResourceDragAndDropSource(label: String, content: String): Modifier =
    dragAndDropSource { DragAndDropTransferData(ClipEntry.withText(content), allowExternalDrop = true) }

@Composable
actual fun rememberUrlLauncher(): UrlLauncher {
    val handler = LocalUriHandler.current
    return remember(handler) { UrlLauncher { url, _ -> handler.openUri(url) } }
}
