"""Report QA measurements only. No network, stored secrets, or transcript retrieval."""
from pathlib import Path
import json
import statistics
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
from DailyPlan import FOLDER


def summarize(paths):
    sessions = []
    for path in sorted(paths):
        data = json.loads(path.read_text(encoding="utf-8"))
        if data.get("mode") != "online":
            continue
        turns = data["turns"]
        played = [t for t in turns if (t.get("metric") or {}).get("outcome") == "played"]
        timings = [t["avdFirstMs"] for t in played if t.get("avdFirstMs") is not None]
        score = [t["evidence"]["verdict"] for t in turns if t.get("evidence")]
        meter = data.get("meter") or {}
        records = [t["metric"] for t in turns if t.get("metric")]
        sent = [t["metric"]["forwardMs"] for t in played if t["metric"].get("forwardMs") is not None]
        # A matched transcript does not prove that the *input* constraints
        # were understood. Audio delivery is a separate condition as well.
        counts = {}
        for kind in ("time", "scale"):
            planned = [m for m in records if m.get("planUsed") and m.get("planKind", "time") == kind]
            checked = [m for m in planned if m.get("planVerified") is True]
            counts[kind + "Calls"] = len(planned)
            counts[kind + "Matches"] = len(checked)
            counts[kind + "Played"] = sum(m.get("outcome") == "played" for m in checked)
            counts[kind + "Repairs"] = sum(bool(m.get("planRepair")) for m in planned)
        measured = [t["metric"]["verifyMs"] for t in played if t["metric"].get("verifyMs") is not None]
        sessions.append(dict(
            session=path.parent.name, outcome=data.get("outcome"), complete=data.get("transportCompleted"),
            attempted=sum(bool(t.get("metric")) for t in turns), played=len(played), planned=len(turns),
            assessed=len(score), withMissing=sum(bool(s["missing"]) for s in score),
            withExtra=sum(bool(s["extra"]) for s in score),
            withUnavailable=sum(bool(s["unavailable"]) for s in score),
            conflicts=sum(s["conflict"] for s in score),
            wrongFit=sum(s["fitOK"] is False for s in score),
            **counts,
            timeMissing=sum(bool(m.get("planMissing")) for m in records),
            scaleMissing=sum(bool(m.get("scaleMissing")) for m in records),
            verifyMedianMs=statistics.median(measured) if measured else None,
            # avdFirstMs can now include a local waiting cue. forwardMs is
            # release of verified audio to the device, before its playback.
            localCues=sum("localCue" in t for t in turns),
            forwardMedianMs=statistics.median(sent) if sent else None,
            archiveComplete=data.get("archiveComplete"), technicalPass=data.get("technicalChecksPassed"),
            meanMs=round(statistics.mean(timings), 1) if timings else None,
            p50Ms=statistics.median(timings) if timings else None,
            maxMs=max(timings, default=None), qwenMicroUsd=meter.get("qwenMicroUsd"),
        ))
    return sessions


def missing_reports(folder):
    # A plan can exist after cancelling the preview. It is not proof of API use.
    return [p.parent.name for p in sorted(folder.glob("*/plan.json"))
            if not (p.parent / "report.json").is_file()
            and json.loads(p.read_text(encoding="utf-8"))["mode"] == "online"]


if __name__ == "__main__":
    results = summarize(FOLDER.glob("*/report.json"))
    for item in results:
        print(json.dumps(item, ensure_ascii=False))
    print("Łącznie znane rozliczenia Qwen w USD", format(sum(item["qwenMicroUsd"] or 0 for item in results)/1e6, ".6f"))
    print("Brak rozliczenia w sesjach", sum(item["qwenMicroUsd"] is None for item in results))
    for session in missing_reports(FOLDER):
        print("Plan online bez raportu. Sprawdź, czy wysyłka ruszyła.", session)
    print("Koszt według zdarzeń API. Sprawdź rachunek dostawcy. Poprawność mowy wymaga odsłuchu.")
