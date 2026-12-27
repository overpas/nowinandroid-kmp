"""Collect the same SurfaceFlinger and scheduler metrics for HWUI and NativeActivity."""

import itertools
import math
import os
import statistics

from device import adb, package, shell
from perfetto.trace_processor import TraceProcessor

TRACE_CONFIG = b"""
buffers: { size_kb: 32768 fill_policy: RING_BUFFER }
data_sources: { config { name: "android.surfaceflinger.frametimeline" } }
data_sources: { config { name: "linux.process_stats" process_stats_config { scan_all_processes_on_start: true } } }
data_sources: { config { name: "linux.ftrace" ftrace_config {
  atrace_categories: "gfx"
  atrace_categories: "input"
  ftrace_events: "sched/sched_switch"
  ftrace_events: "sched/sched_process_exit"
  ftrace_events: "task/task_newtask"
  ftrace_events: "task/task_rename"
} } }
duration_ms: 30000
"""


def capture(path, gestures):
    remote = f"/data/misc/perfetto-traces/nia-{os.getpid()}.pftrace"
    pid = int(
        adb(
            "shell",
            "perfetto",
            "--background-wait",
            "-c",
            "-",
            "--txt",
            "-o",
            remote,
            stdin=TRACE_CONFIG,
        )
    )
    try:
        shell("; ".join(["sleep 0.4", *gestures, "sleep 0.8"]))
    finally:
        # Finalize this session and flush the file. The duration also caps abandoned traces.
        shell(f"kill -TERM {pid} && while [ -d /proc/{pid} ]; do sleep 0.1; done")
    try:
        adb("pull", remote, path)
    finally:
        shell(f"rm -f {remote}")


def percentile(values, fraction):
    """Nearest rank, for a non-empty population."""
    return sorted(values)[math.ceil(len(values) * fraction) - 1]


def native_swaps(pkg):
    # ART can rename the GL worker, so also accept a swap carrying the
    # NativeActivity buffer queue. Exclude HWUI and unrelated EGL helpers.
    return f"""
        SELECT th.utid, th.tid = p.pid AS direct FROM slice s
        JOIN thread_track t ON t.id = s.track_id
        JOIN thread th USING (utid) JOIN process p USING (upid)
        WHERE p.name = '{pkg}' AND s.name = 'eglSwapBuffers' AND (
            th.tid = p.pid OR th.name = 'SkikoRender'
            OR (th.name != 'RenderThread' AND EXISTS (
                SELECT 1 FROM descendant_slice(s.id) d
                WHERE instr(d.name, 'VRI[NativeActivity]') > 0
            ))
        )
    """


def cpu_by_thread(tp, pkg, app, events):
    """Sum app scheduler slices clipped to [down, up) for each gesture."""
    windows = ", ".join(
        f"({down.ts}, {up.ts})" for down, up in zip(events[::2], events[1::2])
    )
    if app == "native":
        render = f"""t.utid IN (
            SELECT utid FROM ({native_swaps(pkg)}) WHERE NOT direct
        )"""
    else:
        render = "t.name = 'RenderThread'"
    query = f"""
        WITH gestures(start, end) AS (VALUES {windows})
        SELECT start, CASE WHEN t.tid = p.pid THEN 'main'
                           WHEN {render} THEN 'render' ELSE 'other' END AS kind,
               SUM(MIN(s.ts + s.dur, end) - MAX(s.ts, start)) AS cpu
        FROM sched_slice s JOIN thread t USING (utid) JOIN process p USING (upid)
        JOIN gestures ON s.ts < end AND s.ts + s.dur > start
        WHERE p.name = '{pkg}' AND s.dur > 0
        GROUP BY start, kind
    """
    totals = dict(main=0, render=0, other=0)
    seen = set()
    for row in tp.query(query):
        totals[row.kind] += row.cpu
        seen.add(row.start)
    if len(seen) != len(events) // 2:
        raise RuntimeError(f"No app CPU time for a gesture in {pkg}")
    return totals


def analyze(path, app, gesture_count):
    pkg = package(app)
    with TraceProcessor(trace=str(path)) as tp:
        loss = list(
            tp.query(
                "SELECT name FROM stats WHERE severity IN ('data_loss', 'error') AND value > 0"
            )
        )
        if loss:
            raise RuntimeError(f"Incomplete trace {path}: {[row.name for row in loss]}")

        renderer = "hwui"
        if app == "native":
            # The native host falls back to raster if EGL initialization fails.
            # Never mix a fallback, or a different GL thread, into a result.
            gl = next(iter(tp.query(f"""
                SELECT COUNT(*) AS swaps, SUM(direct) AS direct
                FROM ({native_swaps(pkg)})
            """)))
            if not gl.swaps or gl.direct not in (0, gl.swaps):
                raise RuntimeError(f"Missing or inconsistent native GL swaps for {path}")
            renderer = "gl-main" if gl.direct else "gl-worker"

        # InputDispatcher timestamps the actual events sent to this activity. adb includes
        # its own setup time, and time between gestures includes fling and idle frames.
        input_events = f"""
            SELECT ts, name GLOB '*action=DOWN)' AS down FROM slice
            WHERE name GLOB 'publishMotionEvent(* {pkg}/*'
              AND (name GLOB '*action=DOWN)' OR name GLOB '*action=UP)')
            ORDER BY ts
        """
        events = list(tp.query(input_events))
        if [row.down for row in events] != [1, 0] * gesture_count:
            raise RuntimeError(f"Missing or unexpected input in {path}")

        # NativeActivity doesn't supply HWUI's app FrameTimeline. Match a buffer on the
        # measured layer to its parent SurfaceFlinger commit and the corresponding
        # *display* frame. Count only completed presentations and deduplicate commits.
        # Android 17 prefixes the activity layer with VRI- on the Pixel 9.
        presentations = f"""
            WITH commits AS (
              SELECT DISTINCT CAST(substr(c.name, 8) AS INTEGER) AS token
              FROM slice s CROSS JOIN ancestor_slice(s.id) c
              WHERE (s.name GLOB 'setBuffer {pkg}/* - hasBuffer=true'
                     OR s.name GLOB 'setBuffer VRI-{pkg}/* - hasBuffer=true')
                AND c.name GLOB 'commit [0-9]*'
            )
            SELECT DISTINCT a.ts + a.dur AS presented
            FROM commits c JOIN actual_frame_timeline_slice a
              ON a.display_frame_token = c.token AND a.layer_name IS NULL
            WHERE a.dur > 0 AND a.present_type IN ('Early Present','On-time Present','Late Present')
            ORDER BY presented
        """
        frames = [row.presented for row in tp.query(presentations)]

        totals = cpu_by_thread(tp, pkg, app, events)
        period = next(iter(tp.query("""
            SELECT MIN(c.value) AS low, MAX(c.value) AS high
            FROM counter c JOIN counter_track t ON t.id = c.track_id
            WHERE t.name GLOB 'VSP-period *' AND c.value > 0
        """)))
    return dict(
        renderer=renderer, vsp_period_min_ns=period.low, vsp_period_max_ns=period.high,
        **metrics(events, frames, totals),
    )


def metrics(events, frames, totals):
    """Count only presentations within a drag, excluding gaps between gestures."""
    intervals = []
    first = []
    total_ns = count = 0
    for down, up in zip(events[::2], events[1::2], strict=True):
        start, end = down.ts, up.ts
        times = [t for t in frames if start <= t < end]
        if len(times) < 2:
            raise RuntimeError("No measurable scrolling during gesture")
        total_ns += end - start
        count += len(times)
        first.append((times[0] - start) / 1e6)
        intervals.extend((b - a) / 1e6 for a, b in itertools.pairwise(times))

    cpu_ns = sum(totals.values())
    return {
        "gestures": len(events) // 2,
        "gaps": len(intervals),
        "gaps_over_25_ms": sum(ms > 25 for ms in intervals),
        **{f"{kind}_cpu_ms_per_frame": round(ns / 1e6 / count, 3) for kind, ns in totals.items()},
        "active_ms": round(total_ns / 1e6, 2),
        "frames": count,
        "fps": round(count * 1e9 / total_ns, 2),
        "first_frame_ms": round(statistics.median(first), 2),
        "interval_p50_ms": round(statistics.median(intervals), 2),
        "interval_p95_ms": round(percentile(intervals, 0.95), 2),
        "cpu_ms_per_s": round(cpu_ns * 1000 / total_ns, 2),
        "cpu_ms_per_frame": round(cpu_ns / 1e6 / count, 2),
    }
