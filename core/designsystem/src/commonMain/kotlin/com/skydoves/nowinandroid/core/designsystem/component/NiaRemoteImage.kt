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

package com.skydoves.nowinandroid.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalInspectionMode

interface NiaImages {
    @Composable
    fun Render(
        url: String,
        modifier: Modifier,
        contentDescription: String?,
        colorFilter: ColorFilter?,
        failure: @Composable () -> Unit,
    )
}

val LocalNiaImages = staticCompositionLocalOf<NiaImages?> { null }

@Composable
fun NiaRemoteImage(
    url: String?,
    modifier: Modifier,
    contentDescription: String?,
    colorFilter: ColorFilter? = null,
    failure: @Composable () -> Unit,
) {
    val images = LocalNiaImages.current
    if (LocalInspectionMode.current || images == null || url.isNullOrEmpty()) {
        failure()
    } else {
        images.Render(url, modifier, contentDescription, colorFilter, failure)
    }
}
