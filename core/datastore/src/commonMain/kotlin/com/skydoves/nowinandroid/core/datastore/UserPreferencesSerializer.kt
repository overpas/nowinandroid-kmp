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

import kotlinx.serialization.json.Json

/** Preserve the JSON produced by earlier versions on disk and in browser localStorage. */
internal object UserPreferencesSerializer {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val defaultValue = UserPreferences()

    fun decode(text: String): UserPreferences = json.decodeFromString(UserPreferences.serializer(), text)

    fun encode(value: UserPreferences): String = json.encodeToString(UserPreferences.serializer(), value)
}
