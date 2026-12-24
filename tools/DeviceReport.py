"""On-device QA only. Store counters, timings and signal levels without transcripts."""
from array import array
import json
import math
import wave

def db(absolute):
    return round(20 * math.log10(absolute / 32768), 2) if absolute else None


def signal(path, replay):
    with wave.open(str(path), "rb") as src:
        params = src.getparams()
        assert (params.nchannels, params.sampwidth, params.framerate) == (1, 2, 16000)
        data = array("h", src.readframes(params.nframes))
    peak = max(map(abs, data), default=0)
    rms = math.sqrt(sum(x * x for x in data) / max(1, len(data)))
    gain = min(32, 16422 / peak) if peak else 1
    if replay:
        with wave.open(str(replay), "wb") as dest:
            dest.setparams(params)
            dest.writeframes(array("h", (round(x * gain) for x in data)).tobytes())
    return dict(peakDbfs=db(peak), rmsDbfs=db(rms), replayGain=round(gain, 3),
                seconds=round(len(data) / 16000, 2))


def report(local, name, live, events, windows, levels, recorded, completed, expected):
    rows = [json.loads(e[7:]) for e in events if e.startswith("metric ")]
    for row in rows:
        number = row["turn"]
        if number in windows:
            start, end = windows[number]
            out = [(t, p) for t, p in levels if start <= t <= end]
            row["avdPeakDbfs"] = db(max((p for t, p in out), default=0))
            row["avdFirstMs"] = next((round((t-start)*1000) for t, p in out if p > 60), None)
        if "peak" in row:
            row["sourcePeakDbfs"] = db(row.pop("peak"))
    meters = [json.loads(e[6:]) for e in events if e.startswith("meter ")]
    for row in rows:
        found = {r["name"] for r in row["reads"] if r["available"]}
        index = row["turn"] - 1
        row["missing"] = sorted(expected[index] - found) if 0 <= index < len(expected) else []
    checks = [e for e in events if e.startswith(("plan_", "fit_", "verified_"))]
    verified = completed and len(rows) == len(expected) and all(
        row["outcome"] == "played" and row.get("avdFirstMs") is not None and not row["missing"]
        for row in rows) and checks.count("plan_single") == checks.count("plan_three") == 1 and (
        "plan_unexpected" not in checks and sum(checks.count(e) for e in ("fit_known", "fit_previous", "fit_additional")) == 2)
    if not live:
        verified = verified and checks.count("fit_additional") == 1 and (
            len({r["name"] for row in rows for r in row["reads"] if r["available"]}) == 14 and
            sum(e.startswith("verified_") for e in checks) == 2)
    if live:
        verified = verified and bool(meters)
    summary = dict(mode="qwen-realtime" if live else "simulator", finished=completed,
                   outcome=next((e for e in events if e.startswith("session_")), "incomplete"),
                   turns=rows, meter=meters[-1] if meters else None,
                   checks=checks, technicalChecksPassed=verified, speechQualityReviewed=False)
    if meters:
        summary["unassignedMicroUsd"] = meters[-1]["qwenMicroUsd"] - sum(r["microUsd"] for r in rows)
    if recorded:
        summary["capture"] = signal(local / (name + ".wav"), local / (name + "-replay.wav"))
    (local / (name + ".json")).write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
    print("Report " + name + ".json | " + summary["outcome"], flush=True)
    print("Technical checks " + ("PASS" if verified else "FAIL"), flush=True)
    return verified
