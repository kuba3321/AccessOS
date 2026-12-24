"""Prepare reviewed local ElevenLabs previews. No network calls, credentials or synthesis."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import subprocess
import tempfile
import wave

ROOT = Path(__file__).resolve().parents[1] / ".local" / "voices042"
VOICES = ("ada", "ewa", "iga", "ola", "zosia")
LINES = {
    "preview": "Dzień dobry, tu Mila. Pan Grzegorz Brzęczek potwierdził spotkanie 12 maja o 15:30 przy ul. Łąkowej 8. Kwota wynosi 123,45 zł. Czy mam powtórzyć?",
    "listen": "Słucham.",
    "wait": "Już sprawdzam.",
    "search": "Szukam.",
    "cancel": "Anulowałam.",
    "confirm": "Potrzebuję Twojej zgody.",
    "offline": "Nie mam połączenia z internetem.",
}


def check(condition, message):
    if not condition:
        raise ValueError(message)


def local(path):
    check(not path.is_symlink() and not path.is_junction(), "Dowiązanie w ścieżce pakietu.")


def decode(file, raw, ffmpeg):
    if file.suffix == ".pcm":
        check(not raw.startswith((b"RIFF", b"ID3", b"OggS", b"fLaC")), "Kontener zamiast PCM.")
        return raw
    if file.suffix == ".wav":
        with wave.open(io.BytesIO(raw), "rb") as wav:
            check((wav.getnchannels(), wav.getsampwidth(), wav.getframerate(), wav.getcomptype()) ==
                  (1, 2, 24000, "NONE"), "Oczekuję WAV mono PCM16 24 kHz.")
            samples = wav.readframes(wav.getnframes())
            check(len(samples) == wav.getnframes() * 2, "Urwany WAV.")
            return samples
    check(ffmpeg is not None and ffmpeg.is_absolute() and ffmpeg.is_file(),
          "Dla MP3 wskaż pełną ścieżkę do zaufanego lokalnego FFmpeg.")
    # Feed bytes, never filenames or URLs. A duration guard rejects compressed inputs over the limit.
    result = subprocess.run(
        [str(ffmpeg), "-nostdin", "-v", "error", "-xerror", "-protocol_whitelist", "pipe",
         "-f", "mp3", "-i", "pipe:0", "-vn", "-t", "61", "-ar", "24000", "-ac", "1",
         "-f", "s16le", "pipe:1"],
        input=raw, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, timeout=20, check=True)
    return result.stdout


def scan(root, ffmpeg):
    local(root)
    source = root / "in"
    local(source)
    seen = set()
    for voice in VOICES:
        folder = source / voice
        local(folder)
        if not folder.exists():
            continue
        for cue, text in LINES.items():
            options = []
            for suffix in (".pcm", ".wav", ".mp3"):
                file = folder / (cue + suffix)
                local(file)
                if file.exists():
                    options.append(file)
            if not options and cue != "preview":
                continue
            check(len(options) == 1, f"{voice}/{cue} wymaga jednego pliku.")
            file = options[0]
            check(file.is_file() and 0 < file.stat().st_size <= 4_000_000, "Niepoprawny plik.")
            raw = file.read_bytes()
            pcm = decode(file, raw, ffmpeg)
            limit = 60 if cue == "preview" else 10
            check(4800 <= len(pcm) <= limit * 48000 and len(pcm) % 2 == 0,
                  f"{voice}/{cue} ma niewłaściwą długość.")
            check(any(x not in (0, 255) for x in pcm[1::2]), "Brak wyraźnego sygnału.")
            digest = hashlib.sha256(pcm).hexdigest()
            check(digest not in seen, "Identyczne nagranie w różnych miejscach pakietu.")
            seen.add(digest)
            yield voice, cue, pcm, {
                "path": file.relative_to(source).as_posix(), "text": text,
                "source_sha256": hashlib.sha256(raw).hexdigest(), "pcm_sha256": digest,
                "verified": False,
            }
    check(seen, "Brak próbek do sprawdzenia.")


def inspect_sources(root, ffmpeg=None):
    files = [record for _, _, _, record in scan(root, ffmpeg)]
    return {"source": "ElevenLabs Voice Design", "language": "pl", "files": files}


def install(root, review, ffmpeg=None):
    assets = root / "assets"
    local(assets)
    dest = assets / "mila42"
    local(dest)
    if dest.exists():
        raise FileExistsError("Zachowano istniejący pakiet.")
    check(not assets.exists() or not any(assets.iterdir()), "Katalog zasobów musi być pusty.")
    # Stage outside the Gradle input directory. Only approved, unchanged PCM can enter the APK.
    with tempfile.TemporaryDirectory(dir=root) as tmp:
        stage = Path(tmp) / "mila42"
        records = []
        for voice, cue, pcm, record in scan(root, ffmpeg):
            records.append({**record, "verified": True})
            target = stage / voice / (cue + ".pcm")
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(pcm)
        expected = {"source": "ElevenLabs Voice Design", "language": "pl", "files": records}
        check(review == expected and all(row["verified"] is True for row in review["files"]),
              "Brak potwierdzenia pochodzenia i odsłuchu albo pliki zmieniły się po kontroli.")
        assets.mkdir(exist_ok=True)
        stage.rename(dest)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("review", "install"))
    parser.add_argument("--ffmpeg", type=Path)
    args = parser.parse_args()
    review = ROOT / "review.json"
    try:
        local(ROOT)
        local(review)
        if args.action == "review":
            plan = inspect_sources(ROOT, args.ffmpeg)
            with review.open("x", encoding="utf-8") as file:
                json.dump(plan, file, ensure_ascii=False, indent=2)
            print("Sprawdź pochodzenie, głos i tekst w .local/voices042/review.json.")
        else:
            install(ROOT, json.loads(review.read_text(encoding="utf-8")), args.ffmpeg)
            print("Przygotowano lokalne próbki PCM dla następnej kompilacji.")
    except (OSError, EOFError, ValueError, wave.Error, subprocess.SubprocessError) as error:
        parser.exit(1, f"Import wstrzymany. {error}\n")


if __name__ == "__main__":
    main()
