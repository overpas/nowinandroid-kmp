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

package com.skydoves.nowinandroid.ui.image

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import com.skydoves.landscapist.ImageOptions
import com.skydoves.landscapist.components.rememberImageComponent
import com.skydoves.landscapist.core.Landscapist
import com.skydoves.landscapist.core.NetworkConfig
import com.skydoves.landscapist.core.network.KtorImageFetcher
import com.skydoves.landscapist.image.LandscapistImage
import com.skydoves.landscapist.image.LocalLandscapist
import com.skydoves.landscapist.placeholder.shimmer.Shimmer
import com.skydoves.landscapist.placeholder.shimmer.ShimmerPlugin
import com.skydoves.landscapist.svg.SvgImageDecoder
import com.skydoves.nowinandroid.core.designsystem.component.NiaImages
import io.ktor.client.HttpClient

@Composable
internal actual fun rememberNiaImages(httpClient: HttpClient): NiaImages = remember(httpClient) {
    val loader = Landscapist.builder()
        .fetcher(KtorImageFetcher(imageHttpClient(httpClient), NetworkConfig()))
        .decoder(SvgImageDecoder())
        .build()
    LandscapistImages(loader)
}

private class LandscapistImages(private val loader: Landscapist) : NiaImages {
    @Composable
    override fun Render(
        url: String,
        modifier: Modifier,
        contentDescription: String?,
        colorFilter: ColorFilter?,
        failure: @Composable () -> Unit,
    ) {
        val colors = MaterialTheme.colorScheme
        val shimmer = remember(colors) {
            Shimmer.Resonate(baseColor = colors.surfaceVariant, highlightColor = colors.surface)
        }
        CompositionLocalProvider(LocalLandscapist provides loader) {
            LandscapistImage(
                imageModel = { url },
                modifier = modifier,
                imageOptions = ImageOptions(
                    contentScale = ContentScale.Crop,
                    contentDescription = contentDescription,
                    colorFilter = colorFilter,
                ),
                component = rememberImageComponent { +ShimmerPlugin(shimmer = shimmer) },
                failure = { failure() },
            )
        }
    }
}

/** The browser routes Firebase topic icons through the app's own origin. */
internal expect fun imageHttpClient(httpClient: HttpClient): HttpClient
