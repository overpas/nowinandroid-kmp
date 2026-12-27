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

package com.skydoves.nowinandroid.core.database

import com.skydoves.nowinandroid.core.database.model.NewsResourceEntity
import com.skydoves.nowinandroid.core.database.model.NewsResourceFtsEntity
import com.skydoves.nowinandroid.core.database.model.NewsResourceTopicCrossRef
import com.skydoves.nowinandroid.core.database.model.TopicEntity
import com.skydoves.nowinandroid.core.database.model.asFtsEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.time.Instant

/** Exercises relational queries and SQLite full-text search against a real database. */
class NiaDatabaseTest {

    private val db = openTestDatabase()

    @AfterTest
    fun tearDown() = db.close()

    @Test
    fun populatedNewsResource_joinsItsTopics() = runTest {
        db.topicDao().upsertTopics(listOf(topic("1", "Compose"), topic("2", "Testing")))
        db.newsResourceDao().upsertNewsResources(listOf(newsResource("n1", "Compose 1.9 is out")))
        db.newsResourceDao().insertOrIgnoreTopicCrossRefEntities(
            listOf(NewsResourceTopicCrossRef("n1", "1")),
        )

        val populated = db.newsResourceDao().getNewsResources().first()

        assertEquals(1, populated.size)
        assertEquals(listOf("Compose"), populated.single().topics.map(TopicEntity::name))
    }

    /**
     * FTS4 supports a trailing `*` only, so `"*compose*"` is really a prefix match: the leading
     * asterisk is dropped by the tokenizer. That is also what happens on Android, so the search
     * repository keeps the original's `"*query*"` spelling.
     */
    @Test
    fun ftsSearch_matchesOnPrefix() = runTest {
        db.topicDao().upsertTopics(listOf(topic("1", "Compose"), topic("2", "Testing")))
        db.newsResourceDao().upsertNewsResources(
            listOf(
                newsResource("n1", "Compose 1.9 is out"),
                newsResource("n2", "Room gains a bundled driver"),
            ),
        )

        db.topicFtsDao().insertAll(db.topicDao().getOneOffTopicEntities().map { it.asFtsEntity() })
        db.newsResourceFtsDao().insertAll(
            listOf(
                NewsResourceFtsEntity("n1", "Compose 1.9 is out", "Compose body"),
                NewsResourceFtsEntity("n2", "Room gains a bundled driver", "Room body"),
            ),
        )

        assertEquals(2, db.topicFtsDao().getCount().first())
        assertEquals(listOf("1"), db.topicFtsDao().searchAllTopics("*Compos*").first())
        assertEquals(listOf("n2"), db.newsResourceFtsDao().searchAllNewsResources("*Room*").first())
        assertEquals(emptyList(), db.topicFtsDao().searchAllTopics("*ompos*").first())
    }

    @Test
    fun updatesKeepLinksAndFiltersIncludeAllRelatedTopics() = runTest {
        val articles = db.newsResourceDao()
        db.topicDao().upsertTopics(listOf(topic("1", "Compose"), topic("2", "Testing")))
        articles.upsertNewsResources(listOf(newsResource("n1", "Old title")))
        val links = listOf(NewsResourceTopicCrossRef("n1", "2"), NewsResourceTopicCrossRef("n1", "1"))
        articles.insertOrIgnoreTopicCrossRefEntities(links + links)
        articles.upsertNewsResources(listOf(newsResource("n1", "New title")))
        db.topicDao().upsertTopics(listOf(topic("1", "UI")))

        val item = articles.getNewsResources(useFilterTopicIds = true, filterTopicIds = setOf("1")).first().single()
        assertEquals("New title", item.entity.title)
        assertEquals(listOf("UI", "Testing"), item.topics.map { it.name })
        assertEquals(emptyList(), articles.getNewsResourceIds(useFilterNewsIds = true).first())
    }

    @Test
    fun invalidCrossReferenceRollsBackTheWholeBatch() = runTest {
        val articles = db.newsResourceDao()
        db.topicDao().upsertTopics(listOf(topic("1", "Compose")))
        articles.upsertNewsResources(listOf(newsResource("n1", "News")))
        assertFails {
            articles.insertOrIgnoreTopicCrossRefEntities(
                listOf(NewsResourceTopicCrossRef("n1", "1"), NewsResourceTopicCrossRef("n1", "unknown")),
            )
        }
        assertEquals(emptyList(), articles.getNewsResources().first().single().topics)
    }

    @Test
    fun repeatedIndexingReplacesSearchTerms() = runTest {
        val index = db.newsResourceFtsDao()
        index.insertAll(listOf(NewsResourceFtsEntity("n1", "Compose", "Old")))
        index.insertAll(listOf(NewsResourceFtsEntity("n1", "Jetpack", "Updated")))
        assertEquals(1, index.getCount().first())
        assertEquals(emptyList(), index.searchAllNewsResources("*Compos*").first())
        assertEquals(listOf("n1"), index.searchAllNewsResources("*Jet*").first())
    }

    private fun topic(id: String, name: String) = TopicEntity(
        id = id,
        name = name,
        shortDescription = "$name short",
        longDescription = "$name long",
        url = "",
        imageUrl = "",
    )

    private fun newsResource(id: String, title: String) = NewsResourceEntity(
        id = id,
        title = title,
        content = "$title content",
        url = "https://example.com/$id",
        headerImageUrl = null,
        publishDate = Instant.fromEpochMilliseconds(0),
        type = "Article",
    )
}
