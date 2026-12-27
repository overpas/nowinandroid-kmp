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

package com.skydoves.nowinandroid.ui.image

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.internal.AndroidJni
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.impl.use
import org.jetbrains.skia.svg.SVGDOM
import org.jetbrains.skia.svg.SVGLength
import org.jetbrains.skia.svg.SVGLengthContext
import kotlin.math.roundToInt

@Composable
internal actual fun cacheDirectory() = remember {
    checkNotNull(
        AndroidJni.withEnv {
            text(call(application, "getCacheDir", "()Ljava/io/File;"), "getAbsolutePath")
        },
    )
}

internal actual fun decodeImage(bytes: ByteArray, svg: Boolean): ImageBitmap? {
    if (svg) return decodeSvg(bytes)
    return Image.makeFromEncoded(bytes).use { image ->
        if (image.width.toLong() * image.height > 16_000_000) return null
        val scale = minOf(1f, 1280f / maxOf(image.width, image.height))
        val width = (image.width * scale).toInt().coerceAtLeast(1)
        val height = (image.height * scale).toInt().coerceAtLeast(1)
        renderBitmap(width, height) { canvas ->
            canvas.drawImageRect(image, Rect.makeWH(width.toFloat(), height.toFloat()))
        }
    }
}

private fun decodeSvg(bytes: ByteArray): ImageBitmap? = Data.makeFromBytes(bytes).use { data ->
    SVGDOM(data).use { document ->
        // The demo icons use a viewBox without width or height. Skia reports
        // zero intrinsic dimensions for percentage lengths without a viewport.
        val (width, height) = document.root?.use { root ->
            val viewBox = root.viewBox
            val size = root.getIntrinsicSize(SVGLengthContext(384f, 384f))
            val ratio = when {
                size.x > 0 && size.y > 0 -> size.x / size.y
                viewBox != null && viewBox.width > 0 && viewBox.height > 0 -> viewBox.width / viewBox.height
                else -> 1f
            }
            val width = minOf(384f, 384f * ratio).roundToInt().coerceAtLeast(1)
            val height = minOf(384f, 384f / ratio).roundToInt().coerceAtLeast(1)
            root.width = SVGLength(width.toFloat())
            root.height = SVGLength(height.toFloat())
            width to height
        } ?: return null
        document.setContainerSize(width.toFloat(), height.toFloat())
        renderBitmap(width, height) { canvas ->
            document.render(canvas)
        }
    }
}

// Avoid the default BGRA upload path on Android GLES. Draw into the bitmap
// Compose will retain, without an intermediate surface snapshot and pixel copy.
private inline fun renderBitmap(width: Int, height: Int, draw: (Canvas) -> Unit): ImageBitmap {
    val target = Bitmap()
    check(target.allocPixels(ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)))
    Canvas(target).use { canvas ->
        canvas.clear(0)
        draw(canvas)
    }
    return target.setImmutable().asComposeImageBitmap()
}
