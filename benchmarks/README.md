# Comparing the two Android builds

The [Android 16 ARM64 emulator results](results/arm64-api36/README.md) include startup,
memory, scrolling, CPU usage, [release screenshots and APK sizes](results/arm64-api36/release.md).

The default comparison runs the JVM and Android Native implementations of the same KMP app.
Both use `NiaAppRoot`, the six upstream features, Metro, SQLDelight, a foreground sync
coroutine, the same preferences and the Ktor image loader. There is one native APK.
Perfetto verifies which thread submits its OpenGL ES buffers. A software fallback fails the run.

| Runner name | Android package | Contents |
|---|---|---|
| `jvm` | `com.skydoves.nowinandroid.benchmark` | Android Compose on ART, including the shared dependency changes |
| `native` | `com.skydoves.nowinandroid.nativeapp` | Kotlin/Native + Compose Android Native with Skiko |
| `upstream` (optional) | `com.skydoves.nowinandroid` | Unmodified skydoves release at [402e84e](https://github.com/skydoves/nowinandroid-kmp/commit/402e84e06fd4c4e191e67efde662a175813c2477) with Room 3, DataStore, Landscapist and WorkManager |

The optional reference shows how much the dependency changes themselves affect the JVM app.
The Android backends still differ in platform services, SQLite drivers, image codecs and
Compose versions. CPU and memory include the entire app process.

## Reproduce

Run these commands at the root of the checkout with the [native prerequisites](../androidNative/README.md).
Use a dedicated, unlocked English-language portrait phone or emulator. The runner needs a recent
Android build with input, scheduler and SurfaceFlinger FrameTimeline tracing.
Both comparison builds install alongside the regular JVM app.

```sh
python3 scripts/prepare-android-native.py
./gradlew -PandroidNative=arm64-v8a :app:nativeApp:assembleRelease
./gradlew -PniaBenchmark=true :app:androidApp:assembleRelease
adb install -r app/nativeApp/build/outputs/apk/release/nativeApp-release.apk
adb install -r app/androidApp/build/outputs/apk/release/androidApp-release.apk

python3.12 -m venv benchmarks/.venv
benchmarks/.venv/bin/python -m pip install -r benchmarks/requirements.txt
benchmarks/.venv/bin/python -m unittest discover -s benchmarks
```

**Both device scripts clear the selected packages' data.** Run them only on disposable test installs.
Use a new output directory for each run. Keep the screen on and leave the device alone.
The artwork check requires access to the demo's image hosts. For an intentionally offline run
omit `--require-artwork` and record that distinction.

```sh
benchmarks/.venv/bin/python benchmarks/smoke.py --reset
benchmarks/.venv/bin/python benchmarks/compare.py --reset --require-artwork \
    --rounds 6 --out benchmarks/runs/comparison
benchmarks/.venv/bin/python benchmarks/summarize.py benchmarks/runs/comparison
```

For a VM using Android Bridge, check `android-bridge status` first. Prefix each installation,
smoke test and comparison command with `android-bridge run`. Keep Gradle, the unit tests and
summary commands in the VM.

To include the upstream reference, build the exact base in a separate directory and add
`--apps upstream jvm native` to the comparison. The upstream package ID is also the
regular JVM release ID. Installing it replaces that app and the benchmark clears its data.

```sh
reference="$(mktemp -d)"
git archive 402e84e06fd4c4e191e67efde662a175813c2477 | tar -x -C "$reference"
(cd "$reference" && ./gradlew :app:androidApp:assembleRelease)
adb install -r "$reference/app/androidApp/build/outputs/apk/release/androidApp-release.apk"
```

## Method

The runner records device properties, display settings, installed APK sizes and hashes.
It grants notifications on API 33+, compiles installed DEX with ART's `speed` filter,
and performs an unmeasured launch. Within a scenario it shuffles all launch orders with
a fixed seed. Six rounds balance every position with both two and three packages.

* **Fresh** clears data and cold-starts the process into onboarding. The runner requires
  the original three topic choices and no subscriptions.
* **Returning** follows Headlines, UI and Compose before measurement, dismisses onboarding,
  kills the process and verifies the Pixel Watch story on restart. Each measured launch
  starts another cold process. The OS page cache stays intact in both cold scenarios.
* **Warm** recreates the activity with a populated feed. Android must report `WARM`
  and the process ID must stay unchanged.
* **Feed and Interests** start from the populated state. Each trial warms the list,
  verifies the first item and captures two pairs of 850 ms up/down swipes. Idle and fling
  intervals between the four drags are excluded.

Startup measures `am start -W` total time and the matching ActivityTaskManager
`Fully drawn` report for that launch. The shared For You predicate waits on sync, feed
and onboarding loading state. Remote image delivery can finish later. PSS and RSS are
sampled with `dumpsys meminfo` three seconds after display. Content checks happen after
timing and memory collection. WorkManager can start asynchronously in upstream.

The native window lacks HWUI's app frame timeline. [The analyzer](scroll.py) uses
InputDispatcher DOWN and UP timestamps for each drag, joins app-layer buffer commits
to completed SurfaceFlinger display frames and counts each presentation once.
FPS includes the initial drag latency. First presentation is the delay from DOWN to
the next presentation on this layer, which may include a press effect.
Frame gaps only compare consecutive presentations within the same drag.
A gap over 25 ms is a pacing indicator for 60 Hz displays. It differs from Android's
deadline-based jank metric. Scheduler slices are clipped to the same input windows.
CPU includes all app threads, excluding the separate compositor and GPU execution.

The runner saves the raw startup and scroll trials as CSV and the installation metadata
in `device.json`. Keep the larger traces in the ignored `benchmarks/runs/` directory.
The summary rejects missing or duplicated trials and reports medians across runs,
including the median of each run's nearest-rank P95 frame gap.

To verify a saved report against the original traces without a device, pass the directory
of CSV files and the directory of local traces. They can be the same directory. The check
stops at the first missing trace, unexpected column or differing measurement.

```sh
benchmarks/.venv/bin/python benchmarks/summarize.py benchmarks/results/arm64-api36 \
    --verify-traces benchmarks/runs/arm64-api36
```

## Native code size

Use the unstripped link output from the same ARM64 build. The script checks the APK's
executable section byte for byte, then groups the original symbols by name. Aliases
and folded functions count once. Only Kotlin functions with the relevant package prefix
are counted in the Compose and app groups. Other symbols include native code and
compiler-generated helpers. Constants, metadata and data sections are outside `.text`.

```sh
python3 benchmarks/code_size.py app/nativeApp/build/outputs/apk/release/nativeApp-release.apk \
    androidNative/launcher/build/bin/androidNativeArm64/releaseShared/libnia.so
```
