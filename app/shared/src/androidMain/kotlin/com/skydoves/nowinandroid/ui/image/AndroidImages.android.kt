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

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.caverock.androidsvg.SVG
import kotlin.math.roundToInt

@Composable
internal actual fun cacheDirectory() = LocalContext.current.cacheDir.absolutePath

internal actual fun decodeImage(bytes: ByteArray, svg: Boolean): ImageBitmap? {
    if (svg) {
        val document = SVG.getFromInputStream(bytes.inputStream())
        val ratio = document.documentAspectRatio.takeIf { it > 0f } ?: 1f
        val width = minOf(384f, 384f * ratio).roundToInt().coerceAtLeast(1)
        val height = minOf(384f, 384f / ratio).roundToInt().coerceAtLeast(1)
        document.documentWidth = width.toFloat()
        document.documentHeight = height.toFloat()
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        document.renderToCanvas(Canvas(output))
        return output.asImageBitmap()
    }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    val max = maxOf(options.outWidth, options.outHeight)
    if (max <= 0 || options.outWidth.toLong() * options.outHeight > 16_000_000) return null
    options.inJustDecodeBounds = false
    while (max / options.inSampleSize.coerceAtLeast(1) > 2560) {
        options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
    }
    val image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    val scale = minOf(1f, 1280f / maxOf(image.width, image.height))
    val width = (image.width * scale).toInt().coerceAtLeast(1)
    val height = (image.height * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(image, width, height, true).asImageBitmap()
}
