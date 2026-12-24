"""Aggregate anonymous AccessLive traces from the isolated, synthetic Play suite only."""
import datetime
import json
from pathlib import Path
from statistics import mean, median
from shutil import copyfile

root = Path(__file__).resolve().parents[1]
folder = root / ".local/d4"
target = root / "dowody/0.4.0"
names = ("first", "retest", "finalA", "accept", "stable", "fresh", "exam", "roundB", "roundA",
         "lastB", "lastC", "lastA", "shipB", "shipC", "shipA", "checkB", "checkC", "checkA")
timings = {}
summary = {}


def add(key, value):
    timings.setdefault(key, []).append(value)


def test_log(result):
    events = result["events"]

    def time(tag):
        stamp = next(e[:18] for e in events if "AccessLive: " + tag in e)
        return datetime.datetime.strptime(stamp, "%m-%d %H:%M:%S.%f")

    def interval(begin, end):
        return round((time(end) - time(begin)).total_seconds() * 1000)

    group = "model" if any(d.get("ms", 0) for d in result["decisions"]) else "veto"
    add(group + "_to_speech_ms", interval("show flags=", "speech"))
    add(group + "_to_close_ms", interval("show flags=", "closed"))
    add(group + "_navigation_ms", interval("activity=Sprawdzam ekran", "result="))
    for decision in result["decisions"]:
        if decision.get("ms"):
            add("model_step_ms", decision["ms"])


for name in names:
    suite = folder / name
    if not suite.is_dir():
        continue
    results = {}
    for path in sorted(suite.glob("*.json")):
        result = json.loads(path.read_bytes())
        assert result["model"] == "local" and result["mic"] is False
        results[result["name"]] = result["valid"]
        if name.startswith("check"):
            test_log(result)
            destination = target / name
            destination.mkdir(exist_ok=True, parents=True)
            copyfile(path, destination / path.name)
    summary[name] = dict(passed=sum(results.values()), executed=len(results), cases=results)

stats = {k: dict(n=len(v), mean=round(mean(v), 1), p50=median(v), min=min(v), max=max(v))
         for k, v in timings.items()}
print(json.dumps(stats, indent=2))
(target / "summary.json").write_text(json.dumps(dict(runs=summary, final_ms=stats), indent=2), encoding="utf-8")
