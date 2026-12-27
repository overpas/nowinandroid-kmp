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

package com.skydoves.nowinandroid.core.network

import com.skydoves.nowinandroid.core.network.model.NetworkChangeList
import com.skydoves.nowinandroid.core.network.model.NetworkNewsResource
import com.skydoves.nowinandroid.core.network.model.NetworkTopic
import kotlin.coroutines.cancellation.CancellationException

/**
 * Interface representing network calls to the NIA backend.
 *
 * HTTP failures retain their Ktor response and transport failures retain their cause.
 */
interface NiaNetworkDataSource {
    suspend fun getTopics(ids: List<String>? = null): Result<List<NetworkTopic>>

    suspend fun getNewsResources(ids: List<String>? = null): Result<List<NetworkNewsResource>>

    suspend fun getTopicChangeList(after: Int? = null): Result<List<NetworkChangeList>>

    suspend fun getNewsResourceChangeList(after: Int? = null): Result<List<NetworkChangeList>>
}

internal inline fun <T> networkResult(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    Result.failure(failure)
}
