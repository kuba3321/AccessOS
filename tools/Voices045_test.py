"""Private preview importer tests. Temporary byte fixtures only, never played."""
import hashlib
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import wave
import zipfile

import Voices045 as voices


class PreviewImport(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.source = self.root / "voices042" / "compare"
        self.source.mkdir(parents=True)
        self.dest = self.root / "voices045" / "assets"
        self.samples = {}
        expected = {}
        for profile in ("ada", "ewa", "iga", "ola", "zosia"):
            for number in (1, 2, 3):
                pcm = bytes([0, len(expected) + 1]) * 3000
                name = f"{profile}{number}"
                self.samples[f"mila45/{profile}/{number}.pcm"] = pcm
                expected[name] = hashlib.sha256(pcm).hexdigest()
                with wave.open(str(self.source / (name + ".wav")), "wb") as file:
                    file.setparams((1, 2, 24000, 0, "NONE", "NONE"))
                    file.writeframes(pcm)
        (self.source / "designs.json").write_text("private", encoding="utf-8")
        pinned = patch.dict(voices.EXPECTED, expected, clear=True)
        pinned.start()
        self.addCleanup(pinned.stop)

    def test_only_the_fifteen_pinned_tracks_are_installed_and_repeat_is_safe(self):
        voices.install(self.root)
        voices.install(self.root)
        files = {path.relative_to(self.dest).as_posix(): path.read_bytes()
                 for path in self.dest.rglob("*") if path.is_file()}
        self.assertEqual(self.samples, files)

    def test_swapping_two_recordings_fails_before_publication(self):
        a, b = self.source / "ada1.wav", self.source / "zosia3.wav"
        original = a.read_bytes()
        a.write_bytes(b.read_bytes())
        b.write_bytes(original)
        with self.assertRaises(ValueError):
            voices.install(self.root)
        self.assertFalse(self.dest.exists())

    def test_existing_unexpected_output_is_never_overwritten_or_trusted(self):
        voices.install(self.root)
        private = self.dest / "designs.json"
        private.write_text("private", encoding="utf-8")
        with self.assertRaises(ValueError):
            voices.install(self.root)
        self.assertEqual("private", private.read_text(encoding="utf-8"))

    def test_apk_check_rejects_truncation_and_unrecognized_preview_payloads(self):
        apk = self.root / "private.apk"
        def package(rows):
            with zipfile.ZipFile(apk, "w") as archive:
                for name, value in rows.items():
                    archive.writestr("assets/" + name, value)
        package(self.samples)
        voices.verify(apk)
        for extra in ({"mila45/ada/1.pcm": b""}, {"mila45/extra": b"x"}):
            package(self.samples | extra)
            with self.assertRaises(ValueError):
                voices.verify(apk)


if __name__ == "__main__":
    unittest.main()
