# ARM64 release checks

These screenshots were taken before timing on the Android 16 ARM64 emulator.
For the feed and Interests, both builds follow Headlines, UI and Compose.
Both builds use the same For You source and
the same Pixel Watch article. Text rasterization, toolbar spacing and image scaling
can differ between platforms.

| JVM | Kotlin/Native |
|---|---|
| <img src="jvm-feed.png" alt="JVM feed with Pixel Watch article and topic chips" width="320"> | <img src="native-feed.png" alt="Native feed with the same article and topic chips" width="320"> |

<details>
<summary>Compare onboarding and Interests, including the SVG topic icons</summary>

| JVM | Kotlin/Native |
|---|---|
| <img src="jvm-fresh.png" alt="JVM onboarding with no topics selected" width="320"> | <img src="native-fresh.png" alt="Native onboarding with no topics selected" width="320"> |
| <img src="jvm-interests.png" alt="JVM topic list with Compose and Headlines checked" width="320"> | <img src="native-interests.png" alt="Native topic list with Compose and Headlines checked" width="320"> |

</details>

The device smoke test covered Saved, topic details, back navigation, dark theme selection,
search for Compose and state after process death. All three APKs, including the upstream
reference, contain identical `topics.json` and `news.json` files.

## Size on disk

| Payload in APK | Upstream | JVM | Kotlin/Native |
|---|---:|---:|---:|
| Entire APK | 7,529,625 B | 2,321,386 B | 27,115,013 B |
| Stored DEX | 2,150,338 B | 1,911,862 B | 8,842 B |
| Bundled `libsqliteJni.so` across four ABIs | 4,866,800 B | 0 B | 0 B |
| ARM64 `libnia.so` | 0 B | 0 B | 26,996,760 B |

The JVM APK uses platform SQLite. Native links its own SQLite, native Compose, Skia,
Kotlin runtime, other dependencies and app code into one uncompressed ELF library.
That library accounts for 99.6% of the native APK. Its load segments and ZIP entry
passed the 16 KiB alignment checks. These are local release APK sizes. Store downloads,
split APKs and installed app footprints can differ.

The [executable section breakdown](code-size.json) matches the APK's machine code to
the exact unstripped library. Of 16,820,948 bytes in `.text`, 5,951,540 bytes are Kotlin
functions named under `androidx.compose` and 814,520 are named under
`com.skydoves.nowinandroid`. Inlining, generated functions and native symbols limit
the attribution. Roughly 9.7 MiB of the library lies outside `.text`.

## Release builds by Android ABI

The [single-ABI build](../../../androidNative/README.md) linked and packaged all four
targets. Each APK passed signature verification and `zipalign -c -P 16 4`, contained one
`libnia.so`, exported `ANativeActivity_onCreate` and had 16 KiB aligned ELF load segments.
The DEX and assets were identical across the four APKs. Only ARM64 was run on the emulator.

| ABI | APK bytes | Stored `libnia.so` bytes | Verification |
|---|---:|---:|---|
| `arm64-v8a` | 27,115,013 | 26,996,760 | Packaging, feature checks and benchmarks |
| `armeabi-v7a` | 25,048,155 | 24,929,900 | Packaging |
| `x86_64` | 30,316,418 | 30,198,168 | Packaging |
| `x86` | 29,127,699 | 29,009,452 | Packaging |
