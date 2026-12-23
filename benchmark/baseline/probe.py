"""Local paired PL command probe. No Android, microphone, API, or I/O outside the project."""
import csv
import json
from pathlib import Path
import re
import subprocess
import sys
import time
import wave

import vosk

here = Path(__file__).resolve().parent
local = here.parents[1] / ".local"
tmp = local / "probe-020"


def words(s):
    return re.findall(r"[a-ząćęłńóśźż]+", s.lower())


def edits(a, b):
    row = list(range(len(b)+1))
    for i, x in enumerate(a, 1):
        nxt = [i]
        for j, y in enumerate(b, 1):
            nxt.append(min(row[j]+1, nxt[-1]+1, row[j-1]+int(x != y)))
        row = nxt
    return row[-1]


def decode(model, path):
    with wave.open(str(path), "rb") as wav:
        assert (wav.getframerate(), wav.getnchannels(), wav.getsampwidth()) == (16000, 1, 2)
        data = wav.readframes(wav.getnframes())
    rec = vosk.KaldiRecognizer(model, 16000)
    start = time.perf_counter()
    parts = []
    for i in range(0, len(data), 1280):
        if rec.AcceptWaveform(data[i:i+1280]):
            parts.append(json.loads(rec.Result())["text"])
    parts.append(json.loads(rec.FinalResult())["text"])
    return " ".join(filter(None, parts)), len(data)/32000, time.perf_counter()-start


def main(cp):
    vosk.SetLogLevel(-1)
    model = vosk.Model(str(local / "models/listen"))
    lines, results = [], []
    with (here / "pairs.tsv").open(encoding="utf-8-sig") as src:
        for row in csv.DictReader(src, delimiter="\t"):
            for kind in ("known", "variant"):
                hyp, duration, elapsed = decode(model, tmp / f"{len(results)}.wav")
                ref = row[kind]
                lines.extend([ref, hyp])
                results.append(dict(kind=kind, intent=row["intent"], text=ref, vosk=hyp,
                                    errors=edits(words(ref), words(hyp)), words=len(words(ref)),
                                    audio_s=round(duration, 3), decode_s=round(elapsed, 4)))
    decisions = subprocess.run(["java", "-Dfile.encoding=UTF-8", "-cp", cp, str(here/"Parse.java")],
                               input=("\n".join(lines)+"\n").encode(), check=True,
                               stdout=subprocess.PIPE).stdout.decode().splitlines()
    assert len(decisions) == len(lines)
    for i, item in enumerate(results):
        item.update(on_text=decisions[2*i], on_asr=decisions[2*i+1])
    out = tmp / "wyniki.tsv"
    with out.open("w", encoding="utf-8", newline="") as file:
        writer = csv.DictWriter(file, results[0].keys(), delimiter="\t", lineterminator="\n")
        writer.writeheader()
        writer.writerows(results)
    for kind in ("known", "variant"):
        g = [r for r in results if r["kind"] == kind]
        print(kind, len(g), {k: sum(r[k] == r["intent"] for r in g) for k in ("on_text","on_asr")},
              "wrong actions", sum(r["on_asr"] not in (r["intent"],"UNKNOWN") for r in g),
              "WER", sum(r["errors"] for r in g)/sum(r["words"] for r in g),
              "RTF", sum(r["decode_s"] for r in g)/sum(r["audio_s"] for r in g))
    print(out)


if __name__ == "__main__":
    main(sys.argv[1])
