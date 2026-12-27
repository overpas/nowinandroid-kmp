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

plugins {
    id("nowinandroid.android.native")
}

val driver = rootProject.file(".gradle/android-native/driver")

kotlin {
    sourceSets {
        val commonMain by getting {
            kotlin.srcDir(driver.resolve("nativeMain"))
            dependencies {
                api(libs.sqldelight.runtime)
                api("org.danbrough.touchlab:sqliter-driver:1.2.1")
                implementation("co.touchlab:stately-concurrency:2.1.0")
            }
        }
        val posixMain by creating {
            dependsOn(commonMain)
            kotlin.srcDir(driver.resolve("nativeLinuxLikeMain"))
        }
        getByName("androidNativeMain").apply {
            dependsOn(posixMain)
            kotlin.srcDir(driver.resolve("linuxMain"))
        }
        all { languageSettings.optIn("kotlinx.cinterop.ExperimentalForeignApi") }
    }
}
