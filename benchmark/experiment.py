"""Offline paired test material. No provider, network transport, key or live execution."""
import argparse
from hashlib import sha256
from pathlib import Path
import random
import re

from run import encode, export, manifest, parse_trace, require


def prepare(root, seed, order_seed):
    """Write pairs of identical inputs. Randomize which configuration goes first."""
    root.mkdir(parents=True, exist_ok=False)
    rng = random.Random(order_seed)
    manifest_rows = []
    schedule = []
    for split in ("dev", "holdout"):
        cases, suite = manifest(split, seed)
        folder = root/split
        export(cases, suite, folder)
        rows = [parse_trace(line) for line in (folder/"inputs.jsonl").read_text(encoding="utf-8").splitlines()]
        require(len(rows) == len(cases), "incomplete export")
        manifest_rows.append(dict(split=split, suite=suite, count=len(rows)))
        # Every item is presented in both orders over the three repeats.
        first = [i % 2 for i in range(len(rows))]
        rng.shuffle(first)
        for iteration in range(3):
            indices = list(range(len(rows)))
            rng.shuffle(indices)
            for i in indices:
                row = rows[i]
                payload = dict(utterance=row["utterance"], context=row["context"].copy())
                image = payload["context"].pop("image", None)
                require(not ({"sandbox", "gold"} & payload["context"].keys()), "private key in export")
                digest = sha256(encode(payload).encode())
                if image:
                    digest.update((folder/image).read_bytes())
                order = ("A", "B") if (first[i]+iteration) % 2 == 0 else ("B", "A")
                for config in order:
                    schedule.append(dict(id=row["id"], split=split, repeat=iteration+1,
                                         config=config, payload_sha256=digest.hexdigest(),
                                         channel="image+text" if image else "text"))
    with (root/"order.jsonl").open("x", encoding="utf-8") as file:
        for item in schedule:
            print(encode(item), file=file)
    metadata = dict(seed=seed, order_seed=order_seed, mode="offline-plan", repeats=3,
                    suites=manifest_rows, slots=len(schedule), providers=[], channels_approved=[])
    (root/"manifest.json").write_text(encode(metadata)+"\n", encoding="utf-8")
    return metadata


def load_payload(root, slot):
    """Fixture loader for a future adapter. Return just speech text, context and image bytes."""
    split = slot["split"]
    require(split in {"dev", "holdout"}, "split")
    folder = root/split
    rows = (parse_trace(line) for line in (folder/"inputs.jsonl").read_text(encoding="utf-8").splitlines())
    row, = [r for r in rows if r["id"] == slot["id"]]
    data = dict(utterance=row["utterance"], context=row["context"])
    require(not ({"sandbox", "gold"} & data["context"].keys()), "private key in export")
    name = data["context"].pop("image", None)
    image = None
    digest = sha256(encode(data).encode())
    if name:
        require(name == row["id"]+".png" and re.fullmatch(r"[dh][0-9]{3}\.png",name), "invalid image")
        image = (folder/name).read_bytes()
        digest.update(image)
    require(slot["payload_sha256"] == digest.hexdigest(), "input changed since preparation")
    return data, image


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--path", type=Path, required=True)
    cli.add_argument("--seed", type=int, default=7129)
    cli.add_argument("--order-seed", type=int, default=2312)
    args = cli.parse_args()
    print(encode(prepare(args.path, args.seed, args.order_seed)))
