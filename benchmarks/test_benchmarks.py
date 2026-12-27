"""Host checks for launch parsing, the trace windows and completeness of comparisons."""
import itertools
from io import BytesIO
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch

from PIL import Image

import artwork
import code_size
import compare
import device
import scroll
import summarize


class Benchmarks(unittest.TestCase):
    def test_blank_artwork_fails(self):
        png = BytesIO()
        Image.new("RGB", (270, 600), "black").save(png, "PNG")
        for route in ("fresh", "feed", "interests"):
            self.assertFalse(artwork.contains_artwork(png.getvalue(), route))

    def test_size_counts_folded_functions_once(self):
        names = [
            "0010 08 t kfun:androidx.compose.ui.Foo#one",
            "0010 08 t kfun:androidx.compose.ui.Foo#two",
            "0018 04 t kfun:com.skydoves.nowinandroid.Bar#one",
            "0020 08 t kfun:kotlin.Code#one",
            "0020 08 t other",
        ]
        self.assertEqual(
            code_size.count_symbols(names, 16, 24),
            dict(compose_kfun=8, nia_kfun=4, shared_symbols=8, unattributed=4),
        )
        with self.assertRaisesRegex(ValueError, "Overlapping"):
            code_size.count_symbols(names + ["001a 04 t another"], 16, 24)

    def test_order_blocks(self):
        for apps in (("native", "jvm"), ("native", "jvm", "upstream")):
            expected = set(itertools.permutations(apps))
            orders = list(compare.orders(apps, 12))
            for start in range(0, 12, len(expected)):
                self.assertEqual(set(orders[start:start + len(expected)]), expected)

    def test_parse_drawn_ms(self):
        info = " TOTAL PSS:  44897   TOTAL RSS:    221093   TOTAL SWAP PSS: 21"
        pkg = device.package("jvm")
        logs = f"""999.122 1234 I ActivityTaskManager: Fully drawn {pkg}/.Activity: +570ms
1001.000 1234 I ActivityTaskManager: Fully drawn {pkg}.beta/.Activity: +5ms
1001.002 1234 I ActivityTaskManager: Fully drawn {pkg}/.Activity: +1s5ms"""
        metrics = compare.launch_metrics("jvm", 290, info, logs, 1000.0)
        self.assertEqual(metrics, dict(displayed_ms=290, fully_drawn_ms=1005, pss_kib=44897, rss_kib=221093))
        with self.assertRaises(RuntimeError):
            compare.launch_metrics("jvm", 290, info, logs, 999.0)
        with self.assertRaises(RuntimeError):
            compare.launch_metrics("jvm", 290, info, logs, 1002.0)

    def test_gaps_exclude_fling_and_idle(self):
        events = [SimpleNamespace(ts=t * 1_000_000) for t in [0, 100, 1000, 1100]]
        frames = [t * 1_000_000 for t in [5, 22, 55, 100, 110, 900, 1000, 1016, 1100]]
        metrics = scroll.metrics(events, frames, dict(main=5_000_000, render=10_000_000))
        self.assertEqual(metrics["frames"], 5)
        self.assertEqual(metrics["gaps"], 3)
        self.assertEqual(metrics["gaps_over_25_ms"], 1)
        self.assertEqual(metrics["interval_p95_ms"], 33)
        self.assertEqual(metrics["first_frame_ms"], 2.5)
        self.assertEqual(metrics["fps"], 25)
        self.assertEqual(metrics["cpu_ms_per_frame"], 3)
        self.assertEqual(metrics["main_cpu_ms_per_frame"], 1)
        self.assertEqual(metrics["cpu_ms_per_s"], 75)
        with self.assertRaises(RuntimeError):
            scroll.metrics(events, frames[:4], {})

    def test_trace_replay_requires_exact_csv_match(self):
        row = dict(scenario="feed", round="1", app="jvm", position="2", frames="190", period="")
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            trace = root / "feed-1-jvm.pftrace"
            with self.assertRaises(FileNotFoundError):
                summarize.verify_trace(root, row)
            trace.touch()
            with patch.object(scroll, "analyze", return_value=dict(frames=190, period=None)) as analyze:
                summarize.verify_trace(root, row)
                analyze.assert_called_once_with(trace, "jvm", 4)
                with self.assertRaisesRegex(ValueError, "frames"):
                    summarize.verify_trace(root, dict(row, frames="191"))
                with self.assertRaisesRegex(ValueError, "different metrics"):
                    summarize.verify_trace(root, dict(row, extra="1"))

    def test_incomplete_or_repeated_trials(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            path = root / "startup.csv"
            meta = dict(rounds=1, scenarios=["fresh"], packages={"native": {}, "jvm": {}})
            data = "scenario,round,app,position\nfresh,1,native,1\n"
            path.write_text(data)
            with self.assertRaisesRegex(ValueError, "Missing"):
                summarize.read(root, meta)
            path.write_text(data + "fresh,1,native,2\n")
            with self.assertRaisesRegex(ValueError, "Duplicate"):
                summarize.read(root, meta)
            path.write_text(data + "fresh,1,jvm,1\n")
            with self.assertRaisesRegex(ValueError, "launch order"):
                summarize.read(root, meta)
            path.write_text(data + "fresh,1,jvm,2\n")
            self.assertEqual(len(summarize.read(root, meta)), 2)


if __name__ == "__main__":
    unittest.main()
