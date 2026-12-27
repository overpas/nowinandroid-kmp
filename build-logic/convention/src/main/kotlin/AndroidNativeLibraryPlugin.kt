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

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.Sync
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType
import org.jetbrains.kotlin.konan.target.Family
import org.jetbrains.kotlin.konan.target.HostManager

class AndroidNativeLibraryPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            if (!providers.gradleProperty("androidNative").isPresent) return
            val abi = providers.gradleProperty("androidNative").get()
            val sdk = providers.environmentVariable("ANDROID_HOME").orElse(providers.environmentVariable("ANDROID_SDK_ROOT"))
            val ndk = providers.environmentVariable("ANDROID_NDK_HOME").orElse(sdk.map { "$it/ndk/29.0.14206865" })
            val tools = file(ndk).resolve("toolchains/llvm/prebuilt").listFiles().orEmpty()
                .singleOrNull { it.resolve("sysroot").isDirectory } ?: error("Install NDK 29.0.14206865 or set ANDROID_NDK_HOME")
            val triple = when (abi) {
                "arm64-v8a" -> "aarch64-linux-android"
                "armeabi-v7a" -> "armv7a-linux-androideabi"
                "x86_64" -> "x86_64-linux-android"
                "x86" -> "i686-linux-android"
                else -> error("Unsupported ABI $abi")
            }
            // Kotlin/Native's Android runtime is built for API 21. The application targets API 24+.
            val api = "--target=${triple}21"
            val sqlite = layout.buildDirectory.file("native/$abi/sqlite3.o")
            val compileSqlite = tasks.register<Exec>("compileAndroidNativeSqlite") {
                val amalgamation = rootProject.file(".gradle/android-native/sqlite3.c")
                inputs.file(amalgamation)
                inputs.property("target", api)
                inputs.file(tools.resolve("bin/clang"))
                outputs.file(sqlite)
                doFirst { sqlite.get().asFile.parentFile.mkdirs() }
                commandLine(
                    tools.resolve("bin/clang"), api, "-Oz", "-fPIC", "-ffunction-sections", "-fdata-sections",
                    "-DSQLITE_ENABLE_FTS4", "-DSQLITE_OMIT_LOAD_EXTENSION", "-DSQLITE_THREADSAFE=1",
                    "-c", amalgamation, "-o", sqlite.get().asFile,
                )
            }

            val kotlin = extensions.getByType<KotlinMultiplatformExtension>()
            val native = kotlin.targets.withType<KotlinNativeTarget>().single { it.konanTarget.family == Family.ANDROID }
            val konan = native.konanTarget.name
            val exports = file("nia.map")

            tasks.register<Sync>("stageComposeAssets") {
                from(native.compilations.getByName("main").defaultSourceSet.resources)
                into(layout.buildDirectory.dir("native/assets"))
            }

            native.binaries.sharedLib {
                baseName = "nia"
                freeCompilerArgs += "-Xoverride-konan-properties=" +
                    "targetToolchain.${HostManager.host.name}-$konan=$tools;targetSysRoot.$konan=$tools/sysroot"
                linkerOpts(
                    api,
                    "--sysroot=$tools/sysroot",
                    sqlite.get().asFile.absolutePath,
                    "-Wl,--no-undefined,-z,max-page-size=16384",
                )
                val link = linkTaskProvider
                link.configure {
                    dependsOn(compileSqlite)
                    inputs.file(sqlite)
                    inputs.file(exports)
                }
                if (buildType == NativeBuildType.RELEASE) {
                    binaryOption("smallBinary", "true")
                    binaryOption("latin1Strings", "true")
                    linkerOpts("-Wl,--version-script=$exports", "-Wl,--gc-sections,--icf=safe,--pack-dyn-relocs=android")
                }
                val variant = buildType.name.lowercase().replaceFirstChar(Char::uppercase)
                tasks.register<Sync>("stage${variant}JniLibs") {
                    dependsOn(link)
                    from(link.flatMap { it.outputFile }) { into(abi) }
                    into(layout.buildDirectory.dir("native/$variant/jniLibs"))
                }
            }
        }
    }
}
