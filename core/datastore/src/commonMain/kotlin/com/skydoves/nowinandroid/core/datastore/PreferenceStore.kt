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

package com.skydoves.nowinandroid.core.datastore

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface PreferenceStore<T> {
    val data: Flow<T>
    suspend fun updateData(transform: suspend (T) -> T): T
}

/** Single writer per app graph. A failed write leaves the previously published value intact. */
internal class UserPreferenceStore(
    private val read: suspend () -> String?,
    private val write: suspend (String) -> Unit,
    private val ignoreCorruptData: Boolean = false,
) : PreferenceStore<UserPreferences> {
    private val mutex = Mutex()
    private val cache = MutableStateFlow<UserPreferences?>(null)

    private suspend fun current(): UserPreferences {
        cache.value?.let { return it }
        val json = read()
        val loaded = try {
            json?.let(UserPreferencesSerializer::decode) ?: UserPreferencesSerializer.defaultValue
        } catch (failure: kotlinx.serialization.SerializationException) {
            if (!ignoreCorruptData) throw failure
            UserPreferencesSerializer.defaultValue
        }
        cache.value = loaded
        return loaded
    }

    override val data = cache.onStart { mutex.withLock { current() } }.filterNotNull()

    override suspend fun updateData(transform: suspend (UserPreferences) -> UserPreferences): UserPreferences =
        mutex.withLock {
            val previous = current()
            val updated = transform(previous)
            if (updated != previous) {
                // Once a write starts, cancellation must not leave disk and cache out of sync.
                withContext(NonCancellable) {
                    write(UserPreferencesSerializer.encode(updated))
                    cache.value = updated
                }
            }
            updated
        }
}
