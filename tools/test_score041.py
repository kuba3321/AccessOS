"""Replay adversarial log variants, without a model or a device."""
from pathlib import Path
import tempfile
import unittest

from Score041 import collect


class ScoreTest(unittest.TestCase):
    def replay(self, events):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for trial in (1, 2, 3):
                for prefix in ("done", "final"):
                    (root / f"{prefix}041r{trial}.log").touch()
            lines = ["CASE 15", "1.000 1 1 I MilaWalk: begin tasks=1"]
            lines.extend(f"{t}.000 1 1 I MilaWalk: {event}" for t, event in events)
            (root / "final041r1.log").write_text("\n".join(lines), encoding="utf8")
            return list(collect(root))

    def test_interrupted_refusal_is_not_a_success(self):
        started = [(4, "refusal=UNAVAILABLE")]
        for end in ([], [(16, "end=unavailable")], [(16, "end=audio-timeout")]):
            with self.subTest(end=end):
                rows = self.replay(started + end)
                self.assertEqual(len(rows), 1)
                self.assertFalse(rows[0]["correct"])

    def test_complete_refusal_requires_playback(self):
        events = [(4, "refusal=UNAVAILABLE"), (8, "refusal-played"), (8, "end=unavailable")]
        row, = self.replay(events)
        self.assertTrue(row["correct"])
        self.assertEqual((row["firstMs"], row["endMs"]), (3000, 7000))


if __name__ == "__main__":
    unittest.main()
