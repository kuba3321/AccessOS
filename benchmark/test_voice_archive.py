"""Synthetic files and worker events only. Import no AVD launcher."""
import contextlib
import io
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import threading
import unittest
from unittest.mock import Mock, patch
import wave

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
try:
    import VoiceArchive as archive
finally:
    sys.path.pop(0)


class ArchiveChecks(unittest.TestCase):
    def setUp(self):
        context = contextlib.ExitStack()
        self.addCleanup(context.close)
        self.log = context.enter_context(contextlib.redirect_stdout(io.StringIO()))
        self.folder = Path(context.enter_context(tempfile.TemporaryDirectory()))
        self.plan = dict(mode="online", turns=[dict(q="Test", review="Ocena")])
        self.events = ['metric {"turn":1,"outcome":"played"}', "session_stop"]
        self.tail = ['judgment {"turn":1,"verdict":{"missing":[]}}',
                     'meter {"jobsStarted":0,"qwenMicroUsd":437}']
        self.source = self.folder / "answer1.wav"
        self.target = self.folder / "report.json"
        (self.folder / "delay1.txt").write_text("125", encoding="ascii")
        self.wav()

    def wav(self, data=b"\x00\x02" * 640, rate=16000):
        with wave.open(str(self.source), "wb") as out:
            out.setparams((1, 2, rate, 0, "NONE", ""))
            out.writeframes(data)

    def report(self):
        return json.loads(self.target.read_text(encoding="utf-8"))

    def save(self, completed=True):
        return archive.save_daily(self.folder, self.plan, tuple(self.events), completed)

    def test_local_cue_separate_from_first_signal_and_answer(self):
        self.events = ["speech", "processing", "cue_compare 1678", *self.events, *self.tail]
        result = self.save()
        self.assertEqual(result["turns"][0]["localCue"], dict(stage="compare", clipMs=1678))
        self.assertEqual(result["turns"][0]["avdFirstMs"], 125)
        self.events.insert(3, "cue_check 820")
        self.assertIn("unexpected_cue", self.save(False)["issues"])

    def test_an_interrupted_operation_needs_evidence_of_a_late_discard(self):
        self.plan["scenes"] = ["d3-anuluj"]
        self.plan["turns"] *= 5
        self.events += self.tail
        for n in range(2, 6):
            self.events.append("metric " + json.dumps(dict(turn=n, outcome="interrupted" if n == 4 else "played")))
            if n != 4:
                self.events.append("judgment " + json.dumps(dict(turn=n, verdict={})))
        self.assertIn("incomplete_events", self.save(False)["issues"])
        self.events.append("retired_mail")
        self.assertNotIn("incomplete_events", self.save(False)["issues"])

    def test_wait_then_bounded_join_consumes_last_judgment_and_meter(self):
        bridge, worker, eof = Mock(), Mock(), threading.Event()
        bridge.wait.return_value = 0

        def finish_reading(timeout):
            self.assertTrue(0 < timeout <= 5)
            bridge.stdin.close.assert_called_once()
            bridge.wait.assert_called_once()
            self.events.extend(self.tail)
            eof.set()

        worker.join.side_effect = finish_reading
        worker.is_alive.return_value = False
        archive.finish_bridge(bridge, worker, eof)
        worker.join.assert_called_once()
        before = self.source.read_bytes()
        self.save()
        saved = self.report()
        self.assertTrue(saved["technicalChecksPassed"])
        self.assertTrue(saved["archiveComplete"])
        self.assertEqual(saved["meter"]["qwenMicroUsd"], 437)
        self.assertEqual(saved["turns"][0]["evidence"]["turn"], 1)
        self.assertEqual(saved["turns"][0]["captureStatus"], "ok")
        self.assertEqual(self.source.read_bytes(), before)
        self.assertTrue((self.folder / "replay1.wav").is_file())
        self.assertFalse(list(self.folder.glob("*.tmp")))

    def test_worker_must_reach_eof_even_after_a_clean_process_exit(self):
        for alive in (True, False):
            bridge, worker = Mock(), Mock()
            bridge.wait.return_value = 0
            worker.is_alive.return_value = alive
            with self.assertRaisesRegex(RuntimeError, "Incomplete bridge event stream"):
                archive.finish_bridge(bridge, worker, threading.Event())
            worker.join.assert_called_once()

    def test_process_failure_still_joins_reader(self):
        for timeout in (True, False):
            bridge, worker, eof = Mock(), Mock(), threading.Event()
            bridge.wait.side_effect = [subprocess.TimeoutExpired("synthetic", 10), 1] if timeout else [1]
            worker.join.side_effect = lambda **kwargs: eof.set()
            worker.is_alive.return_value = False
            with self.assertRaises(RuntimeError):
                archive.finish_bridge(bridge, worker, eof)
            worker.join.assert_called_once()
            self.assertEqual(bridge.kill.called, timeout)

    def test_invalid_missing_truncated_or_empty_wav_fails_only_after_retaining_meter(self):
        self.events.extend(self.tail)
        valid = self.source.read_bytes()
        for status, data in [("invalid", b"RIFF"), ("invalid", b"not a wav" * 40),
                             ("missing", None), ("truncated", valid[:-20])]:
            with self.subTest(status=status):
                if data is None:
                    self.source.unlink()
                else:
                    self.source.write_bytes(data)
                self.check_failed_capture(status)
        self.wav(data=b"")
        self.check_failed_capture("empty")
        self.wav(rate=8000)
        self.check_failed_capture("wrong_format")

    def check_failed_capture(self, status):
        with self.assertRaisesRegex(RuntimeError, "archive checks failed"):
            self.save()
        saved = self.report()
        self.assertTrue(saved["transportCompleted"])
        self.assertFalse(saved["technicalChecksPassed"])
        self.assertFalse(saved["archiveComplete"])
        self.assertEqual(saved["turns"][0]["captureStatus"], status)
        self.assertIn("capture_1_" + status, self.log.getvalue())
        self.assertEqual(saved["meter"]["qwenMicroUsd"], 437)
        self.assertNotIn("capture", saved["turns"][0])

    def test_replay_io_failure_preserves_counters_and_does_not_replace_a_prior_file(self):
        self.events.extend(self.tail)
        old = self.folder / "replay1.wav"
        old.write_bytes(b"old")
        with patch.object(archive, "signal", side_effect=OSError("PRIVATE_FIXTURE")):
            self.check_failed_capture("analysis_failed")
        self.assertEqual(old.read_bytes(), b"old")
        self.assertNotIn("PRIVATE_FIXTURE", self.log.getvalue() + self.target.read_text(encoding="utf-8"))
        self.assertFalse(list(self.folder.glob("*.tmp")))

    def test_partial_run_does_not_mask_original_failure_or_discard_valid_records(self):
        self.events.extend(self.tail)
        self.events.append('judgment {"turn":2,"note":"PRIVATE_FIXTURE"')
        self.plan["turns"].append(dict(q="Drugi test", review="Ocena"))
        saved = self.save(completed=False)
        self.assertFalse(saved["technicalChecksPassed"])
        self.assertIn("invalid_event", saved["issues"])
        self.assertEqual(saved["meter"]["qwenMicroUsd"], 437)
        self.assertEqual([t["captureStatus"] for t in saved["turns"]], ["ok", "missing"])
        self.assertNotIn("PRIVATE_FIXTURE", self.target.read_text(encoding="utf-8"))

    def test_report_is_replaced_as_a_single_complete_file(self):
        self.events.extend(self.tail)
        self.target.write_text("previous", encoding="utf-8")
        replace = os.replace

        def interrupt(source, target):
            if target == self.target:
                self.assertEqual(source.parent, self.folder)
                self.assertTrue(json.loads(source.read_text(encoding="utf-8"))["archiveComplete"])
                self.assertEqual(target.read_text(encoding="utf-8"), "previous")
                raise OSError("interrupted")
            return replace(source, target)

        with patch.object(archive.os, "replace", side_effect=interrupt), self.assertRaises(OSError):
            self.save()
        self.assertEqual(self.target.read_text(encoding="utf-8"), "previous")
        self.assertFalse(list(self.folder.glob("*.tmp")))

    def test_only_live_mode_requires_a_meter(self):
        self.events.append(self.tail[0])
        with self.assertRaisesRegex(RuntimeError, "archive checks failed"):
            self.save()
        self.assertIn("missing_meter", self.report()["issues"])
        self.plan["mode"] = "offline"
        self.assertTrue(self.save()["technicalChecksPassed"])
