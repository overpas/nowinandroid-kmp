"""Measure ARM64 .text by symbol name, matching the unstripped link output to an APK."""

import argparse
import hashlib
import json
import os
import re
import subprocess
import tempfile
from collections import Counter, defaultdict
from pathlib import Path
from zipfile import ZipFile


def category(name):
    owner = name.partition("#")[0] + "."
    if owner.startswith("kfun:androidx.compose."):
        return "compose_kfun"
    if owner.startswith("kfun:com.skydoves.nowinandroid."):
        return "nia_kfun"
    if name.startswith("kfun:"):
        return "other_kfun"
    return "other_symbols"


def count_symbols(lines, start, length):
    # Constructors and identical code folding can give one range several names.
    ranges = defaultdict(set)
    end = start + length
    for line in lines:
        fields = line.split(maxsplit=3)
        if len(fields) != 4 or fields[2] not in {"t", "T", "W"}:
            continue
        address, size = (int(x, 16) for x in fields[:2])
        if size and start <= address < end:
            ranges[address, size].add(category(fields[3]))

    totals = Counter()
    cursor = start
    for (address, size), groups in sorted(ranges.items()):
        if address < cursor or address + size > end:
            raise ValueError("Overlapping or out-of-bounds symbol in .text")
        key = next(iter(groups)) if len(groups) == 1 else "shared_symbols"
        totals[key] += size
        cursor = address + size
    if not totals["nia_kfun"] or not totals["compose_kfun"]:
        raise ValueError("Use the unstripped Kotlin/Native Now in Android library")
    totals["unattributed"] = length - sum(totals.values())
    return dict(sorted(totals.items()))


def inspect(apk, library, llvm):
    def text_section(path):
        table = subprocess.check_output([llvm / "llvm-readelf", "-WS", path], text=True)
        match = re.search(r"\]\s+\.text\s+PROGBITS\s+(\w+)\s+(\w+)\s+(\w+)\s", table)
        if not match:
            raise ValueError(f"Missing .text in {path}")
        address, offset, size = (int(x, 16) for x in match.groups())
        with path.open("rb") as stream:
            stream.seek(offset)
            data = stream.read(size)
        if not data or len(data) != size:
            raise ValueError("Incomplete .text section")
        return address, data

    start, code = text_section(library)
    with ZipFile(apk) as archive, tempfile.TemporaryDirectory() as tmp:
        packed = Path(tmp) / "libnia.so"
        lib = archive.getinfo("lib/arm64-v8a/libnia.so")
        packed.write_bytes(archive.read(lib))
        dex = sum(item.compress_size for item in archive.infolist() if item.filename.endswith(".dex"))
        if (start, code) != text_section(packed):
            raise ValueError("APK and unstripped library have different .text sections")

    symbols = subprocess.check_output(
        [llvm / "llvm-nm", "--defined-only", "--print-size", library], text=True
    )
    return {
        "apk_sha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
        "apk_bytes": apk.stat().st_size,
        "stored_dex_bytes": dex,
        "stored_libnia_bytes": lib.compress_size,
        "libnia_bytes": lib.file_size,
        "text_sha256": hashlib.sha256(code).hexdigest(),
        "text_bytes": len(code),
        "by_symbol_bytes": count_symbols(symbols.splitlines(), start, len(code)),
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("library", type=Path, help="Unstripped libnia.so from the same build")
    args = parser.parse_args()
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT", ""))
    ndk = Path(os.environ.get("ANDROID_NDK_HOME", sdk / "ndk/29.0.14206865"))
    (llvm,) = (ndk / "toolchains/llvm/prebuilt").glob("*/bin")
    print(json.dumps(inspect(args.apk, args.library, llvm), indent=2))
