"""Device operations shared by correctness checks and the Android comparison."""
import os
import re
import subprocess
import time
from xml.etree import ElementTree

BASE = "com.skydoves.nowinandroid"
APPS = {
    "upstream": f"{BASE}/.MainActivity",
    "jvm": f"{BASE}.benchmark/{BASE}.MainActivity",
    "native": f"{BASE}.nativeapp/android.app.NativeActivity",
}
TOPICS = ("Headlines", "UI", "Compose")
ARTICLE = "The new Google Pixel Watch is here"


def package(app):
    return APPS[app].split("/")[0]


def adb(*args, stdin=None):
    return subprocess.run(
        ["adb", *map(str, args)], input=stdin, stdout=subprocess.PIPE, check=True, timeout=120
    ).stdout.decode().strip()


def shell(command):
    return adb("shell", command)


def stop(app):
    shell(f"am force-stop {package(app)}")


def launch(app, warm=False):
    flags = "-f 0x10008000" if warm else ""  # NEW_TASK | CLEAR_TASK
    result = shell(
        f"am start -W {flags} -a android.intent.action.MAIN "
        f"-c android.intent.category.LAUNCHER -n {APPS[app]}"
    )
    fields = dict(re.findall(r"^(\w+): (.+)$", result, flags=re.MULTILINE))
    if fields.get("Status") != "ok" or fields.get("LaunchState") != ("WARM" if warm else "COLD"):
        raise RuntimeError(result)
    return int(fields["TotalTime"])


def reset(app):
    pkg = package(app)
    if shell(f"pm clear {pkg}") != "Success":
        raise RuntimeError(f"Cannot reset {pkg}")
    if int(shell("getprop ro.build.version.sdk")) >= 33:
        shell(f"pm grant {pkg} android.permission.POST_NOTIFICATIONS")


def center(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node["bounds"]))
    return (x1 + x2) // 2, (y1 + y2) // 2


class Screen:
    def __init__(self, app):
        path = f"/data/local/tmp/nia-kmp-{os.getpid()}.xml"
        xml = shell(f"trap 'rm -f {path}' EXIT; uiautomator dump {path} >/dev/null && cat {path}")
        tree = ElementTree.fromstring(xml)
        self.nodes = [n for n in tree.iter("node") if n.get("package") == package(app)]
        self.labels = [n.get("text").strip() or n.get("content-desc") for n in self.nodes]
        self.checked = {
            n.get("text").strip() or n.get("content-desc")
            for parent in self.nodes if parent.get("checked") == "true"
            for n in parent.iter("node")
        }

    def find(self, text):
        for node in self.nodes:
            if text in (node.get("text").strip(), node.get("content-desc")):
                return node.attrib
        raise RuntimeError(f"Missing {text!r} in {list(filter(bool, self.labels))[:25]}")

    def tap(self, text):
        x, y = center(self.find(text))
        shell(f"input tap {x} {y}")

    def has_article(self):
        return any(ARTICLE in text for text in self.labels)


def wait_for(app, *labels):
    for attempt in range(4):
        try:
            screen = Screen(app)
            for label in labels:
                screen.find(label)
            return screen
        except (RuntimeError, subprocess.CalledProcessError, ElementTree.ParseError):
            if attempt == 3:
                raise
            time.sleep(0.5)


def verify_feed(app):
    screen = wait_for(app, "For you", "Bookmark")
    if not screen.has_article() or "Done" in screen.labels:
        raise RuntimeError(f"Unexpected subscribed feed in {app}")
    return screen


def subscribe(app):
    screen = wait_for(app, *TOPICS, "Done")
    for topic in TOPICS:
        screen.tap(topic)
        time.sleep(0.3)
    selected = wait_for(app, "Done", "Bookmark")
    if not selected.checked.issuperset(TOPICS):
        raise RuntimeError(f"Expected all three topics in {app}, found {selected.checked}")
    selected.tap("Done")
    verify_feed(app)
