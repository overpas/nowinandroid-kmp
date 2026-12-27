# Android Native

The native launcher calls [the shared app](../app/shared/src/androidNativeMain/kotlin/com/skydoves/nowinandroid/NativeActivity.kt).
Both Android entry points compose `NiaAppRoot`. All six feature modules, their ViewModels,
Navigation 3 destinations, repositories and demo JSON come from the KMP project.
To check for feature edits, run `git diff 402e84e -- feature`.

## Build an APK

Use JDK 21, Python 3, curl, an Android SDK with platform 37 and NDK 29.0.14206865.
Set `ANDROID_HOME` to the SDK. Use the Gradle wrapper at the repository root.

```sh
python3 scripts/prepare-android-native.py
./gradlew -PandroidNative=arm64-v8a :app:nativeApp:assembleRelease
adb install -r app/nativeApp/build/outputs/apk/release/nativeApp-release.apk
adb shell am start -n com.skydoves.nowinandroid.nativeapp/android.app.NativeActivity
```

The APK requires Android 7.0 or newer. It uses the project's debug signing key for local tests.
Each build targets a single ABI. The build logic also accepts `armeabi-v7a`, `x86_64` and `x86`.
Each invocation writes the same APK path. Copy the APK before building another ABI.
The comparison uses ARM64. For the JVM build and performance tests see [benchmarks](../benchmarks/README.md).

The [preparation script](../scripts/prepare-android-native.py) downloads the
[Compose Android Native prerelease](https://github.com/overpas/compose-multiplatform-core/releases/tag/android-native-0.1.0-alpha.1),
SQLite and pinned source archives. It checks the SHA-256 digests and stores them in
`.gradle/android-native/` inside this checkout. The Compose archive includes the Skiko
artifacts and Android service callbacks. Run the script again after changing icon imports
or clearing that directory. No sibling checkout, local Maven installation or GitHub token
is required. Normal builds without `-PandroidNative` skip these projects and repositories.

The Compose Gradle plugin checks for `1.12.0` and warns about the UI and Foundation
versions during native builds. The pinned prerelease publishes those libraries as
`0.0.0-android-native`. The [native dependency rules](../build-logic/convention/src/main/kotlin/com/skydoves/nowinandroid/buildlogic/AndroidNative.kt)
select that version for Android Native. Other runtime classpaths keep their published versions.

## How the build fits together

* `:app:nativeApp` packages the framework's NativeActivity, launcher resources, Compose assets,
  the Android services DEX and `libnia.so`. The library exports `ANativeActivity_onCreate`.
* `:androidNative:launcher` provides this C entry point. It links `:app:shared` and the
  transitive KMP libraries, keeping the C export surface small. The native library plugin
  builds SQLite with FTS4 and links the object directly into `libnia.so`.
* The native Compose host supplies the window, input, accessibility and main dispatcher.
  The app creates a process-scoped Metro graph with Android files, database and cache
  directories. Native platform adapters handle permissions, deep links, notifications,
  settings, URLs, time zone, connectivity and full-draw reporting.
* The Gradle convention redirects native Compose, lifecycle, navigation and Skiko variants
  to the pinned repository. `:androidNative:ui` compiles the common sources for the Metro
  ViewModel helpers, navigation annotations, lifecycle navigation decorator and the
  Material icons imported by `NiaIcons`.

## Dependency changes

| Upstream KMP code | Implementation in this fork |
|---|---|
| Room 3 | SQLDelight 2.4.1 with the existing DAO contracts and version 1 tables. The Android JVM driver uses system SQLite. `:androidNative:sqlite` compiles SQLDelight's native driver with the Bionic mutex attribute type and an Android Native SQLiter variant. |
| DataStore and Okio | The same serialized preferences, guarded by a mutex and written atomically with kotlinx-io. The web app keeps localStorage. |
| Sandwich | Kotlin `Result` and Ktor response exceptions. The native engine supports the GET requests this app uses, via Android's HttpURLConnection with an 8 MiB response limit. |
| Landscapist on Android | A shared Ktor loader, memory and disk caches, and platform decoders for bitmaps and SVGs. Other platforms keep Landscapist. |
| WorkManager | The ordinary JVM APK retains WorkManager. The comparison JVM APK and native APK run the same foreground sync coroutine. They cannot schedule a background retry after process death. |

The default backend reads the bundled topics and news from Compose resources.
Artwork still comes from remote URLs. The native process uses Android services through JNI,
including networking and activity callbacks. The APK therefore contains a small amount of DEX
alongside the native code.
