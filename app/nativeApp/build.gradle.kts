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
    alias(libs.plugins.android.application)
    id("nowinandroid.spotless")
}

android {
    namespace = "com.skydoves.nowinandroid.nativeapp"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()
    ndkVersion = "29.0.14206865"
    defaultConfig {
        applicationId = "com.skydoves.nowinandroid.nativeapp"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0"
        ndk { abiFilters += providers.gradleProperty("androidNative").get() }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
}

dependencies {
    // Java callbacks for platform services including back, accessibility and text input.
    implementation("org.jetbrains.compose.ui:ui-android-native-services:0.0.0-android-native")
}

val launcherResources = tasks.register<Sync>("launcherResources") {
    from(rootProject.file("app/androidApp/src/main/res")) {
        include("mipmap*/**", "drawable/ic_launcher*.xml", "values*/colors.xml")
    }
    from(rootProject.file("core/notifications/src/androidMain/res"))
    into(layout.buildDirectory.dir("generated/launcherRes"))
}

val launcher = evaluationDependsOn(":androidNative:launcher")
val assets = launcher.tasks.named<Sync>("stageComposeAssets")
androidComponents.onVariants { variant ->
    val libraries = launcher.tasks.named<Sync>(variant.computeTaskName("stage", "JniLibs"))
    variant.sources.res?.addStaticSourceDirectory(launcherResources.get().destinationDir.path)
    variant.sources.assets?.addStaticSourceDirectory(assets.get().destinationDir.path)
    variant.sources.jniLibs?.addStaticSourceDirectory(libraries.get().destinationDir.path)
    variant.lifecycleTasks.registerPreBuild(launcherResources)
    variant.lifecycleTasks.registerPreBuild(assets)
    variant.lifecycleTasks.registerPreBuild(libraries)
}
