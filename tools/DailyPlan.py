"""Rotate complete natural Polish scenes, never expose expected results to a model."""
import collections
from array import array
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import re
import secrets
import sys

ROOT = Path(__file__).resolve().parents[1]
FOLDER = ROOT / ".local" / "daily"
FIXED = {
    "journey": ("journey-pl.json", "pociag-i-zapas"),
    "challenge-1": ("challenge-pl.json", "kopia-przed-odlaczeniem"),
    "challenge-2": ("challenge-pl.json", "proba-prywatnego-odsluchu"),
    "challenge-3": ("challenge-final-pl.json", "przed-rozmowa"),
    "challenge-4": ("device3-pl.json", "d3-wizyta"),
    "challenge-5": ("device3-pl.json", "d3-anuluj"),
}
CHALLENGE_SHA256 = "d2f8880bcb4f79aae1b2d11a71a3cae77a0e90a096355b38bd2f1425e3a03bdc"
FROZEN_BANKS = {
    "device3-pl.json": "8d33582cf9ef47a3288fc35e1f8ab38f5e3b682221abcdadd9cd332cff526f8f",
    "challenge-pl.json": CHALLENGE_SHA256,
    "challenge-final-pl.json": "c7b16d43a20bb91f0a907126d37d29d945db7224ee6ad91521a340bb9fefa492",
}


def compact_pauses(pcm):
    """Keep up to 440 ms of very quiet PCM between clauses of one synthetic turn."""
    data = array("h", pcm)
    if not data:
        raise ValueError("Empty fixture")
    frame = 320
    result = array("h")
    first = None
    for offset in range(0, len(data), frame):
        samples = data[offset:offset+frame]
        if max(map(abs, samples)) < 100:
            if first is None:
                first = offset
        else:
            if first is not None:
                result.extend(data[first:min(offset, first+11*frame)])
                result.extend(data[max(first+11*frame, offset-11*frame):offset])
                first = None
            result.extend(samples)
    if not result:
        raise ValueError("Silent fixture")
    return result.tobytes()


def select(scenes, prior, rng):
    used = collections.Counter(s for plan in prior for s in plan["scenes"])
    candidates = list(scenes)
    rng.shuffle(candidates)
    chosen = []
    remaining = 5
    while remaining:
        possible = [s for s in candidates if len(s["turns"]) <= remaining and
                    (not chosen or s["id"] not in {"ile-zostalo", "brak-rozmiaru", "glosniej-ale-co"})]
        if not possible:
            break
        topics = {s["topic"] for s in chosen}
        # Prefer unseen cases. Keep at least one conversation with a follow-up when possible.
        scene = min(possible, key=lambda s: (used[s["id"]], s["topic"] in topics,
                                            not chosen and len(s["turns"]) < 2))
        chosen.append(scene)
        candidates.remove(scene)
        remaining -= len(scene["turns"])
    return chosen


def prepare(mode, repeat=None):
    assert mode in ("online", "offline")
    old = None
    fixed = FIXED.get(repeat)
    if repeat and not fixed and repeat != "size-check":
        assert mode == "offline" and re.fullmatch(r"\d{8}-\d{6}-[a-f0-9]{8}", repeat)
        old = json.loads((FOLDER / repeat / "plan.json").read_text(encoding="utf-8"))
        fixed = next((pair for pair in FIXED.values() if old["scenes"] == [pair[1]]), None)
    corpus, scene = fixed or ("daily-pl.json", None)
    scenes = json.loads((ROOT / "benchmark" / corpus).read_text(encoding="utf-8-sig"))
    challenge = corpus in FROZEN_BANKS
    if challenge:
        # Pin the complete ordered set, including local grading notes. Ignore only JSON formatting.
        encoded = json.dumps(scenes, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")
        if hashlib.sha256(encoded).hexdigest() != FROZEN_BANKS[corpus]:
            raise ValueError("Frozen challenge changed")
    assert len({s["id"] for s in scenes}) == len(scenes)
    assert all((4 if challenge else 1) <= len(s["turns"]) <= (5 if fixed else 3) for s in scenes)
    for s in scenes:
        for t in s["turns"]:
            assert 4 <= len(t["q"]) <= (135 if challenge else 152) and t["q"].isprintable()
            assert not re.search(r"https?://|@|[A-Za-z0-9_]{28}", t["q"])
    prior = []
    if not fixed and old is None:
        for path in FOLDER.glob("*/plan.json"):
            report = path.parent / "report.json"
            if report.is_file() and any(t.get("metric") for t in json.loads(report.read_text(encoding="utf-8"))["turns"]):
                plan = json.loads(path.read_text(encoding="utf-8"))
                if plan["mode"] == mode:
                    prior.append(plan)
    index = {s["id"]: s for s in scenes}
    if fixed:
        selected = [index[scene]]
    elif repeat == "size-check":
        # A controlled regression for the decimal speech fix, followed by new topics.
        selected = [index["plan-na-weekend"], index["dwie-pamieci"]]
        extra = [s for s in scenes if len(s["turns"]) == 1 and s not in selected and
                 not any(s["id"] in p["scenes"] for p in prior)]
        selected += secrets.SystemRandom().sample(extra, min(2, len(extra)))
    elif old is not None:
        selected = [index[i] for i in old["scenes"]]
    else:
        selected = select(scenes, prior, secrets.SystemRandom())
    turns = [t for scene in selected for t in scene["turns"]]
    if old is not None and turns != old["turns"]:
        raise ValueError("Questions or grading criteria changed since the original session")
    assert 3 <= len(turns) <= 5
    key = datetime.now(timezone.utc).strftime("%Y%m%d-%H%M%S-") + secrets.token_hex(4)
    path = FOLDER / key
    path.mkdir(parents=True, exist_ok=False)
    plan = dict(mode=mode, scenes=[s["id"] for s in selected], turns=turns)
    (path / "plan.json").write_text(json.dumps(plan, ensure_ascii=False, indent=2), encoding="utf-8")
    print(key)


if __name__ == "__main__":
    if not __debug__ or len(sys.argv) not in (2, 3):
        raise RuntimeError("Run VoiceQA.ps1 -Daily")
    prepare(*sys.argv[1:])
