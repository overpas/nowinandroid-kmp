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

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import com.skydoves.nowinandroid.core.common.network.ioDispatcher
import com.skydoves.nowinandroid.core.designsystem.component.NiaImages
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import kotlin.coroutines.cancellation.CancellationException

private const val MAX_PIXELS = 6 * 1024 * 1024

@Composable
internal expect fun cacheDirectory(): String

internal expect fun decodeImage(bytes: ByteArray, svg: Boolean): ImageBitmap?

@Composable
internal actual fun rememberNiaImages(httpClient: HttpClient): NiaImages {
    val directory = cacheDirectory()
    return remember(httpClient, directory) { AndroidImages(httpClient, ImageFiles(directory)) }
}

private sealed interface ImageState {
    data object Loading : ImageState
    data object Failed : ImageState
    class Ready(val bitmap: ImageBitmap) : ImageState
}

private class AndroidImages(private val client: HttpClient, private val files: ImageFiles) : NiaImages {
    // Access the decoded LRU only from the composition's dispatcher.
    private val decoded = linkedMapOf<String, ImageState.Ready>()
    private var pixels = 0
    private val workers = Semaphore(4)

    private fun cached(url: String) = decoded.remove(url)?.also { decoded[url] = it }

    private suspend fun load(url: String): ImageState {
        val image = try {
            workers.withPermit {
                cached(url)?.let { return it }
                withContext(ioDispatcher) { fetch(url) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } ?: return ImageState.Failed
        cached(url)?.let { return it }
        val ready = ImageState.Ready(image)
        pixels += image.width * image.height
        decoded[url] = ready
        while (pixels > MAX_PIXELS) {
            val oldest = decoded.remove(decoded.keys.first())!!.bitmap
            pixels -= oldest.width * oldest.height
        }
        return ready
    }

    private suspend fun fetch(url: String): ImageBitmap? {
        val cached = files.read(url)
        val bytes = cached ?: client.prepareGet(url).execute { response ->
            if (!response.status.isSuccess()) return@execute null
            response.bodyAsChannel().readRemaining(MAX_IMAGE_BYTES + 1L).readByteArray()
                .takeIf { it.size in 1..MAX_IMAGE_BYTES }
        } ?: return null
        // Firebase may serve an SVG without a content type or a filename extension.
        val svg = url.substringBefore('?').endsWith(".svg", ignoreCase = true) ||
            bytes.decodeToString(endIndex = minOf(bytes.size, 1024)).contains("<svg", ignoreCase = true)
        val image = decodeImage(bytes, svg) ?: return null
        if (cached == null) files.store(url, bytes)
        return image
    }

    @Composable
    override fun Render(
        url: String,
        modifier: Modifier,
        contentDescription: String?,
        colorFilter: ColorFilter?,
        failure: @Composable () -> Unit,
    ) = key(url, this) {
        val state by produceState<ImageState>(remember { cached(url) ?: ImageState.Loading }) {
            if (value == ImageState.Loading) value = load(url)
        }
        when (val current = state) {
            ImageState.Loading -> Shimmer(modifier)
            ImageState.Failed -> failure()
            is ImageState.Ready -> Image(
                bitmap = current.bitmap,
                modifier = modifier,
                contentDescription = contentDescription,
                colorFilter = colorFilter,
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun Shimmer(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition()
    val alpha by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse))
    Box(modifier.drawBehind { drawRect(lerp(colors.surfaceVariant, colors.surface, alpha)) })
}
