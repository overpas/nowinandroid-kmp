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

@file:OptIn(
    kotlin.experimental.ExperimentalNativeApi::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
    kotlinx.cinterop.UnsafeNumber::class,
)

package com.skydoves.nowinandroid.launcher

import com.skydoves.nowinandroid.launchNativeApp
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import platform.android.ANativeActivity
import platform.posix.size_t
import kotlin.native.CName

// Only this module is exported to C. All UI and generated Metro code remain Kotlin libraries.
@CName("ANativeActivity_onCreate")
fun onCreate(activity: CPointer<ANativeActivity>, saved: COpaquePointer?, size: size_t) {
    launchNativeApp(activity, saved, size.toLong())
}
