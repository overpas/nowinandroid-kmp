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

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlin.time.Clock

internal const val MAX_IMAGE_BYTES = 8 * 1024 * 1024
private const val MAX_CACHE_BYTES = 64L * 1024 * 1024
private const val MAX_AGE = 7L * 24 * 60 * 60 * 1000

/** Disposable cache. Store the URL alongside its hash so a collision is always a miss. */
internal class ImageFiles(directory: String) {
    private val folder = Path(directory, "nia-images")
    private val mutex = Mutex()

    private fun path(url: String) = Path(folder, url.hashCode().toUInt().toString(16))

    suspend fun read(url: String): ByteArray? = mutex.withLock {
        val file = path(url)
        try {
            if (!SystemFileSystem.exists(file)) return null
            SystemFileSystem.source(file).buffered().use { source ->
                val age = Clock.System.now().toEpochMilliseconds() - source.readLong()
                if (age !in 0..MAX_AGE || source.readString(url.encodeToByteArray().size.toLong()) != url) return null
                if (source.readByte() != 0.toByte()) return null
                source.readByteArray().takeIf { it.size in 1..MAX_IMAGE_BYTES }
            }
        } catch (_: IOException) {
            null
        }
    }

    suspend fun store(url: String, bytes: ByteArray) = mutex.withLock {
        try {
            SystemFileSystem.createDirectories(folder)
            val temporary = Path(folder, "pending")
            SystemFileSystem.sink(temporary).buffered().use {
                it.writeLong(Clock.System.now().toEpochMilliseconds())
                it.writeString(url)
                it.writeByte(0)
                it.write(bytes)
            }
            val destination = path(url)
            SystemFileSystem.atomicMove(temporary, destination)
            val files = SystemFileSystem.list(folder).associateWith { SystemFileSystem.metadataOrNull(it)?.size ?: 0L }
            var total = files.values.sum()
            if (total > MAX_CACHE_BYTES) {
                val oldest = files.keys.filter { it != destination }.sortedBy { file ->
                    SystemFileSystem.source(file).buffered().use { it.readLong() }
                }
                for (file in oldest) {
                    SystemFileSystem.delete(file, mustExist = false)
                    total -= files.getValue(file)
                    if (total <= MAX_CACHE_BYTES) break
                }
            }
        } catch (_: IOException) {
            // The OS can evict cache files at any time. Rendering may continue from memory.
        }
    }
}
