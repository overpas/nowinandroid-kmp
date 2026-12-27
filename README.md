<h1 align="center">Now in Android KMP</h1>

<p align="center">
  <a href="https://opensource.org/licenses/Apache-2.0"><img alt="License" src="https://img.shields.io/badge/License-Apache%202.0-blue.svg"/></a>
  <a href="https://android-arsenal.com/api?level=24"><img alt="API" src="https://img.shields.io/badge/API-24%2B-brightgreen.svg?style=flat"/></a>
  <a href="https://kotlinlang.org/docs/multiplatform.html"><img alt="Kotlin Multiplatform" src="https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF.svg"/></a>
  <a href="https://github.com/skydoves"><img alt="Profile" src="https://skydoves.github.io/badges/skydoves.svg"/></a>
  <a href="https://skydoves.github.io/nowinandroid-kmp/"><img alt="Web demo" src="https://img.shields.io/badge/Web-Live%20Demo-4285F4.svg"/></a>
</p>

<p align="center">
📱 Now in Android KMP is a full Kotlin Multiplatform port of Google's Now in Android sample, running the same screens, ViewModels, navigation, and data layer on <b>Android, iOS, desktop, and the browser</b> from one shared codebase.
</p>

<p align="center">
🌐 <b><a href="https://skydoves.github.io/nowinandroid-kmp/">Open the upstream web demo</a></b> to try the original KMP app in a browser.
</p>

> This fork adds an [Android Native build](androidNative/README.md) to [skydoves/nowinandroid-kmp at 402e84e](https://github.com/skydoves/nowinandroid-kmp/commit/402e84e06fd4c4e191e67efde662a175813c2477).
> The Android JVM and Kotlin/Native APKs share the original six feature modules.
> See the [ARM64 benchmark results](benchmarks/results/arm64-api36/README.md) or [run the comparison](benchmarks/README.md).

> [!IMPORTANT]
> This project is a port of [**Now in Android**](https://github.com/android/nowinandroid), designed and built by the Android team at Google and licensed under Apache 2.0. All of the product design, the app's content, its architecture guidance, and its demo data come from that project. This repository only moves it onto Kotlin Multiplatform; the original is the reference implementation and the place to look for the canonical Android version.

> [!NOTE]
> Every migration decision can be diffed against the source it came from. The upstream app is not
> vendored here, it is its own repository, so clone it wherever you like:
> `git clone https://github.com/android/nowinandroid.git`. The port was made against
> [`12f80da`](https://github.com/android/nowinandroid/commit/12f80da6518e161ed16a06a68e71fb8a873576d6),
> which is the commit to check out for a like-for-like diff.

<p align="center">
<img src="previews/screenshot.png"/>
</p>

## Platforms

The same design system, feature modules and data layer support these applications.

| Platform | Module | Run |
|---|---|---|
| Android JVM | `app/androidApp` | `./gradlew :app:androidApp:installDebug` |
| Android Native | `app/nativeApp` | [Prepare the native libraries and build the APK](androidNative/README.md) |
| iOS | `app/iosApp` | `./scripts/generate-xcodeproj.sh` then open `app/iosApp/NowInAndroid.xcodeproj` |
| Desktop | `app/desktopApp` | `./gradlew :app:desktopApp:run` |
| Web | `app/webApp` | `./gradlew :app:webApp:wasmJsBrowserDevelopmentRun`, or open the [live demo](https://skydoves.github.io/nowinandroid-kmp/) |

The iOS project is generated from `app/iosApp/project.yml` with [XcodeGen](https://github.com/yonaskolb/XcodeGen), and its "Compile Kotlin" build phase runs `:app:shared:embedAndSignAppleFrameworkForXcode`.

<a href="https://www.android.skydoves.me/">
<img src="https://github.com/user-attachments/assets/e014ce01-3461-40af-bb2a-eb44f3f55f36" width="13%" align="right"/>
</a>

## 📘 Manifest Android Interview

[Manifest Android Interview](https://android.skydoves.me/) is a comprehensive guide designed to enhance your Android development expertise through 108 interview questions with detailed answers, 162 additional practical questions, and 50+ "Pro Tips for Mastery" sections. The interview questions primarily focus on Android development—including the Framework, UI, Jetpack Libraries, and Business Logic—as well as Jetpack Compose, covering Fundamentals, Runtime, and UI.

<a href="https://howcomposeworks.com/">
<img src="https://github.com/user-attachments/assets/0f0f72fc-49ce-48b5-b3dd-f2c04e907f80" width="13%" align="right"/>
</a>

## 📗 Jetpack Compose Mechanisms Book

[Jetpack Compose Mechanisms](https://howcomposeworks.com/) takes you from "how to use Compose" into "how Compose actually works," tracing the AOSP source line by line through the compiler, runtime, and UI layers beneath every Composable, with practical, production-ready examples from the author's own Compose tooling and libraries. It then ties all three layers together into deep, real-world performance tuning, from stability inference to the skip decision. Fully updated for Kotlin 2.4.0 and Compose Compiler 2.4.0. [The Course: Jetpack Compose Mechanisms](https://doveletter.dev/course/compose) with 120+ practical questions with full answers and 240+ interactive assessments, +880 PDF page equivalents will enhance your Compose internals skills, and you can claim the certificate at the end.

<a href="https://github.com/doveletter">
<img src="https://github.com/user-attachments/assets/3ecd2a7b-9713-40cd-8817-fa568271cefa" width="13%" align="right"/>
</a>

## 🕊️ Dove Letter

If you're eager to dive deeper into Kotlin and Android, explore [Dove Letter](https://github.com/doveletter), a private subscription repository where you can learn, discuss, and share knowledge. To get more details about this unique opportunity, check out the [Learn Kotlin and Android With Dove Letter](https://medium.com/@skydoves/learn-kotlin-and-android-with-dove-letter-26265da11903) article.

## Tech stack & Open-source libraries

- [Kotlin Multiplatform](https://kotlinlang.org/docs/multiplatform.html) with [Compose Multiplatform](https://www.jetbrains.com/compose-multiplatform/), targeting Android, iOS (arm64 + simulator arm64), desktop (JVM), and the browser (wasmJs).
- [Coroutines](https://github.com/Kotlin/kotlinx.coroutines) + [Flow](https://kotlin.github.io/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.flow/) for asynchronous work, exactly as upstream.
- [Metro](https://github.com/ZacSweers/metro): compile-time dependency injection, replacing Hilt, which has no Kotlin/Native support. One `@DependencyGraph` per platform, every binding resolved at compile time, including the assisted `TopicViewModel` and `InterestsViewModel`.
- [Ktor](https://ktor.io/) uses OkHttp on Android JVM and desktop, a GET engine over Android’s HttpURLConnection on Kotlin/Native for Android, Darwin on iOS and fetch in the browser.
- Network calls return Kotlin `Result`. HTTP failures retain the Ktor response and transport failures retain their cause.
- [SQLDelight](https://sqldelight.github.io/sqldelight/) generates queries for the local SQLite cache, including full-text search.
- User preferences use kotlinx.serialization and atomic file replacement with [kotlinx-io](https://github.com/Kotlin/kotlinx-io). The browser uses localStorage.
- The Android builds share a Ktor image loader with bounded caches. iOS, desktop and web use [Landscapist](https://github.com/skydoves/landscapist).
- [Navigation 3](https://developer.android.com/guide/navigation/navigation-3): the back stack is a list of route objects the app owns. Upstream had already migrated to Navigation 3, so its multi-back-stack `Navigator`/`NavigationState` port over essentially unchanged, list-detail scene strategy and all.
- [Compose Navigation Graph](https://github.com/skydoves/compose-nav-graph): extracts the navigation graph at compile time from `@NavDestination`/`@NavEdge`, so a destination or transition cannot change unnoticed.
- [Compose HotSwan](https://hotswan.dev/): hot reload for the running Android app, wired as an opt-in Gradle flag.
- [Turbine](https://github.com/cashapp/turbine) and [kotlinx-coroutines-test](https://github.com/Kotlin/kotlinx.coroutines/tree/master/kotlinx-coroutines-test) for testing `Flow`.
- [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) for JSON, preferences, and the saved back stack, plus [KSP](https://github.com/google/ksp) for the navigation graph.

## Architecture

The layering is unchanged from [Google's official architecture guidance](https://developer.android.com/topic/architecture) and from the upstream app: a UI layer over a data layer, with a small domain layer of use cases, and dependencies pointing only downward.

<p align="center">
<img src="figure/architecture.png" width="880"/>
</p>

Every module above is a Kotlin Multiplatform module whose `commonMain` holds the real implementation. Platform source sets exist only where a platform genuinely differs, and each one is a named seam rather than a scattering of `if (isAndroid)` checks.

### What was platform-specific, and what replaced it

| Concern | Android original | Here |
|---|---|---|
| DI | Hilt / Dagger | Metro `@DependencyGraph`, one per platform |
| Networking | Retrofit + OkHttp | Ktor + Kotlin `Result`, engine per platform |
| Demo data | `assets/` + `AssetManager` | Compose Resources `Res.readBytes("files/…")` |
| Database | Room 2 (Android) | SQLDelight + SQLite, using a Web Worker in the browser |
| Preferences | Proto DataStore | JSON with atomic file replacement or browser localStorage |
| Images | Coil 2 | Ktor with platform decoders on Android, Landscapist elsewhere |
| Resources | `R.string` / `R.drawable` | Compose Resources, one `Res` per module |
| Connectivity | `ConnectivityManager` | `ConnectivityManager` / `NWPathMonitor` / interface poll / `navigator.onLine` |
| Time zone | `ACTION_TIMEZONE_CHANGED` | Broadcast on Android JVM, polling elsewhere |
| Notifications | `NotificationCompat` | Android framework or NotificationCompat, UNUserNotificationCenter, AWT tray |
| Background sync | WorkManager | WorkManager in the regular Android JVM app, app-scoped coroutine elsewhere |
| Deep links | Activity `SavedStateHandle` | app-scoped `DeepLinkStore` written by each platform's entry point |
| Jank tracking | JankStats | JVM JankMetricsState, external Perfetto comparisons for both Android builds |
| Open a link | Chrome Custom Tabs | Custom Tabs, Android URI handler, UIApplication.openURL, Desktop or window.open |

### Running in a browser

[The upstream demo](https://skydoves.github.io/nowinandroid-kmp/) tracks the original project. Run this fork locally with `./gradlew :app:webApp:wasmJsBrowserDevelopmentRun`.

The wasm target reuses `commonMain` unchanged; `wasmJsMain` joins the same `nonAndroidMain` source
set as iOS and desktop, so most platform seams are already satisfied. Three things are genuinely
browser-only:

- **The database runs in a Web Worker.** The SQLDelight worker in `app/webApp` uses the bundled
  SQLite WASM build. It translates the schema and prefix queries to the FTS5 syntax that build supports.
- **The database is in memory.** Persisting to OPFS requires the page to be cross-origin isolated,
  so the browser build re-syncs on load instead. Preferences still persist, in `localStorage`.
- **Topic icons are served from this origin.** The demo data points them at a Firebase Storage bucket
  that answers browsers without an `Access-Control-Allow-Origin` header, so the fetch is blocked
  before any decoder sees it. The nineteen icons are copied into the web app and requests rewritten
  to point there. Some news header images come from hosts with the same restriction and fall back to
  the placeholder; fixing those needs a proxy rather than a code change.

### Offline first

Reads come exclusively from the local database, so every screen renders without a network round trip. `changeListSync` fetches the change list since the last sync, deletes what the server deleted, pulls the changed models in batches of 40, and only then advances the stored version.

Search uses SQLite FTS4 over titles, content and topic descriptions on Android, desktop and iOS. The existing `*query*` spelling performs a prefix match.

## Building

```bash
# Android
./gradlew :app:androidApp:installDebug

# Android Native, one ABI per APK
python3 scripts/prepare-android-native.py
./gradlew -PandroidNative=arm64-v8a :app:nativeApp:assembleRelease

# Desktop
./gradlew :app:desktopApp:run

# Desktop installers (dmg / msi / deb)
./gradlew :app:desktopApp:packageDistributionForCurrentOS

# Web (wasmJs), served at localhost:8080
./gradlew :app:webApp:wasmJsBrowserDevelopmentRun

# iOS: generate the Xcode project, then build or open it
./scripts/generate-xcodeproj.sh
open app/iosApp/NowInAndroid.xcodeproj
```

Requires JDK 21 (the Gradle daemon toolchain is pinned in `gradle/gradle-daemon-jvm.properties`), the Android SDK, and Xcode plus [XcodeGen](https://github.com/yonaskolb/XcodeGen) for iOS.

> [!NOTE]
> The iOS targets are arm64 for both phones and Apple Silicon simulators.

## Testing

The shared test suite runs on the desktop JVM, Android host JVM and iOS simulator.

```bash
./gradlew desktopTest
./gradlew testAndroidHostTest
./gradlew iosSimulatorArm64Test
./gradlew spotlessCheck            # formatting and license headers
./gradlew navCheck                 # navigation graph baselines (all seven modules)
```

They cover the data layer (`changeListSync` incremental sync, deletion, first-run read marking,
notification fan-out), SQLDelight queries including the optional filters and many-to-many
join, preference persistence and serialization, Ktor success and failure paths,
all six feature ViewModels, the multi-back-stack `Navigator`, and `NiaAppState` under a real
composition via `runComposeUiTest`.

Three groups cannot run everywhere, and each is in a source set that says so:

| Where | Why |
|---|---|
| `nonAndroidTest`, SQLDelight DAO tests | desktop and iOS provide real SQLite test databases |
| `nonAndroidTest`, `runComposeUiTest` cases | an Android host test has no window to compose into |
| `desktopTest`, sync tests over the bundled demo JSON | Compose Resources needs a `Context` on Android, and a Kotlin/Native test binary is not handed a dependency's resource bundle |

The browser runs its own SQLite worker. Its asynchronous driver uses a different test environment
from the file-based drivers in `nonAndroidTest`.

## Hot reload

[Compose HotSwan](https://hotswan.dev/) reloads Compose changes into the app already running on the
device. Edit a composable, save, and the screen updates in place, keeping the state you had: the
topics you followed, how far you had scrolled, which screen you were on. No rebuild, no reinstall,
no navigating back to where you were.

<p align="center">
<img src="previews/hot-reload.gif" width="820"/>
</p>

## Find this library useful? :heart:
Support it by joining __[stargazers](https://github.com/skydoves/nowinandroid-kmp/stargazers)__ for this repository. :star: <br>
And __[follow](https://github.com/skydoves)__ me for my next creations! 🤩

## License

```
Designed and developed by 2026 skydoves (Jaewoong Eum)

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
