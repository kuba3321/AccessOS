"""Drain a QA bridge and preserve a daily report, including incomplete runs."""
from contextlib import contextmanager
import json
import os
from pathlib import Path
import struct
import subprocess
import tempfile
import wave

from DeviceReport import signal


def finish_bridge(bridge, worker, eof):
    """Wait for both process exit and the reader's final event before archiving."""
    try:
        try:
            bridge.stdin.close()
        except BrokenPipeError:
            pass
        try:
            status = bridge.wait(timeout=10)
        except subprocess.TimeoutExpired:
            bridge.kill()
            bridge.wait(timeout=3)
            raise RuntimeError("Voice bridge shutdown timed out") from None
    finally:
        if worker is not None:
            worker.join(timeout=3)
            if worker.is_alive() or not eof.is_set():
                raise RuntimeError("Incomplete bridge event stream")
    if status != 0:
        raise RuntimeError("Voice bridge stopped with an error")


@contextmanager
def replacement(target):
    # A same-directory temporary file keeps os.replace on one filesystem.
    fd, name = tempfile.mkstemp(dir=target.parent, prefix="." + target.name + "-", suffix=".tmp")
    os.close(fd)
    temp = Path(name)
    try:
        yield temp
        os.replace(temp, target)
    finally:
        temp.unlink(missing_ok=True)


def capture_stats(source, replay):
    try:
        if not source.is_file():
            return "missing", None
        with wave.open(str(source), "rb") as wav:
            if (wav.getnchannels(), wav.getsampwidth(), wav.getframerate()) != (1, 2, 16000):
                return "wrong_format", None
            frames = wav.getnframes()
            if not frames:
                return "empty", None
            # wave.readframes can silently return less than the header promises.
            wav.setpos(frames - 1)
            if len(wav.readframes(1)) != 2:
                return "truncated", None
    except (wave.Error, EOFError, ValueError, OSError, struct.error, RuntimeError):
        return "invalid", None
    try:
        with replacement(replay) as temp:
            stats = signal(source, temp)
    except (wave.Error, EOFError, ValueError, OSError, struct.error, RuntimeError, AssertionError):
        return "analysis_failed", None
    return ("ok" if stats["peakDbfs"] is not None else "silent"), stats


def save_daily(folder, plan, events, completed):
    issues = set()
    meters, metrics, checks = [], {}, {}
    turns = plan["turns"]
    # Keep good accounting even when a different record was cut short.
    for event in events:
        kind, _, payload = event.partition(" ")
        if kind not in ("meter", "metric", "judgment"):
            continue
        try:
            item = json.loads(payload)
        except ValueError:
            issues.add("invalid_event")
            continue
        if not isinstance(item, dict):
            issues.add("invalid_event")
        elif kind == "meter":
            meters.append(item)
        else:
            target = metrics if kind == "metric" else checks
            n = item.get("turn")
            if type(n) is not int or not 1 <= n <= len(turns) or n in target:
                issues.add("invalid_turn")
            else:
                target[n] = item
    meter = meters[-1] if meters else None
    report = dict(mode=plan["mode"], transportCompleted=completed,
                  outcome=next((e for e in events if e.startswith("session_")), "incomplete"),
                  meter=meter, turns=[])
    # A cancelled lookup never supplied evidence to the speaker. Do not
    # invent a verdict for it or misclassify that intentional gap as data loss.
    dropped = {n for n, m in metrics.items() if m.get("outcome") == "interrupted" and n not in checks
               and plan.get("scenes") == ["d3-anuluj"] and n == 4 and "retired_mail" in events}
    if len(metrics) != len(turns) or len(checks) + len(dropped) != len(turns):
        issues.add("incomplete_events")
    if plan["mode"] == "online":
        if meter is None or type(meter.get("qwenMicroUsd")) is not int:
            issues.add("missing_meter")
        elif meter.get("jobsStarted") != 0 or not 0 <= meter["qwenMicroUsd"] < 50000:
            issues.add("meter_check")
    cues = {}
    number = 0
    for event in events:
        if event == "speech":
            number += 1
        elif event.startswith("cue_"):
            stage, _, ms = event.partition(" ")
            if number in cues or stage not in ("cue_check", "cue_search", "cue_compare", "cue_details", "cue_long") or not ms.isdigit():
                issues.add("unexpected_cue")
            else:
                cues[number] = dict(stage=stage[4:], clipMs=int(ms))
    for n, spec in enumerate(turns, 1):
        entry = dict(q=spec["q"], review=spec["review"], metric=metrics.get(n), evidence=checks.get(n))
        if n in cues:
            entry["localCue"] = cues[n]
        try:
            delay = int((folder / f"delay{n}.txt").read_text(encoding="ascii"))
            if delay < 0:
                raise ValueError
            entry["avdFirstMs"] = delay
        except (OSError, ValueError):
            issues.add("missing_or_invalid_delay")
        status, stats = capture_stats(folder / f"answer{n}.wav", folder / f"replay{n}.wav")
        entry["captureStatus"] = status
        if stats is not None:
            entry["capture"] = stats
        if status != "ok":
            issues.add(f"capture_{n}_{status}")
        report["turns"].append(entry)
    report["issues"] = sorted(issues)
    report["archiveComplete"] = not issues
    report["technicalChecksPassed"] = completed and not issues
    with replacement(folder / "report.json") as temp:
        with temp.open("w", encoding="utf-8") as file:
            json.dump(report, file, indent=2, ensure_ascii=False, allow_nan=False)
            file.write("\n")
            file.flush()
            os.fsync(file.fileno())
    print("Report .local/daily/" + folder.name + "/report.json. Verify speech independently.", flush=True)
    if issues:
        print("Incomplete QA archive | " + ", ".join(sorted(issues)), flush=True)
        # A failed exercise already has its own exception. Do not mask it.
        if completed:
            raise RuntimeError("Daily QA archive checks failed")
    return report
