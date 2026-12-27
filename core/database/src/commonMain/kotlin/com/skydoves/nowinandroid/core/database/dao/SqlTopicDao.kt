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

import app.cash.sqldelight.async.coroutines.awaitAsOne
import com.skydoves.nowinandroid.core.database.NiaDatabase
import com.skydoves.nowinandroid.core.database.model.TopicEntity
import com.skydoves.nowinandroid.core.database.sql.CatalogQueries
import kotlinx.coroutines.flow.mapNotNull

internal class SqlTopicDao(private val db: NiaDatabase) : TopicDao {
    override fun getTopicEntity(topicId: String) =
        db.observe(db.queries.topic(topicId, ::TopicEntity)).mapNotNull { it.singleOrNull() }

    override fun getTopicEntities() = db.observe(db.queries.topics(::TopicEntity))

    override suspend fun getOneOffTopicEntities() = db.read(db.queries.topics(::TopicEntity))

    override fun getTopicEntities(ids: Set<String>) = db.observe(db.queries.selectedTopics(ids, ::TopicEntity))

    private suspend fun CatalogQueries.insert(topic: TopicEntity) = with(topic) {
        insertTopic(id, name, shortDescription, longDescription, url, imageUrl)
    }

    override suspend fun insertOrIgnoreTopics(topicEntities: List<TopicEntity>): List<Long> = db.write {
        topicEntities.map { topic ->
            insert(topic)
            insertedRowId().awaitAsOne()
        }
    }

    override suspend fun upsertTopics(entities: List<TopicEntity>) = db.write {
        entities.forEach { topic ->
            if (insert(topic) == 0L) {
                with(topic) { updateTopic(name, shortDescription, longDescription, url, imageUrl, id) }
            }
        }
    }

    override suspend fun deleteTopics(ids: List<String>) {
        db.write { deleteTopics(ids) }
    }
}
