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

import app.cash.sqldelight.Query
import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.db.SqlDriver
import com.skydoves.nowinandroid.core.database.dao.NewsResourceDao
import com.skydoves.nowinandroid.core.database.dao.NewsResourceFtsDao
import com.skydoves.nowinandroid.core.database.dao.RecentSearchQueryDao
import com.skydoves.nowinandroid.core.database.dao.SqlNewsResourceDao
import com.skydoves.nowinandroid.core.database.dao.SqlNewsResourceFtsDao
import com.skydoves.nowinandroid.core.database.dao.SqlRecentSearchQueryDao
import com.skydoves.nowinandroid.core.database.dao.SqlTopicDao
import com.skydoves.nowinandroid.core.database.dao.SqlTopicFtsDao
import com.skydoves.nowinandroid.core.database.dao.TopicDao
import com.skydoves.nowinandroid.core.database.dao.TopicFtsDao
import com.skydoves.nowinandroid.core.database.sql.CatalogDatabase
import com.skydoves.nowinandroid.core.database.sql.CatalogQueries
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

const val NIA_DATABASE_NAME: String = "nia-database.db"

class NiaDatabase(
    private val driver: SqlDriver,
    private val io: CoroutineDispatcher,
    private var createSchema: Boolean = false,
) {
    private val catalog = CatalogDatabase(driver)
    internal val queries = catalog.catalogQueries
    private val mutex = Mutex()

    fun topicDao(): TopicDao = SqlTopicDao(this)
    fun newsResourceDao(): NewsResourceDao = SqlNewsResourceDao(this)
    fun topicFtsDao(): TopicFtsDao = SqlTopicFtsDao(this)
    fun newsResourceFtsDao(): NewsResourceFtsDao = SqlNewsResourceFtsDao(this)
    fun recentSearchQueryDao(): RecentSearchQueryDao = SqlRecentSearchQueryDao(this)
    fun close() = driver.close()

    // The browser shares one asynchronous connection. Keep other coroutines out of a
    // transaction while the worker is processing a statement, including schema setup.
    private suspend fun <T> access(block: suspend () -> T): T = withContext(io) {
        mutex.withLock {
            if (createSchema) {
                CatalogDatabase.Schema.create(driver).await()
                createSchema = false
            }
            block()
        }
    }

    internal suspend fun <T> write(block: suspend CatalogQueries.() -> T): T =
        access { catalog.transactionWithResult { queries.block() } }

    internal suspend fun <T : Any> read(query: Query<T>): List<T> = access { query.awaitAsList() }

    internal fun <T : Any> observe(query: Query<T>): Flow<List<T>> = query.asFlow()
        .map { read(it) }
        .flowOn(io)
}
