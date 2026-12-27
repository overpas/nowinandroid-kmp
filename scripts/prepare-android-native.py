#!/usr/bin/env python3
"""Fetch pinned Android Native dependencies into this checkout's ignored Gradle cache."""
import hashlib
from pathlib import Path
import re
import subprocess
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / ".gradle/android-native"
ARCHIVES = OUT / "archives"
CENTRAL = "https://repo.maven.apache.org/maven2"
GOOGLE = "https://dl.google.com/dl/android/maven2"
RELEASE = "0.1.0-alpha.1"
COMPOSE = f"compose-android-native-{RELEASE}.zip"
COMPOSE_SHA = "a75339742ea8eb6e012de8082159a1df11001fd5d4b68bba2bdac317fad16c24"

# These libraries have portable Kotlin sources but omit androidNative variants.
UI = {
    "dev.zacsweers.metro:metrox-viewmodel:1.4.2":
        "7a3fa8712f1c1606ad9e115134cd7eecbe2c90f732c2cb67d12649aa60d00593",
    "dev.zacsweers.metro:metrox-viewmodel-compose:1.4.2":
        "600645ddfe8405fbe9990378b9228776bbc83713f9513195a122416e370ce0a3",
    "com.github.skydoves:compose-nav-graph-annotations:0.2.1":
        "53c550000e2aaa3578bf3293499031f29397dba398ada29825b87bef9bbb35e8",
    "androidx.lifecycle:lifecycle-viewmodel-navigation3:2.11.0":
        "3ff63c7a82578bf993bbdf224a050a1c657ebdc480d01afc3b34666fd334b244",
    "org.jetbrains.compose.material:material-icons-core:1.7.3":
        "b3f1be7fda4d13a6d938bb918275ddc143e9d6a2007727f284778480526f5f16",
    "org.jetbrains.compose.material:material-icons-extended:1.7.3":
        "4e23237644f7da35c391cc4c0263b95248605f499ab46f6d2c92d4fe48793d5a",
}


def verified(path, digest):
    if not path.is_file():
        return False
    sha = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            sha.update(chunk)
    return sha.hexdigest() == digest


def fetch(url, digest):
    destination = ARCHIVES / url.rsplit("/", 1)[1]
    if not verified(destination, digest):
        print("Downloading", destination.name, flush=True)
        partial = destination.with_suffix(destination.suffix + ".part")
        subprocess.run(["curl", "-qfsSL", "--retry", "3", "--connect-timeout", "15",
                        "--max-time", "900", "--output", str(partial), url], check=True)
        if not verified(partial, digest):
            raise ValueError(f"SHA-256 mismatch for {destination.name}")
        partial.replace(destination)
    return destination


def sources(coordinate, digest):
    group, artifact, version = coordinate.split(":")
    repo = GOOGLE if group.startswith("androidx.") else CENTRAL
    path = f"{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}-sources.jar"
    return ZipFile(fetch(f"{repo}/{path}", digest))


def install(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    if not path.is_file() or path.read_bytes() != data:
        path.write_bytes(data)


def compose():
    url = "https://github.com/overpas/compose-multiplatform-core/releases/download"
    archive = fetch(f"{url}/android-native-{RELEASE}/{COMPOSE}", COMPOSE_SHA)
    home = OUT / RELEASE
    marker = home / ".sha256"
    if (home / "maven").is_dir() and marker.exists() and marker.read_text() == COMPOSE_SHA:
        return
    print("Extracting Compose, Skiko and their license notices", flush=True)
    with ZipFile(archive) as bundle:
        for entry in bundle.namelist():
            if entry.startswith("maven/"):
                bundle.extract(entry, home)
    install(marker, COMPOSE_SHA.encode())


def ui():
    icons = next((ROOT / "core/designsystem/src/commonMain").rglob("NiaIcons.kt"))
    vectors = {name.replace(".", "/") + ".kt" for name in
               re.findall(r"^import (androidx\.compose\.material\.icons\.[\w.]+)", icons.read_text(), re.M)}
    pending = set(vectors)
    output = OUT / "ui"
    expected = set()
    for coordinate, digest in UI.items():
        with sources(coordinate, digest) as jar:
            for path in jar.namelist():
                group, _, relative = path.partition("/")
                if group != "commonMain" or not relative.endswith(".kt"):
                    continue
                if ":material-icons-" in coordinate and relative not in vectors:
                    continue
                pending.discard(relative)
                expected.add(output / relative)
                install(output / relative, jar.read(path))
    if pending:
        raise ValueError(f"Missing Material icons: {sorted(pending)}")
    for stale in set(output.rglob("*.kt")) - expected:
        stale.unlink()


def database():
    archive = fetch("https://www.sqlite.org/2026/sqlite-amalgamation-3550000.zip",
                    "c3408626159420e3096ff78825648787eb92e3e1250ecbae1ea096cfeb1fd782")
    with ZipFile(archive) as bundle:
        install(OUT / "sqlite3.c", bundle.read("sqlite-amalgamation-3550000/sqlite3.c"))
    with sources("app.cash.sqldelight:native-driver:2.4.1",
                 "7f675b8c6f07fe43d61dc52633697fc8aaadba30ee15cc4fa5def5ca0148f294") as jar:
        for path in jar.namelist():
            source_set, _, relative = path.partition("/")
            if source_set not in {"nativeMain", "nativeLinuxLikeMain", "linuxMain"} or not path.endswith(".kt"):
                continue
            data = jar.read(path)
            if source_set == "nativeLinuxLikeMain" and relative.endswith("/PoolLock.kt"):
                # On Bionic the POSIX mutex attribute is a scalar. Allocate the variable type.
                data, count = re.subn(rb"\bpthread_mutexattr_t\b", b"pthread_mutexattr_tVar", data)
                if count != 2:
                    raise ValueError("Unexpected SQLDelight mutex type")
            install(OUT / "driver" / path, data)


if __name__ == "__main__":
    ARCHIVES.mkdir(parents=True, exist_ok=True)
    ui()
    database()
    compose()
    print("Prepared Android Native dependencies in", OUT)
