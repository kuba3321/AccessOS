"""Offline importer tests. Byte fixtures stay in a temporary directory, never played or exported."""
import io
import json
from pathlib import Path
import tempfile
import unittest
import wave

import Voices042 as voices


class VoiceImport(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        self.folder = self.root / "in" / "ada"
        self.folder.mkdir(parents=True)
        self.preview = self.folder / "preview.pcm"
        self.sample = bytes(range(256)) * 300
        self.preview.write_bytes(self.sample)
        self.out = self.root / "assets" / "mila42"

    def review(self):
        proposal = voices.inspect_sources(self.root)
        for record in proposal["files"]:
            record["verified"] = True
        return proposal

    def test_preview_alone_works_without_server_secrets(self):
        voices.install(self.root, self.review())
        self.assertEqual(self.sample, (self.out / "ada" / "preview.pcm").read_bytes())
        self.assertEqual(["ada/preview.pcm"],
                         [file.relative_to(self.out).as_posix() for file in self.out.rglob("*") if file.is_file()])

    def test_require_approval_and_unchanged_source_bytes_and_text(self):
        unapproved = voices.inspect_sources(self.root)
        with self.assertRaises(ValueError):
            voices.install(self.root, unapproved)
        wrong_text = self.review()
        wrong_text["files"][0]["text"] = "Próba"
        with self.assertRaises(ValueError):
            voices.install(self.root, wrong_text)
        changed = self.review()
        self.preview.write_bytes(self.sample[::-1])
        with self.assertRaises(ValueError):
            voices.install(self.root, changed)
        self.assertFalse(self.out.exists())

    def test_duplicate_previews_and_bad_files_are_rejected(self):
        other = self.root / "in" / "ewa"
        other.mkdir()
        (other / "preview.pcm").write_bytes(self.sample)
        with self.assertRaises(ValueError):
            voices.inspect_sources(self.root)
        for bad in [self.sample[:-1], bytes(48000), b"RIFF" + self.sample, self.sample * 50]:
            self.preview.write_bytes(bad)
            with self.assertRaises(ValueError):
                voices.inspect_sources(self.root)

    def test_six_cues_only_and_no_traversal_or_json_in_assets(self):
        for i, cue in enumerate(["listen", "wait", "search", "cancel", "confirm", "offline"]):
            (self.folder / (cue + ".pcm")).write_bytes(self.sample[2 * (i + 1):])
        (self.folder / "extra.json").write_text(json.dumps({"note": "leave outside APK"}))
        proposal = self.review()
        self.assertEqual(7, len(proposal["files"]))
        proposal["files"][0]["path"] = "../../unsafe.pcm"
        with self.assertRaises(ValueError):
            voices.install(self.root, proposal)
        voices.install(self.root, self.review())
        self.assertEqual(7, len(list((self.out / "ada").iterdir())))
        self.assertFalse((self.out / "ada" / "extra.json").exists())
        self.assertEqual(self.sample[2:], (self.out / "ada" / "listen.pcm").read_bytes())

    def test_wave_requires_mono_pcm16_24k_and_no_partial_publication(self):
        def wav(rate):
            stream = io.BytesIO()
            with wave.open(stream, "wb") as file:
                file.setparams((1, 2, rate, 0, "NONE", "NONE"))
                file.writeframes(self.sample[2:])
            return stream.getvalue()
        cue = self.folder / "confirm.wav"
        cue.write_bytes(wav(44100))
        with self.assertRaises(ValueError):
            voices.install(self.root, self.review())
        self.assertFalse(self.out.exists())
        cue.write_bytes(wav(24000))
        voices.install(self.root, self.review())
        self.assertEqual(self.sample[2:], (self.out / "ada" / "confirm.pcm").read_bytes())
        with self.assertRaises(FileExistsError):
            voices.install(self.root, self.review())


if __name__ == "__main__":
    unittest.main()
