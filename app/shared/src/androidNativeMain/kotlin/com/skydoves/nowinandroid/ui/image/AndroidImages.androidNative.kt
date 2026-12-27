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
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.internal.AndroidJni
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.jetbrains.skia.impl.use
import org.jetbrains.skia.svg.SVGDOM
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
        Surface.makeRasterN32Premul(width, height).use { target ->
            target.canvas.drawImageRect(image, Rect.makeWH(width.toFloat(), height.toFloat()))
            target.makeImageSnapshot().use { it.toComposeImageBitmap() }
        }
    }
}

private fun decodeSvg(bytes: ByteArray): ImageBitmap? = Data.makeFromBytes(bytes).use { data ->
    SVGDOM(data).use { document ->
        val size = document.root?.use { it.getIntrinsicSize(SVGLengthContext(384f, 384f)) } ?: return null
        val scale = 384f / maxOf(size.x, size.y).takeIf { it > 0f }.let { it ?: 384f }
        val width = (size.x * scale).roundToInt().coerceIn(1, 384)
        val height = (size.y * scale).roundToInt().coerceIn(1, 384)
        document.setContainerSize(384f, 384f)
        Surface.makeRasterN32Premul(width, height).use { target ->
            target.canvas.clear(0)
            target.canvas.scale(scale, scale)
            document.render(target.canvas)
            target.makeImageSnapshot().use { it.toComposeImageBitmap() }
        }
    }
}
