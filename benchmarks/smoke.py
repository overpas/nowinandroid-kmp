"""Run a cross-backend functional check against the installed comparison APKs."""
import argparse
import time

from device import launch, reset, shell, stop, subscribe, verify_feed, wait_for


def run(app):
    reset(app)
    launch(app)
    subscribe(app)
    feed = verify_feed(app)
    feed.tap("Bookmark")
    time.sleep(0.5)
    feed.tap("Saved")
    saved = wait_for(app, "Unbookmark")
    if not saved.has_article():
        raise RuntimeError(f"Saved the wrong story in {app}")
    saved.tap("Interests")
    wait_for(app, "Accessibility", "Unfollow interest").tap("Accessibility")
    wait_for(app, "NOT FOLLOWING", "Accessibility", "Bookmark", "Back")
    shell("input keyevent BACK")
    wait_for(app, "Accessibility", "Settings").tap("Settings")
    dialog = wait_for(app, "Dark mode preference", "Dark", "OK")
    dialog.tap("Dark")
    time.sleep(0.5)
    wait_for(app, "OK").tap("OK")
    time.sleep(0.5)
    wait_for(app, "Search").tap("Search")
    wait_for(app, "Recent searches")
    shell("input text Compose")
    wait_for(app, "Clear search text", "Topics", "Updates", "Bookmark")
    print(f"{app}: topic, saved story, back, settings and full-text search passed", flush=True)

    stop(app)
    launch(app)
    wait_for(app, "Settings", "Unbookmark").tap("Settings")
    dialog = wait_for(app, "OK")
    if "Dark" not in dialog.checked:
        raise RuntimeError(f"Dark theme did not persist in {app}")
    dialog.tap("OK")
    wait_for(app, "Saved").tap("Saved")
    if not wait_for(app, "Unbookmark").has_article():
        raise RuntimeError(f"Missing saved article after restart in {app}")
    stop(app)
    print(f"{app}: follows, bookmark and theme survived process death", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apps", nargs="+", choices=["jvm", "native"], default=["jvm", "native"])
    parser.add_argument("--reset", action="store_true", required=True, help="Clear these test apps' data")
    for target in parser.parse_args().apps:
        run(target)
