import hashlib
import importlib.util
import json
from pathlib import Path
import random
import tempfile
import unittest
from unittest.mock import patch
from array import array

root = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("daily_plan", root / "tools" / "DailyPlan.py")
daily = importlib.util.module_from_spec(spec)
spec.loader.exec_module(daily)
summary_spec = importlib.util.spec_from_file_location("daily_summary", root / "tools" / "DailySummary.py")
summary = importlib.util.module_from_spec(summary_spec)
summary_spec.loader.exec_module(summary)


class DailyChecks(unittest.TestCase):
    def test_speech_check_is_separate_from_playback_and_repairs(self):
        with tempfile.TemporaryDirectory() as path:
            p = Path(path) / "report.json"
            items = [
                dict(planUsed=True, planVerified=True, planRepair=True, outcome="played", verifyMs=0.25),
                dict(planUsed=True, planVerified=True, outcome="interrupted", verifyMs=7),
                dict(planUsed=True, planVerified=False, outcome="evidence"),
                dict(planMissing=True, outcome="evidence"),
                dict(planUsed=True, planKind="scale", planVerified=True, planRepair=True, outcome="played"),
                dict(planUsed=True, planKind="scale", planVerified=False, outcome="evidence"),
            ]
            p.write_text(json.dumps(dict(mode="online", turns=[dict(metric=t) for t in items])), encoding="utf-8")
            row, = summary.summarize([p])
            self.assertEqual([row[k] for k in ("timeCalls", "timeMatches", "timePlayed", "timeRepairs",
                                              "timeMissing", "verifyMedianMs")], [3, 2, 1, 1, 1, 0.25])
            self.assertEqual([row[k] for k in ("scaleCalls", "scaleMatches", "scalePlayed", "scaleRepairs")],
                             [2, 1, 1, 1])
            self.assertIsNone(row["qwenMicroUsd"])

    def test_challenges_are_separate_frozen_conversations_with_no_old_questions(self):
        def corpus(name):
            return json.loads((root / "benchmark" / name).read_text(encoding="utf-8-sig"))

        known = {turn["q"] for name in ("daily-pl.json", "journey-pl.json")
                 for scene in corpus(name) for turn in scene["turns"]}
        hashes = [
            "822d9aba3324b0318ce06770799ecf2bd838bade93c0a7158ee7c593ea2adb94",
            "b9a6ab114e2611aa7d96ed0c6f303f689a0040b29b071931a28d92fd0ccbc08f",
            "1f0f2b8c7b6fd5ee23101922f44d3a6618a3dedaff442a45c992050f6236f678",
        ]
        challenges = corpus("challenge-pl.json") + corpus("challenge-final-pl.json")
        self.assertEqual(len(challenges), len(hashes))
        for scene, expected in zip(challenges, hashes):
            questions = [t["q"] for t in scene["turns"]]
            encoded = json.dumps(questions, ensure_ascii=False, separators=(",", ":")).encode()
            self.assertEqual(hashlib.sha256(encoded).hexdigest(), expected)
            self.assertTrue(4 <= len(questions) <= 5)
            for turn in scene["turns"]:
                self.assertEqual(set(turn), {"q", "required", "optional", "review"})
                self.assertTrue(4 <= len(turn["q"]) <= 135 and turn["q"].isprintable())
                self.assertNotIn(turn["q"], known)
                known.add(turn["q"])
                self.assertTrue(turn["review"].strip())
                self.assertTrue(set(turn["required"]).isdisjoint(turn["optional"]))

    def test_challenge_selections_repeat_offline_without_grading_or_question_drift(self):
        fixtures = json.loads((root / "benchmark" / "challenge-pl.json").read_text(encoding="utf-8-sig"))
        fixtures += json.loads((root / "benchmark" / "challenge-final-pl.json").read_text(encoding="utf-8-sig"))
        fixtures += json.loads((root / "benchmark" / "device3-pl.json").read_text(encoding="utf-8-sig"))
        with tempfile.TemporaryDirectory() as path, patch.object(daily, "FOLDER", Path(path)), patch("builtins.print") as out:
            for number, fixture in enumerate(fixtures, 1):
                selector = f"challenge-{number}"
                for mode in ("online", "offline"):  # Prepare metadata only, never start the launcher.
                    daily.prepare(mode, selector)
                    original = out.call_args.args[0]
                    source = Path(path) / original / "plan.json"
                    plan = json.loads(source.read_text(encoding="utf-8"))
                    self.assertEqual(plan, dict(mode=mode, scenes=[fixture["id"]], turns=fixture["turns"]))
                    self.assertRaises(AssertionError, daily.prepare, "online", original)
                    daily.prepare("offline", original)
                    replay = out.call_args.args[0]
                    self.assertNotEqual(original, replay)
                    copy = json.loads((Path(path) / replay / "plan.json").read_text(encoding="utf-8"))
                    self.assertEqual(copy, {**plan, "mode": "offline"})
                    plan["turns"][0]["review"] += " Podmiana."
                    source.write_text(json.dumps(plan), encoding="utf-8")
                    self.assertRaises(ValueError, daily.prepare, "offline", original)
            for invalid in ("challenge-0", "challenge-6", "challenge-01"):
                self.assertRaises(AssertionError, daily.prepare, "offline", invalid)
            for selector in (None, "size-check"):
                daily.prepare("offline", selector)
                random_id = out.call_args.args[0]
                plan = json.loads((Path(path) / random_id / "plan.json").read_text(encoding="utf-8"))
                self.assertTrue(set(plan["scenes"]).isdisjoint(f["id"] for f in fixtures))

    def test_modified_challenge_bank_fails_before_creating_a_session(self):
        text = (root / "benchmark" / "challenge-pl.json").read_text(encoding="utf-8-sig")
        with tempfile.TemporaryDirectory() as path, patch.object(daily, "ROOT", Path(path)), \
                patch.object(daily, "FOLDER", Path(path) / "daily"):
            bank = Path(path) / "benchmark" / "challenge-pl.json"
            bank.parent.mkdir()
            for field in ("q", "review", "required"):
                data = json.loads(text)
                data[0]["turns"][0][field] = ["volume"] if field == "required" else "Podmiana."
                bank.write_text(json.dumps(data), encoding="utf-8")
                with self.assertRaisesRegex(ValueError, "Frozen challenge changed"):
                    daily.prepare("offline", "challenge-1")
                self.assertFalse(daily.FOLDER.exists())

    def test_time_reference_enumerates_all_plans_with_the_mandatory_first_task(self):
        def plans(total, reserve):
            return {(cleanup, test): total - used
                    for cleanup in (True, False) for test in (True, False)
                    if (used := 7 + 8 * cleanup + 5 * test) <= total - reserve}

        self.assertEqual(5 + 7 + 8, 20)
        feasible = plans(18, 3)
        self.assertEqual(feasible, {(True, False): 3, (False, True): 6, (False, False): 11})
        self.assertEqual(max(feasible), (True, False))
        self.assertFalse(plans(11, 6))
        self.assertEqual(7 - (11 - 6), 2)

    def test_volume_reference_replaces_the_corrected_move_and_clamps_to_the_stated_scale(self):
        def steps(start, second):
            first = start - 4
            attempted = first + second
            level = min(attempted, 15)
            return first, level, attempted - level

        self.assertEqual(steps(9, 3), (5, 8, 0))
        self.assertEqual(steps(13, 7), (9, 15, 1))

    def test_journey_replay_uses_the_same_validated_scene_offline_only(self):
        with tempfile.TemporaryDirectory() as path, patch.object(daily, "FOLDER", Path(path)), patch("builtins.print") as out:
            daily.prepare("online", "journey")
            original = out.call_args.args[0]
            self.assertRaises(AssertionError, daily.prepare, "online", original)
            daily.prepare("offline", original)
            replay = out.call_args.args[0]
            before = Path(path) / original / "plan.json"
            copy = json.loads((Path(path) / replay / "plan.json").read_text(encoding="utf-8"))
            source = json.loads(before.read_text(encoding="utf-8"))
            self.assertEqual(copy["mode"], "offline")
            self.assertEqual(copy["turns"], source["turns"])
            self.assertEqual(summary.missing_reports(Path(path)), [original])
            source["turns"][0]["q"] = "Podmienione pytanie."
            before.write_text(json.dumps(source), encoding="utf-8")
            self.assertRaises(ValueError, daily.prepare, "offline", original)
            (before.parent / "report.json").write_text("{}", encoding="utf-8")
            self.assertEqual(summary.missing_reports(Path(path)), [])

    def test_summary_separates_simulated_cost_unfinished_turns_and_audio(self):
        with tempfile.TemporaryDirectory() as path:
            paths = []
            for name, mode in [("a", "offline"), ("b", "online"), ("c", "online")]:
                report = Path(path) / name / "report.json"
                report.parent.mkdir()
                verdict = dict(missing=["wifi"], extra=[], unavailable=[], conflict=False, fitOK=None)
                data = dict(mode=mode, outcome="session_stop", transportCompleted=True,
                            meter=dict(qwenMicroUsd=789), turns=[
                                dict(metric=dict(outcome="played"), avdFirstMs=502, evidence=dict(verdict=verdict)),
                                dict(metric=dict(outcome="played"), avdFirstMs=606, evidence=dict(verdict=verdict)),
                            ])
                if name == "c":
                    data.update(outcome="incomplete", transportCompleted=False, meter=None, turns=[dict(metric=None)])
                report.write_text(json.dumps(data), encoding="utf-8")
                paths.append(report)
            rows = summary.summarize(paths)
            self.assertEqual(["b", "c"], [r["session"] for r in rows])
            self.assertEqual(rows[0]["withMissing"], 2)
            self.assertEqual(rows[0]["qwenMicroUsd"], 789)
            self.assertEqual(rows[0]["p50Ms"], 554)
            self.assertEqual(rows[1]["attempted"], 0)
            self.assertIsNone(rows[1]["p50Ms"])
            self.assertIsNone(rows[1]["qwenMicroUsd"])

    def test_select_whole_scenes_keep_order_prefer_unseen_and_isolate_ambiguous_starts(self):
        scenes = json.loads((root / "benchmark" / "daily-pl.json").read_text(encoding="utf-8"))
        rng = random.Random(2312)
        prior = []
        for i in range(24):
            choice = daily.select(scenes, prior, rng)
            ids = [s["id"] for s in choice]
            self.assertEqual(len(ids), len(set(ids)))
            self.assertTrue(3 <= sum(len(s["turns"]) for s in choice) <= 5)
            self.assertFalse({"ile-zostalo", "brak-rozmiaru", "glosniej-ale-co"}.intersection(ids[1:]))
            if i < 3:
                self.assertFalse(set(ids).intersection(k for p in prior for k in p["scenes"]))
            prior.append(dict(scenes=ids))
        self.assertEqual({s["id"] for s in scenes}, {k for p in prior for k in p["scenes"]})

    def test_only_long_very_quiet_pauses_are_shortened(self):
        tone = array("h", [0, -1800] * 160).tobytes()
        frame = bytes(640)
        for length in (0, 3, 10, 11, 12, 21, 22, 23, 55):
            src = tone + frame * length + tone
            self.assertEqual(daily.compact_pauses(src), tone + frame * min(length, 22) + tone)
        self.assertRaises(ValueError, daily.compact_pauses, frame * 52)
