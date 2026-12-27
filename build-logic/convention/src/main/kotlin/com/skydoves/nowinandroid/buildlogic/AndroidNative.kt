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

package com.skydoves.nowinandroid.buildlogic

import org.gradle.api.Project
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.attributes.Attribute
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

private const val port = "0.0.0-android-native"
private val nativeTarget = Attribute.of("org.jetbrains.kotlin.native.target", String::class.java)
private val sourceModules = setOf(
    "org.jetbrains.compose.material:material-icons-core",
    "org.jetbrains.compose.material:material-icons-extended",
    "org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-navigation3",
    "dev.zacsweers.metro:metrox-viewmodel",
    "dev.zacsweers.metro:metrox-viewmodel-compose",
    "com.github.skydoves:compose-nav-graph-annotations",
)

internal fun Project.configureAndroidNative(kotlin: KotlinMultiplatformExtension) {
    val abi = providers.gradleProperty("androidNative").orNull ?: return
    with(kotlin) {
        when (abi) {
            "arm64-v8a" -> androidNativeArm64()
            "armeabi-v7a" -> androidNativeArm32()
            "x86_64" -> androidNativeX64()
            "x86" -> androidNativeX86()
            else -> error("Unsupported Android Native ABI '$abi'")
        }
    }
    kotlin.sourceSets.maybeCreate("androidNativeMain")

    configurations.configureEach {
        val classpath = this
        resolutionStrategy.dependencySubstitution {
            val uiSources = project(":androidNative:ui")
            all {
                val coordinate = requested as? ModuleComponentSelector ?: return@all
                val native = classpath.attributes.getAttribute(nativeTarget)
                if (native?.startsWith("android_") != true) return@all
                if ("${coordinate.group}:${coordinate.module}" in sourceModules) {
                    useTarget(uiSources)
                }
            }
        }
        resolutionStrategy.eachDependency {
            val native = classpath.attributes.getAttribute(nativeTarget)
            // KGP resolves shared fragments separately. The unmodified Android and
            // desktop runtime classpaths must continue using their published artifacts.
            val metadata = native == null && classpath.name.endsWith("DependenciesMetadata")
            if (!metadata && native?.startsWith("android_") != true) return@eachDependency
            val group = requested.group
            val module = requested.name
            when {
                "$group:$module" in sourceModules -> Unit
                group == "androidx.navigation3" -> useTarget("org.jetbrains.androidx.navigation3:$module:$port")
                group == "androidx.compose.runtime" -> useTarget("org.jetbrains.compose.runtime:$module:$port")
                group.startsWith("org.jetbrains.compose.") ||
                    group.startsWith("org.jetbrains.androidx.") ||
                    group == "org.jetbrains.skiko" -> useVersion(port)
            }
        }
    }
}
