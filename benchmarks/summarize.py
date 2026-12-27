"""Validate a complete comparison and print a Markdown table of per-run medians."""
import argparse
import csv
import itertools
import json
import statistics
from collections import defaultdict
from pathlib import Path

LAUNCH = (
    ("Display (ms)", "displayed_ms"),
    ("Fully drawn (ms)", "fully_drawn_ms"),
    ("PSS (MiB)", "pss_kib"),
    ("RSS (MiB)", "rss_kib"),
)
SCROLL = (
    ("FPS", "fps"),
    ("First presentation (ms)", "first_frame_ms"),
    ("P95 frame gap (ms)", "interval_p95_ms"),
    ("Gaps over 25 ms (%)", "slow_percent"),
    ("App CPU (ms/frame)", "cpu_ms_per_frame"),
    ("Main CPU (ms/frame)", "main_cpu_ms_per_frame"),
    ("Render CPU (ms/frame)", "render_cpu_ms_per_frame"),
    ("App CPU (ms/s)", "cpu_ms_per_s"),
)


def read(directory, meta):
    rounds = range(1, meta["rounds"] + 1)
    apps = meta["packages"].keys()
    expected = set(itertools.product(meta["scenarios"], rounds, apps))
    values = defaultdict(list)
    order = set()
    renderers = {}
    for name in ("startup", "scroll"):
        path = directory / f"{name}.csv"
        if not path.exists():
            continue
        with path.open(newline="") as handle:
            for row in csv.DictReader(handle):
                case, index, app, position = (
                    row["scenario"], int(row["round"]), row["app"], int(row["position"])
                )
                trial = case, index, app
                if trial not in expected:
                    raise ValueError(f"Duplicate or unexpected trial {trial}")
                expected.remove(trial)
                if not 1 <= position <= len(apps) or (case, index, position) in order:
                    raise ValueError(f"Invalid launch order for {trial}")
                order.add((case, index, position))
                if name == "scroll":
                    if renderers.setdefault(app, row["renderer"]) != row["renderer"]:
                        raise ValueError(f"Inconsistent renderer for {app}")
                    row["slow_percent"] = 100 * int(row["gaps_over_25_ms"]) / int(row["gaps"])
                values[case, app].append(row)
    if expected:
        raise ValueError(f"Missing {len(expected)} trial(s), including {min(expected)}")
    return values


def render(directory):
    meta = json.loads((directory / "device.json").read_text())
    apps = list(meta["packages"])
    values = read(directory, meta)
    lines = [
        f'Runs per app and scenario — {meta["rounds"]}. Each cell shows the median.',
        "",
        "| Scenario | Metric | " + " | ".join(apps) + " |",
        "|---|---|" + "---:|" * len(apps),
    ]

    def line(case, label, numbers):
        cells = " | ".join(f"{value:.2f}" for value in numbers)
        lines.append(f"| {case} | {label} | {cells} |")

    line("Release", "APK (MiB)", [meta["packages"][app]["apk_bytes"] / 2**20 for app in apps])
    for case in meta["scenarios"]:
        for label, key in SCROLL if case in ("feed", "interests") else LAUNCH:
            divisor = 1024 if key.endswith("_kib") else 1
            line(case, label, [
                statistics.median(float(row[key]) for row in values[case, app]) / divisor
                for app in apps
            ])
    return "\n".join(lines)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path)
    print(render(parser.parse_args().directory))
