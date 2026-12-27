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

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class UserPreferenceStoreTest {
    @Test
    fun concurrentUpdatesSurviveReopen() = runTest {
        var json: String? = """{"bookmarkedNewsResourceIds":["old"]}"""
        fun open() = UserPreferenceStore(read = { json }, write = {
            yield()
            json = it
        })
        val store = open()
        coroutineScope {
            repeat(20) { id ->
                launch { store.updateData { it.copy(followedTopicIds = it.followedTopicIds + "$id") } }
            }
        }
        val reopened = open().data.first()
        assertEquals(setOf("old"), reopened.bookmarkedNewsResourceIds)
        assertEquals((0..19).map(Int::toString).toSet(), reopened.followedTopicIds)
    }

    @Test
    fun failedWriteKeepsLastCommittedValue() = runTest {
        val store = UserPreferenceStore(read = { null }, write = { throw IOException("disk full") })
        val original = store.data.first()
        assertFailsWith<IOException> {
            store.updateData { it.copy(shouldHideOnboarding = true) }
        }
        assertEquals(original, store.data.first())
    }
}
