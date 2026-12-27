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

package com.skydoves.nowinandroid.core.datastore.di

import com.skydoves.nowinandroid.core.datastore.PreferenceStore
import com.skydoves.nowinandroid.core.datastore.UserPreferenceStore
import com.skydoves.nowinandroid.core.datastore.UserPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString

fun interface DataStorePathProducer {
    fun producePath(fileName: String): String
}

internal const val USER_PREFERENCES_FILE_NAME = "user_preferences.json"

internal fun fileUserPreferencesStore(
    pathProducer: DataStorePathProducer,
    ioDispatcher: CoroutineDispatcher,
): PreferenceStore<UserPreferences> {
    val path by lazy { Path(pathProducer.producePath(USER_PREFERENCES_FILE_NAME)) }
    return UserPreferenceStore(
        read = {
            withContext(ioDispatcher) {
                if (SystemFileSystem.exists(path)) {
                    SystemFileSystem.source(path).buffered().use { it.readString() }
                } else {
                    null
                }
            }
        },
        write = { json ->
            withContext(ioDispatcher) {
                // Keep the temporary file on the same filesystem as the original.
                val temporary = Path("$path.tmp")
                SystemFileSystem.sink(temporary).buffered().use { it.writeString(json) }
                SystemFileSystem.atomicMove(temporary, path)
            }
        },
    )
}
