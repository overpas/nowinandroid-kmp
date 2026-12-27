"""Run the installed release APKs on an idle English-language Android device."""

import argparse
import csv
import itertools
import json
import random
import re
import time
from pathlib import Path

import scroll
from artwork import verify_artwork
from device import APPS, TOPICS, launch, package, reset, shell, stop, subscribe, verify_feed, wait_for

STARTUP = ("fresh", "returning", "warm")
LISTS = ("feed", "interests")


def orders(apps, rounds):
    """Visit every launch order once per block with a reproducible permutation."""
    rng = random.Random(42)
    orders = list(itertools.permutations(apps))
    for i in range(rounds):
        if i % len(orders) == 0:
            rng.shuffle(orders)
        yield orders[i % len(orders)]


def metadata(apps):
    device = {
        prop: shell(f"getprop {prop}")
        for prop in (
            "ro.build.fingerprint",
            "ro.product.cpu.abi",
            "ro.build.version.sdk",
            "debug.hwui.renderer",
        )
    }
    device.update(
        model=shell("getprop ro.product.model"),
        soc=shell("getprop ro.soc.model"),
        egl=shell("getprop ro.hardware.egl"),
        display=shell("wm size; wm density"),
        graphics=shell("dumpsys SurfaceFlinger | grep -E 'GLES:|Name: Mali-' | head -1").strip(),
        animation_scale=shell("settings get global animator_duration_scale"),
        refresh_period_ns=int(shell("dumpsys SurfaceFlinger --latency | head -1")),
        page_size=int(shell("getconf PAGE_SIZE")),
        cpus=shell("cat /sys/devices/system/cpu/possible"),
        packages={},
    )
    for app in apps:
        pkg = package(app)
        path = shell(f"pm path {pkg}").removeprefix("package:")
        if not path.endswith("/base.apk") or "\n" in path:
            raise RuntimeError(f"Install a single APK for {pkg} before running this benchmark")
        device["packages"][app] = {
            "package": pkg,
            "apk_bytes": int(shell(f"stat -c %s {path}")),
            "sha256": shell(f"sha256sum {path}").split()[0],
        }
    return device


def verify_fresh(app):
    screen = wait_for(app, *TOPICS, "Done")
    if screen.checked.intersection(TOPICS) or "Bookmark" in screen.labels:
        raise RuntimeError(f"Unexpected subscriptions in fresh {app}")


def prepare(apps):
    for app in apps:
        reset(app)
        pkg = package(app)
        if shell(f"cmd package compile -f -m speed {pkg}") != "Success":
            raise RuntimeError(f"ART compilation failed for {app}")
        launch(app)
        verify_fresh(app)
        stop(app)
        print(f"Verified {app} first run", flush=True)


def prepare_feed(apps, artwork):
    for app in apps:
        reset(app)
        launch(app)
        subscribe(app)
        stop(app)
        launch(app)
        screen = verify_feed(app)
        if artwork:
            verify_artwork(app, "feed")
            screen.tap("Interests")
            wait_for(app, "Accessibility", "Follow interest")
            verify_artwork(app, "interests")
        stop(app)
        print(f"Verified {app} persisted feed", flush=True)


def startup(app, scenario):
    stop(app)
    if scenario == "fresh":
        reset(app)
    elif scenario == "warm":
        launch(app)
        verify_feed(app)
    shell("input keyevent HOME")
    time.sleep(0.8)
    warm = scenario == "warm"
    pid = shell(f"pidof {package(app)}") if warm else None
    since = float(shell("date +%s.%N"))
    displayed = launch(app, warm)
    time.sleep(3)
    info = shell(f"dumpsys meminfo {package(app)}")
    if warm and shell(f"pidof {package(app)}") != pid:
        raise RuntimeError(f"Process changed during warm start of {app}")
    logs = shell(
        f"logcat -d -v epoch -s ActivityTaskManager:I | grep -F 'Fully drawn {package(app)}/' || true"
    )
    metrics = launch_metrics(app, displayed, info, logs, since)
    if scenario == "fresh":
        verify_fresh(app)
    else:
        verify_feed(app)
    return metrics


def launch_metrics(app, displayed, info, logs, since):
    memory = re.search(r"TOTAL PSS:\s+(\d+)\s+TOTAL RSS:\s+(\d+)", info)
    report = re.compile(
        rf"^\s*([\d.]+).*Fully drawn {re.escape(package(app))}/.*?: \+(?:(\d+)s)?(?:(\d+)ms)?$"
    )
    matches = [
        m for line in logs.splitlines() if (m := report.match(line)) and float(m[1]) >= since
    ]
    if not memory or len(matches) != 1:
        raise RuntimeError(f"Missing or ambiguous launch metrics for {app}, since {since}")
    match = matches[0]
    full = 1000 * int(match[2] or 0) + int(match[3] or 0)
    return {
        "displayed_ms": displayed,
        "fully_drawn_ms": full,
        "pss_kib": int(memory[1]),
        "rss_kib": int(memory[2]),
    }


def scrolling(app, scenario, path, display, artwork):
    stop(app)
    launch(app)
    screen = verify_feed(app)
    interests = scenario == "interests"
    if interests:
        screen.tap("Interests")
        wait_for(app, "Accessibility", "Follow interest")

    width, height = map(int, re.findall(r"(\d+)x(\d+)", display)[-1])
    x, top, bottom = width // 2, round(height * 0.28), round(height * 0.74)
    down = f"input swipe {x} {bottom} {x} {top} 850"
    up = f"input swipe {x} {top} {x} {bottom} 850"

    # Warm layout and scrolling, return to the top, then measure only the active drags.
    shell(f"{down}; sleep 0.8; input swipe {x} {top} {x} {bottom} 420; sleep 1")
    marker = "Follow interest" if interests else "Bookmark"
    for attempt in range(4):
        screen = wait_for(app, marker)
        at_top = "Accessibility" in screen.labels if interests else screen.has_article()
        if at_top:
            break
        if attempt == 3:
            raise RuntimeError(f"{app} did not return to the top of {scenario}")
        shell(f"input swipe {x} {top} {x} {bottom} 300; sleep 1")

    if artwork:
        verify_artwork(app, scenario)
    cycles = 2
    scroll.capture(path, [down, "sleep 0.8", up, "sleep 0.8"] * cycles)
    wait_for(app, "Interests" if interests else "For you", marker)
    return scroll.analyze(path, app, cycles * 2)


def run(args):
    out = args.out
    out.mkdir(parents=True)
    apps = args.apps
    metadata_file = out / "device.json"
    device = metadata(apps)
    device.update(rounds=args.rounds, scenarios=args.scenarios, art="speed", artwork_checked=args.require_artwork)
    metadata_file.write_text(json.dumps(device, indent=2) + "\n")
    prepare(apps)
    seeded = False
    renderers = {}
    for scenario in args.scenarios:
        if scenario != "fresh" and not seeded:
            prepare_feed(apps, args.require_artwork)
            seeded = True
        for index, order in enumerate(orders(apps, args.rounds), start=1):
            for seq, app in enumerate(order, start=1):
                prefix = f"{scenario} {index}/{args.rounds} {app}"
                print(f"Starting {prefix}", flush=True)
                try:
                    if scenario in STARTUP:
                        metrics = startup(app, scenario)
                        if args.require_artwork:
                            verify_artwork(app, "fresh" if scenario == "fresh" else "feed")
                        log = out / "startup.csv"
                    else:
                        trace = out / f"{scenario}-{index}-{app}.pftrace"
                        metrics = scrolling(app, scenario, trace, device["display"], args.require_artwork)
                        log = out / "scroll.csv"
                        if renderers.setdefault(app, metrics["renderer"]) != metrics["renderer"]:
                            raise RuntimeError(f"Renderer changed for {app}")
                finally:
                    stop(app)
                row = dict(scenario=scenario, round=index, position=seq, app=app, **metrics)
                with log.open("a", newline="") as handle:
                    writer = csv.DictWriter(handle, fieldnames=row.keys(), lineterminator="\n")
                    if not handle.tell():
                        writer.writeheader()
                    writer.writerow(row)
                print(f"Finished {prefix} {metrics}", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apps", nargs="+", choices=APPS, default=["jvm", "native"])
    parser.add_argument("--rounds", type=int, default=6)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--scenarios", nargs="+", choices=STARTUP + LISTS, default=STARTUP + LISTS)
    parser.add_argument("--require-artwork", action="store_true", help="Verify remote images on a portrait phone")
    parser.add_argument("--reset", action="store_true", required=True, help="Clear the selected apps' data")
    args = parser.parse_args()
    if args.rounds < 1 or len(set(args.apps)) != len(args.apps):
        parser.error("Choose distinct APKs and a positive number of rounds")
    if len(set(args.scenarios)) != len(args.scenarios):
        parser.error("Duplicate scenario")
    if "fresh" in args.scenarios and args.scenarios[0] != "fresh":
        parser.error("Measure fresh before seeding subscriptions")
    run(args)
