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

package com.skydoves.nowinandroid.core.database.dao

import com.skydoves.nowinandroid.core.database.NiaDatabase
import com.skydoves.nowinandroid.core.database.model.NewsResourceFtsEntity
import com.skydoves.nowinandroid.core.database.model.RecentSearchQueryEntity
import com.skydoves.nowinandroid.core.database.model.TopicFtsEntity
import kotlinx.coroutines.flow.map
import kotlin.time.Instant

internal class SqlNewsResourceFtsDao(private val db: NiaDatabase) : NewsResourceFtsDao {
    override suspend fun insertAll(newsResources: List<NewsResourceFtsEntity>) = db.write {
        newsResources.forEach {
            removeNewsIndex(it.newsResourceId)
            indexNews(it.newsResourceId, it.title, it.content)
        }
    }

    override fun searchAllNewsResources(query: String) = db.observe(db.queries.searchNews(query))

    override fun getCount() = db.observe(db.queries.countNews()).map { it.single().toInt() }
}

internal class SqlTopicFtsDao(private val db: NiaDatabase) : TopicFtsDao {
    override suspend fun insertAll(topics: List<TopicFtsEntity>) = db.write {
        topics.forEach {
            removeTopicIndex(it.topicId)
            indexTopic(it.topicId, it.name, it.shortDescription, it.longDescription)
        }
    }

    override fun searchAllTopics(query: String) = db.observe(db.queries.searchTopics(query))

    override fun getCount() = db.observe(db.queries.countTopics()).map { it.single().toInt() }
}

internal class SqlRecentSearchQueryDao(private val db: NiaDatabase) : RecentSearchQueryDao {
    override fun getRecentSearchQueryEntities(limit: Int) = db.observe(
        db.queries.recent(limit.toLong()) { query, date ->
            RecentSearchQueryEntity(query, Instant.fromEpochMilliseconds(date))
        },
    )

    override suspend fun insertOrReplaceRecentSearchQuery(recentSearchQuery: RecentSearchQueryEntity) {
        db.write { recordSearch(recentSearchQuery.query, recentSearchQuery.queriedDate.toEpochMilliseconds()) }
    }

    override suspend fun clearRecentSearchQueries() {
        db.write { clearSearches() }
    }
}
