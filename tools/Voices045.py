"""Check and package only the original private offline comparison. Python 3.12."""
import argparse
import hashlib
from pathlib import Path
import tempfile
import wave
import zipfile

from Voices042 import VOICES, check, decode, local

ROOT = Path(__file__).resolve().parents[1] / ".local"

# PCM fingerprints from the fifteen synthetic WAVs in the 0.4.2 gallery.
# Never use the design preview identifiers as library or conversation voice IDs.
EXPECTED = {
    "ada1": "27ecefb0d76cf218d6bd3b43cf499e5e8dbffa962122b2917f2a5e54108cd71b",
    "ada2": "9a965d463dbf158ff7559679f8c4a3a688d1b6e1747e5a1c42ad5e8f7662e694",
    "ada3": "8083ce212398520a9eee8a6b3e62e6a92f767486ff4e949773727f81e52bba1b",
    "ewa1": "5b29efaafd566e385ffbf4b9a35d319c02b429e564a7ca4751e635354668866c",
    "ewa2": "968f6ef1a67d89700a6add4486aa011297b5cdf185e6ce6289f5174969dd34c1",
    "ewa3": "6ff4eb4391c5c1e246b072410418ab7afa12ecd6dc5709387a310192ed014985",
    "iga1": "ab3f3559c06959e341db1f0cd26522fa9e63d46fb963c16e242eb0ecc51d5302",
    "iga2": "d0a916aa0021bee7657190e1a3b18cfe6519fe43d9e5bd6272f77c7d94477269",
    "iga3": "82aa53c4cfb66264c10ebe8b97fe880353efdb5975a5326cd54767888f545912",
    "ola1": "6615ee6025a7a12b8ab07d9a40ba216a73d9345f66e8a9c0eaafac2b92cdbbd6",
    "ola2": "e73459f279d2c27725f4a52fa79fa794696534c04983170514cd5e492f566ea0",
    "ola3": "f0b8d6300ea68b059dc8cec1a6d088fd931bb2eacbc822aaaa54eaf5d0853605",
    "zosia1": "a503513b2a4b0cef1c93de82ed07eaf5566809c689090884fe9beffad942d4ad",
    "zosia2": "56c1e5b0a7223e7bbfcb3ec78dc2eb426bdd9b9bf3c6b6dcb563b86b8c3ad5eb",
    "zosia3": "8cab204996d2b9fff23df65baa966b76bc36636c5b8ee8cbf171e803dffa5115",
}


def targets():
    return {f"mila45/{profile}/{number}.pcm": profile + str(number)
            for profile in VOICES for number in (1, 2, 3)}


def samples(root):
    source = root / "voices042" / "compare"
    for folder in (root, source.parent, source):
        local(folder)
    for target, name in targets().items():
        path = source / (name + ".wav")
        local(path)
        check(path.is_file() and 0 < path.stat().st_size <= 4_000_000, f"Brak poprawnej próbki {name}.")
        pcm = decode(path, path.read_bytes(), None)
        check(hashlib.sha256(pcm).hexdigest() == EXPECTED[name], f"Zmieniona próbka {name}.")
        yield target, pcm


def install(root):
    files = dict(samples(root))
    dest = root / "voices045" / "assets"
    local(dest.parent)
    local(dest)
    if dest.exists():
        # Reject stray files as the entire assets directory would be part of the private APK.
        folders = {"mila45"} | {"mila45/" + profile for profile in VOICES}
        found = set()
        for path in dest.rglob("*"):
            local(path)
            name = path.relative_to(dest).as_posix()
            if path.is_dir():
                check(name in folders, "Nieoczekiwany katalog w zasobach.")
            else:
                check(name in files and path.is_file() and path.stat().st_size == len(files[name])
                      and path.read_bytes() == files[name], "Niezgodne zasoby. Zachowano oryginał.")
                found.add(name)
        check(found == files.keys(), "Niekompletny pakiet. Zachowano oryginał.")
        return
    dest.parent.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=dest.parent) as tmp:
        stage = Path(tmp) / "assets"
        for name, pcm in files.items():
            path = stage / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(pcm)
        stage.rename(dest)


def verify(apk):
    expected = {"assets/" + path: EXPECTED[name] for path, name in targets().items()}
    with zipfile.ZipFile(apk) as archive:
        actual = [name for name in archive.namelist() if name.startswith("assets/mila45/")]
        check(sorted(actual) == sorted(expected), "Nieprawidłowa zawartość katalogu mila45.")
        for path, digest in expected.items():
            check(archive.getinfo(path).file_size <= 4_000_000 and
                  hashlib.sha256(archive.read(path)).hexdigest() == digest, "Niezgodny PCM w APK.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="action", required=True)
    commands.add_parser("check")
    commands.add_parser("install")
    commands.add_parser("verify").add_argument("apk", type=Path)
    args = parser.parse_args()
    try:
        if args.action == "check":
            lengths = [len(pcm) / 48000 for _, pcm in samples(ROOT)]
            print(f"{len(lengths)} próbek PCM. Czas od {min(lengths):.2f} do {max(lengths):.2f} s.")
        elif args.action == "install":
            install(ROOT)
            print("Sprawdzono lokalny zestaw w .local/voices045/assets. Tylko do użytku prywatnego.")
        else:
            verify(args.apk)
            print("Wszystkie 15 próbek w APK jest zgodnych z galerią.")
    except (OSError, EOFError, ValueError, wave.Error, zipfile.BadZipFile) as error:
        parser.exit(1, f"Przerwano. {error}\n")


if __name__ == "__main__":
    main()
