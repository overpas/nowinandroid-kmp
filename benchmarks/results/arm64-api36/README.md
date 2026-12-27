# Android Native vs JVM on the same KMP screens

Android 16 ARM64 emulator, 27 December 2026 · [Method and reproduction](../../README.md)
· [Release screenshots and APK breakdown](release.md)

**The two builds delivered similar scrolling frame rates. The JVM build used less CPU
and memory and reported the feed ready sooner.** On a cold start with saved subscriptions,
native reached first display 7 ms earlier at the median, then reported fully drawn 146 ms later
than JVM. The first-display ranges overlap substantially.

## Builds and conditions

- **JVM** is the comparison APK with the same dependency changes, images and foreground
  sync strategy as native. **Native** runs those screens with Kotlin/Native and the
  [Compose Android Native alpha](https://github.com/overpas/compose-multiplatform-core/releases/tag/android-native-0.1.0-alpha.1).
  The feature, navigation, domain and model modules are unchanged from the base. Both
  APKs can be built from `5919524`.
- **Upstream** is a separate reference built from skydoves [402e84e](https://github.com/skydoves/nowinandroid-kmp/commit/402e84e06fd4c4e191e67efde662a175813c2477).
  Its libraries and scheduling differ from the comparison builds. On a cold start with saved
  subscriptions, the upstream app reported fully drawn in 300.5 ms, compared with 175.5 ms
  for the JVM comparison build.
- Six rounds per scenario, one of each possible order. All 90 trials passed the content and
  artwork checks. The installed releases used the ART speed filter. The native APK is
  ARM64 only. Both JVM APKs are universal. APK sizes were **2.21 MiB JVM**, **25.86 MiB native**
  and **7.18 MiB upstream**.
- The emulator used four virtual CPUs, 4 KiB pages, 1080 × 2400 pixels at 420 dpi, 60 Hz
  refresh, animator scale zero and Google’s OpenGL ES translator on an Apple M5.
  These results describe this emulator. A physical Pixel can have different performance.

## Startup and memory

Values are medians across the six launches. Time is measured from launch in milliseconds.
Memory is sampled three seconds after first display. PSS divides shared pages among processes,
while RSS counts resident pages in full.

| Scenario | Measurement | JVM | Native | Upstream |
|---|---|---:|---:|---:|
| Fresh install state | First display (ms) | 121 | 149 | 146 |
| | Fully drawn (ms) | 189 | 278.5 | 268 |
| | PSS (MiB) | 63.8 | 84.0 | 71.2 |
| | RSS (MiB) | 203.7 | 216.3 | 211.3 |
| Returning, cold process | First display (ms) | 149.5 | 142.5 | 181.5 |
| | Fully drawn (ms) | 175.5 | 321.5 | 300.5 |
| | PSS (MiB) | 61.8 | 92.1 | 83.8 |
| | RSS (MiB) | 200.6 | 221.0 | 223.2 |
| Returning, warm process | First display (ms) | 44 | 84 | 48.5 |
| | Fully drawn (ms) | 65.5 | 116 | 98.5 |
| | PSS (MiB) | 49.6 | 90.0 | 67.0 |
| | RSS (MiB) | 189.6 | 220.3 | 207.3 |

Returning first display ranged from 119–252 ms on JVM and 130–183 ms on native.
For each launch we also subtracted first display from fully drawn. That interval was
**24.5 ms JVM** (17–42 ms) and **169.5 ms native** (138–202 ms) at the median.
This is the clearest place to profile startup next. Both builds use the For You
readiness predicate. Android's reporting hooks differ and remote images may finish later.
These results alone cannot attribute the delay to the database, synchronization or rendering.

## Scrolling

Each trace covers four 850 ms drags. Timing uses presentations of the app layer on
the display, including the delay at the start of each drag. CPU measures scheduled app
thread time per presented frame. It excludes separate GPU and compositor work.
Every native trace used the OpenGL worker.

| List | Measurement | JVM | Native | Upstream |
|---|---|---:|---:|---:|
| Feed | Frames/s | 55.86 | 56.27 | 55.80 |
| | First presentation after touch (ms) | 59.78 | 60.51 | 61.42 |
| | P95 frame gap (ms) | 19.62 | 19.35 | 19.64 |
| | App CPU (ms/frame) | 4.74 | 5.92 | 4.77 |
| | Main thread CPU (ms/frame) | 1.72 | 1.99 | 1.71 |
| | Render thread CPU (ms/frame) | 2.65 | 3.60 | 2.72 |
| | Gaps over 25 ms, pooled | 2/1,123 | 6/1,127 | 5/1,125 |
| Interests | Frames/s | 55.65 | 57.11 | 55.80 |
| | First presentation after touch (ms) | 57.74 | 47.25 | 61.01 |
| | P95 frame gap (ms) | 19.44 | 19.09 | 19.98 |
| | App CPU (ms/frame) | 5.38 | 5.95 | 5.21 |
| | Main thread CPU (ms/frame) | 2.24 | 2.87 | 2.21 |
| | Render thread CPU (ms/frame) | 2.72 | 2.59 | 2.67 |
| | Gaps over 25 ms, pooled | 8/1,119 | 9/1,152 | 4/1,125 |

The feed cost **24.8% more CPU per frame** on native. Most of the gap is on the render
thread. On Interests the gap was **10.7%**, concentrated on the main thread. Percentages
use unrounded medians. All measurements except the pooled counts are medians of per-trial
values. First presentation can include a press effect. The fixed 25 ms threshold is a
pacing diagnostic for this display.

## Data

[Device, versions and APK hashes](device.json) · [54 launches](startup.csv)
· [36 scroll traces summarized](scroll.csv) · [Native executable bytes](code-size.json)

The 36 traces replayed to identical metrics across 144 gestures and 6,915 presentations.
The raw Perfetto files stay local in `benchmarks/runs/arm64-api36`.

```sh
benchmarks/.venv/bin/python benchmarks/summarize.py benchmarks/results/arm64-api36
```
