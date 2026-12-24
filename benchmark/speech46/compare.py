"""PC regression only. Inputs are the 27 approved synthetic fixtures, hash-pinned."""
import array
import hashlib
import io
import json
import re
import sys
import time
import wave
from pathlib import Path

OLD = {1: "Ile to dwa plus trzy? Podaj tylko wynik.", 2: "A razy dwa?",
       3: "A teraz pomnóż ten wynik przez dwa.", 4: "Co to jest tryb samolotowy? Odpowiedz krótko.",
       5: "Czy wtedy mogę włączyć Wi-Fi?", 9: "Zmień głos na Lirę.",
       10: "Czym jest internet? Odpowiedz jednym zdaniem.", 11: "A jak się z nim połączyć?"}
DIGEST = "cb0f6b9b40ea42994490168ff8b4d9b53a2b1da4a78b0233c068118f19c11d53"


def validate(parts):
    if sum(map(len, parts)) > 120 * 32000 or hashlib.sha256(b"".join(parts)).hexdigest() != DIGEST:
        raise ValueError("Invalid fixture set")


def pcm(wav):
    with wave.open(io.BytesIO(wav)) as f:
        if f.getparams()[:3] != (1, 2, 16000):
            raise ValueError("Format")
        return f.readframes(f.getnframes())


def mix(a, b=b"", gain=0.25, delay=0, level=1):
    left = array.array("h", a)
    right = array.array("h", bytes(32 * delay) + b)
    return array.array("h", (max(-32768, min(32767, round(level * x +
                       (gain * right[i] if i < len(right) else 0)))) for i, x in enumerate(left))).tobytes()


def cases(root):
    folder = root / ".local/natural46"
    expected = json.loads((folder / "prompts.json").read_text(encoding="utf-8-sig"))
    labels = {f"old{n}": text for n, text in OLD.items()}
    labels.update({f"p{i}": expected[i-1] for i in range(1, 20)})
    files = [root / f"dowody/0.4.5-voice.2/Pytanie{n}.wav" for n in OLD]
    files += [folder / f"p{i}.wav" for i in range(1, 20)]
    parts = [p.read_bytes() for p in files]
    validate(parts)
    data = dict(zip(labels, map(pcm, parts), strict=True))
    for k in ("old2", "p1", "p2", "p5", "p13"):
        a = data[k]
        for kind, v in (("soft", mix(a, level=0.04)),
                        ("reflection", mix(a, a, gain=0.45, delay=220)),
                        ("background", mix(a, data["p4"], level=0.7))):
            data[f"{k}-{kind}"] = v
            labels[f"{k}-{kind}"] = labels[k]
    data["p5-pause"] = data["p5"][:35200] + bytes(19200) + data["p5"][35200:]
    labels["p5-pause"] = labels["p5"]
    if sum((len(v)+31999)//32000 for v in data.values()) > 120:
        raise ValueError("Duration cap")
    return [(k, labels[k], v) for k, v in data.items()]


def stream(pcm):
    for i in range(0, len(pcm), 1280):
        yield pcm[i:i+1280]


def score(expected, text):
    # Literal WER including number formatting differences.
    def tokens(s):
        return re.findall(r"\w+", s.lower().replace("wi-fi", "wifi").replace("wi fi", "wifi"))
    reference, prediction = tokens(expected), tokens(text)
    row = list(range(len(prediction)+1))
    for i, a in enumerate(reference):
        line = [i+1]
        for j, b in enumerate(prediction):
            line.append(min(line[-1]+1, row[j+1]+1, row[j]+int(a != b)))
        row = line
    return row[-1], len(reference)


def report(key, expected, raw, recognized, final_ms, first_ms, setup_ms=0):
    edits, words = score(expected, recognized)
    print(json.dumps(dict(id=key, samples=len(raw)//2, edits=edits, words=words,
                          final_ms=final_ms, first_ms=first_ms, setup_ms=setup_ms)), flush=True)


def local(root):
    import vosk
    vosk.SetLogLevel(-1)
    model = vosk.Model(str(root / ".local/models/listen"))
    for key, expected, raw in cases(root):
        rec = vosk.KaldiRecognizer(model, 16000)
        segments = []
        first = None
        start = time.perf_counter()
        sent = 0
        for data in stream(raw):
            sent += len(data)
            time.sleep(max(0, start + sent / 32000 - time.perf_counter()))
            if rec.AcceptWaveform(data):
                segments.append(json.loads(rec.Result())["text"])
            elif first is None and json.loads(rec.PartialResult())["partial"]:
                first = round(1000 * (time.perf_counter() - start))
        segments.append(json.loads(rec.FinalResult())["text"])
        final = round(1000 * (time.perf_counter()-start) - sent/32)
        report(key, expected, raw, " ".join(segments), final, first)


if __name__ == "__main__":
    local(Path(sys.argv[1]))
