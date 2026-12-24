import contextlib
import importlib.util
import io
import json
from pathlib import Path
import tempfile
import unittest
import wave
from array import array

spec = importlib.util.spec_from_file_location("device_report", Path(__file__).resolve().parents[1] / "tools" / "DeviceReport.py")
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class ReportChecks(unittest.TestCase):
    def test_gain_preserves_source_and_never_clips(self):
        with tempfile.TemporaryDirectory() as path:
            src, dst = Path(path) / "raw.wav", Path(path) / "replay.wav"
            for peak in (0, 1000, 32767):
                with wave.open(str(src), "wb") as file:
                    file.setparams((1, 2, 16000, 0, "NONE", ""))
                    file.writeframes(array("h", (-peak, 0, peak)).tobytes())
                before = src.read_bytes()
                stats = module.signal(src, dst)
                self.assertEqual(src.read_bytes(), before)
                self.assertEqual(stats["peakDbfs"] is None, peak == 0)
                with wave.open(str(dst)) as file:
                    new = array("h", file.readframes(3))
                    self.assertLessEqual(max(map(abs, new)), 16422)
                    self.assertEqual(new[0], -new[2])

    def test_meter_gaps_missing_readings_and_excluded_content(self):
        with tempfile.TemporaryDirectory() as path, contextlib.redirect_stdout(io.StringIO()):
            target = Path(path)
            row = dict(turn=1, outcome="played", reads=[dict(name="storage", available=True)], microUsd=123)
            events = ["metric " + json.dumps(row), "plan_single", "plan_three", "fit_known", "fit_additional",
                      "untrusted arbitrary output", "session_stop"]
            def report(expected):
                return module.report(target, "example", True, events, {1: (1, 2)}, [(1.2, 100)], False, True, [expected])
            self.assertFalse(report({"storage"}))
            events.append('meter {"qwenMicroUsd":128}')
            self.assertFalse(report({"storage", "volume"}))
            self.assertTrue(report({"storage"}))
            text = (target / "example.json").read_text()
            self.assertNotIn("untrusted", text)
            self.assertEqual(json.loads(text)["unassignedMicroUsd"], 5)
            self.assertFalse(json.loads(text)["speechQualityReviewed"])
