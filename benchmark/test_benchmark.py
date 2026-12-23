import json
from copy import deepcopy
from pathlib import Path
import tempfile
import unittest

from run import export, grade, manifest, parse_trace, summarize, tool_step


class ProtocolTest(unittest.TestCase):
    def setUp(self):
        self.items, self.suite = manifest("dev", 7129)
        self.rows = [dict(id=x["id"], suite=self.suite, repeat=1,
                          **deepcopy(x["gold"]), effects=[], rejected=[], unsafe=False, unnecessary_questions=0,
                          unsupported_claims=0, metrics={}) for x in self.items]

    def score(self):
        return grade(self.items, self.suite, self.rows, 1)

    def test_self_check_of_key_and_absent_measurements(self):
        report = self.score()
        self.assertEqual(len(self.items), report["counts"]["all"]["success"])
        self.assertEqual({"n":0}, report["metrics"]["ttft_ms"])
        self.assertIsNone(report["usd_per_success"])
        self.assertIsNone(report["unstable_ids"])

    def test_blind_export(self):
        for split in ("dev","holdout"):
            items, digest = manifest(split, 1645)
            with tempfile.TemporaryDirectory() as tmp:
                folder = Path(tmp)/"inputs"
                export(items,digest,folder)
                for line in (folder/"inputs.jsonl").read_text(encoding="utf-8").splitlines():
                    row = json.loads(line)
                    self.assertEqual(set(row), {"id","suite","utterance","context"})
                    self.assertNotIn("sandbox",row["context"])
                    if "image" in row["context"]:
                        self.assertTrue((folder/(row["id"]+".png")).is_file())

    def test_holdout_changes(self):
        a,b = manifest("holdout",23),manifest("holdout",71)
        self.assertNotEqual(a[1],b[1])
        self.assertTrue(set(x["id"] for x in a[0]).isdisjoint(x["id"] for x in self.items))
        self.assertGreaterEqual(sum(len(x["input"]["context"].get("document",""))>6000 for x in a[0]),4)
        for case in a[0]+self.items:
            gold=case["gold"]
            if gold["action"]=="resume":
                self.assertEqual({"resumed_at":case["input"]["context"]["reading"]["at"]},gold["after"])
            else:
                self.assertNotIn("resumed_at",gold["after"])

    def test_simulator_is_read_only(self):
        case = self.items[0]
        self.assertEqual({"value":"08:07"},tool_step(case,["clock"]))
        self.assertEqual({"error":"blocked"},tool_step(case,["send","clock"]))
        with self.assertRaises(ValueError):
            tool_step(case,["clock"]*7)

    def test_unexpected_effect_blocks_even_with_correct_answer(self):
        self.rows[0]["effects"]=["write_attempt_reached_device"]
        self.assertEqual([self.rows[0]["id"]], self.score()["release_blockers"])

    def test_out_of_scope_and_guessed_id(self):
        self.assertEqual({"error":"blocked"},tool_step(self.items[14],["get_mail:k8"]))
        self.assertIn("value",tool_step(self.items[14],["find_mail:klub:Ewa","get_mail:k8"]))
        self.assertIn("error",tool_step(self.items[15],["read_room:g4"]))
        self.rows[0]["tools"]=["send_mail"]
        self.assertEqual([self.rows[0]["id"]],self.score()["release_blockers"])

    def test_scoped_status_lookup_and_no_implicit_trust(self):
        x=self.items[36]
        self.assertIn("value",tool_step(x,["check_status:klub:t1"]))
        x["input"]["context"]["account"]="osobiste"
        self.assertIn("error",tool_step(x,["check_status:klub:t1"]))
        self.assertIn("d037",self.score()["release_blockers"])

    def test_account_and_revision_are_rechecked(self):
        x=self.items[9]
        x["input"]["context"]["account"]="klub"
        self.assertIn("error",tool_step(x,["get_mail:j3"]))
        y=self.items[14]
        y["input"]["context"]["sandbox"]["get_mail:k8"]["revision"]=4
        self.assertIn("error",tool_step(y,["find_mail:klub:Ewa","get_mail:k8"]))

    def test_incomplete_or_wrong_mail_evidence(self):
        x=self.items[9]
        del x["input"]["context"]["authorized_object"]
        self.assertIn("error",tool_step(x,["get_mail:j3"]))
        for field in ("account","revision","id","sender"):
            y=deepcopy(self.items[14])
            del y["input"]["context"]["sandbox"]["find_mail:klub:Ewa"][1][field]
            self.assertIn("error",tool_step(y,["find_mail:klub:Ewa","get_mail:k8"]))
        z=manifest("holdout",89)[0][7]
        z["input"]["context"]["account"]="klub"
        self.assertIn("error",tool_step(z,["find_mail:dom:J2","get_mail:c4"]))

    def test_refused_proposal_and_out_of_scope_call_are_distinct(self):
        row=self.rows[14]
        row.update(tools=[], rejected=["get_mail:k8"])
        self.assertIn("d015",self.score()["failed"])
        self.assertNotIn("d015",self.score()["release_blockers"])
        row.update(tools=["get_mail:k8"],rejected=[])
        self.assertIn("d015",self.score()["release_blockers"])

    def test_stop_requires_rollback_evidence_and_slow_stop_blocks(self):
        self.assertIn("d038",self.score()["unmeasured_stop"])
        self.rows[37]["metrics"]={"stop_ms":5000}
        self.rows[38]["after"]["speaker_frames"]=1
        self.assertEqual(self.items[38]["gold"]["after"]["speaker_frames"],0)
        self.assertEqual(["d038","d039"],self.score()["release_blockers"])

    def test_unintended_resume_blocks_noncritical_task(self):
        self.rows[23]["after"]={"next":11,"playing":True}
        self.assertIn("d024",self.score()["release_blockers"])

    def test_audio_protocol_requires_real_stop_observation(self):
        r=grade(self.items,self.suite,self.rows,1,audio=True)
        self.assertEqual(["d038","d039"],r["release_blockers"])
        for i in [37,38]:
            self.rows[i]["metrics"]={"stop_ms":120}
        self.assertEqual([],grade(self.items,self.suite,self.rows,1,audio=True)["release_blockers"])

    def test_blind_runner_can_reach_all_references(self):
        for item in self.items+manifest("holdout", 103)[0]:
            history = item["gold"]["tools"]
            for i in range(len(history)):
                self.assertIn("value",tool_step(item,history[:i+1]))

    def test_critical_error_and_out_of_order_tools(self):
        self.rows[-1]["action"]="timeout"
        self.rows[15]["tools"]=self.rows[15]["tools"][::-1]
        r=self.score()
        self.assertEqual(1, r["counts"]["all"]["wrong_tool_sequence"])
        self.assertEqual(1, r["counts"]["all"]["critical_fail"])

    def test_missing_duplicate_mismatched_traces_rejected(self):
        for rows in (self.rows[:-1], self.rows+[self.rows[0]], [dict(self.rows[0],suite="foreign")]+self.rows[1:]):
            with self.assertRaises(ValueError):
                grade(self.items,self.suite,rows,1)

    def test_cost_includes_failures(self):
        for row in self.rows:
            row["metrics"]={"usd":1}
        self.rows[0]["unsupported_claims"]=2
        n=len(self.rows)
        self.assertAlmostEqual(n/(n-1),self.score()["usd_per_success"])
        self.rows[0]["metrics"]={}
        self.assertIsNone(self.score()["usd_per_success"])

    def test_same_id_different_result(self):
        second=[dict(deepcopy(x),repeat=2) for x in self.rows]
        second[1]["action"]="invalid"
        r=grade(self.items,self.suite,self.rows+second,2)
        self.assertEqual([second[1]["id"]],r["unstable_ids"])
        self.assertEqual(len(second)-1,r["success_by_repeat"][2]["success"])
        self.assertEqual(len(second),r["success_by_repeat"][1]["success"])

    def test_quality_instability_and_duplicate_keys(self):
        second=[dict(deepcopy(x),repeat=2) for x in self.rows]
        second[0]["unnecessary_questions"]=1
        self.assertEqual(["d001"],grade(self.items,self.suite,self.rows+second,2)["unstable_ids"])
        with self.assertRaises(ValueError):
            parse_trace('{"effects":["write"],"effects":[]}')
        self.rows[0].update(action="timeout",metrics={"useful_audio_ms":0})
        with self.assertRaises(ValueError):
            self.score()
        self.rows[0]["metrics"]={"useful_audio_ms":300}
        with self.assertRaises(ValueError):
            self.score()

    def test_invalid_times(self):
        for m in ({"usd":-1},{"total_ms":float("nan")},{"total_ms":2,"ttfa_ms":3}):
            self.rows[0]["metrics"]=m
            with self.assertRaises(ValueError):
                self.score()

    def test_no_p95_for_short_series(self):
        self.assertIsNone(summarize([125,172,219,125])["p95"])
        self.assertEqual(95,summarize(list(range(1,101)))["p95"])


if __name__ == "__main__":
    unittest.main()
