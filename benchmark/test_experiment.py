import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from experiment import load_payload, prepare


class ExperimentTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)/"batch"
        self.meta = prepare(self.root, 7129, 2312)
        self.order = [json.loads(line) for line in (self.root/"order.jsonl").read_text().splitlines()]

    def test_paired_design_is_repeated_and_order_is_balanced(self):
        self.assertEqual(self.meta["slots"], 360)
        self.assertEqual(self.meta["channels_approved"], [])
        self.assertEqual(self.meta["providers"], [])
        seen = set()
        first = {}
        for a,b in zip(self.order[::2], self.order[1::2]):
            self.assertEqual({a["config"], b["config"]}, {"A","B"})
            self.assertEqual({**a, "config": b["config"]}, b)
            first.setdefault(a["id"],set()).add(a["config"])
            for row in (a,b):
                seen.add((row["id"],row["repeat"],row["config"]))
        self.assertEqual(len(seen),360)
        self.assertEqual(len(first),60)
        self.assertTrue(all(values == {"A","B"} for values in first.values()))

    def test_adapter_only_sees_minimal_inputs(self):
        images = set()
        for row in self.order:
            payload, png = load_payload(self.root,row)
            self.assertEqual(set(payload), {"utterance","context"})
            self.assertFalse({"image","gold","sandbox"} & payload["context"].keys())
            if png:
                self.assertTrue(png.startswith(b"\x89PNG"))
                images.add(row["id"])
        self.assertEqual(len(images),4)

    def test_changed_prompt_or_image_is_rejected(self):
        slot = next(row for row in self.order if row["channel"] == "image+text")
        folder = self.root/slot["split"]
        png = folder/(slot["id"]+".png")
        png.write_bytes(b"modified")
        with self.assertRaises(ValueError):
            load_payload(self.root,slot)
        first = self.order[0]
        path = self.root/first["split"]/"inputs.jsonl"
        items = [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines()]
        for item in items:
            item["utterance"] = "modified"
        path.write_text("\n".join(map(json.dumps,items)), encoding="utf-8")
        with self.assertRaises(ValueError):
            load_payload(self.root,first)
        with self.assertRaises(FileExistsError):
            prepare(self.root,7129,2312)
