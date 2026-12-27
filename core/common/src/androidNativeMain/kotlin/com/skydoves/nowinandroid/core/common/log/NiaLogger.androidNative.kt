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

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.skydoves.nowinandroid.core.common.log

import platform.android.ANDROID_LOG_DEBUG
import platform.android.ANDROID_LOG_ERROR
import platform.android.ANDROID_LOG_INFO
import platform.android.__android_log_write

actual object NiaLogger {
    actual fun debug(tag: String, message: String) {
        __android_log_write(ANDROID_LOG_DEBUG.toInt(), tag, message)
    }

    actual fun info(tag: String, message: String, throwable: Throwable?) {
        __android_log_write(ANDROID_LOG_INFO.toInt(), tag, message.withCause(throwable))
    }

    actual fun error(tag: String, message: String, throwable: Throwable?) {
        __android_log_write(ANDROID_LOG_ERROR.toInt(), tag, message.withCause(throwable))
    }

    private fun String.withCause(cause: Throwable?) = if (cause ==
        null
    ) {
        this
    } else {
        "$this\n${cause.stackTraceToString()}"
    }
}
