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
import com.skydoves.nowinandroid.core.database.model.NewsResourceEntity
import com.skydoves.nowinandroid.core.database.model.NewsResourceTopicCrossRef
import com.skydoves.nowinandroid.core.database.model.PopulatedNewsResource
import com.skydoves.nowinandroid.core.database.model.TopicEntity
import com.skydoves.nowinandroid.core.database.sql.News
import kotlinx.coroutines.flow.map
import kotlin.time.Instant

internal class SqlNewsResourceDao(private val db: NiaDatabase) : NewsResourceDao {
    override fun getNewsResources(
        useFilterTopicIds: Boolean,
        filterTopicIds: Set<String>,
        useFilterNewsIds: Boolean,
        filterNewsIds: Set<String>,
    ) = db.observe(db.queries.news(useFilterNewsIds, filterNewsIds, useFilterTopicIds, filterTopicIds))
        .map { rows ->
            rows.groupBy(News::id).values.map { group ->
                PopulatedNewsResource(group.first().asNews(), group.mapNotNull(News::asTopic))
            }
        }

    override fun getNewsResourceIds(
        useFilterTopicIds: Boolean,
        filterTopicIds: Set<String>,
        useFilterNewsIds: Boolean,
        filterNewsIds: Set<String>,
    ) = db.observe(db.queries.newsIds(useFilterNewsIds, filterNewsIds, useFilterTopicIds, filterTopicIds))

    override suspend fun upsertNewsResources(newsResourceEntities: List<NewsResourceEntity>) = db.write {
        for (item in newsResourceEntities) {
            with(item) {
                val date = publishDate.toEpochMilliseconds()
                if (insertNews(id, title, content, url, headerImageUrl, date, type) == 0L) {
                    updateNews(title, content, url, headerImageUrl, date, type, id)
                }
            }
        }
    }

    override suspend fun insertOrIgnoreTopicCrossRefEntities(
        newsResourceTopicCrossReferences: List<NewsResourceTopicCrossRef>,
    ) = db.write {
        newsResourceTopicCrossReferences.forEach { linkTopic(it.newsResourceId, it.topicId) }
    }

    override suspend fun deleteNewsResources(ids: List<String>) {
        db.write { deleteNews(ids) }
    }
}

private fun News.asNews() = NewsResourceEntity(
    id,
    title,
    content,
    url,
    header_image_url,
    Instant.fromEpochMilliseconds(publish_date),
    type,
)

// A left join yields one row with no topic for an untagged article.
private fun News.asTopic() = id_?.let {
    TopicEntity(
        it,
        name.orEmpty(),
        shortDescription.orEmpty(),
        longDescription.orEmpty(),
        url_.orEmpty(),
        imageUrl.orEmpty(),
    )
}
