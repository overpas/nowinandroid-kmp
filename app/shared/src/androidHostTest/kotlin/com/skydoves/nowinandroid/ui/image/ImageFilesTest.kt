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

import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImageFilesTest {
    @Test
    fun survivesReopenAndNeverAliasesTwoUrls() = runTest {
        val directory = Files.createTempDirectory("nia-images").toFile()
        try {
            val images = ImageFiles(directory.absolutePath)
            val first = "https://example.org/Aa"
            val second = "https://example.org/BB"
            assertEquals(first.hashCode(), second.hashCode())
            assertNull(images.read(first))
            images.store(first, byteArrayOf(1, 2))
            assertContentEquals(byteArrayOf(1, 2), ImageFiles(directory.absolutePath).read(first))
            assertNull(images.read(second))
            images.store(second, byteArrayOf(3))
            assertNull(images.read(first))
            assertContentEquals(byteArrayOf(3), images.read(second))
            directory.resolve("nia-images").listFiles()!!.single().writeBytes(byteArrayOf(0))
            assertNull(images.read(second))
        } finally {
            directory.deleteRecursively()
        }
    }
}
