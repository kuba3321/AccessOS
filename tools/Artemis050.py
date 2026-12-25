"""Próba planu i indeksu ekranu z Google ARTEMIS bez inicjalizacji pakietu."""

import argparse
import ast
import hashlib
from pathlib import Path
import re
import sys
from types import ModuleType, SimpleNamespace

REVISION = "351ca8422f7b5b54e80a9c1ce03a222e02415b6b"
PLAN = "artemis/utils/plan_grammar.py"
GEOMETRY = "artemis/agents/explorer/geometry.py"
INDEX = "artemis/agents/explorer/screen_index.py"
BOUNDS = "artemis/utils/visualization.py"
DIGESTS = {
    PLAN: "587d3049ece6dd9332d2f2271d18fe62d98ae827591e45e8478609c7bc0d66c2",
    GEOMETRY: "43a2b909217cffda70d401e0c9b30db5b40c0a6fcc88f32a06789f00a101b3c1",
    INDEX: "961750750eb7f657aca653afc207a48ce6dc767533f5cd8ce8e65cfb5fbef8d9",
    BOUNDS: "b3c6d8df67df28bab7472ee60792bb1ec7325e8bf424b884a92d736cc3bae961",
}


def load_verified(root: Path) -> tuple[ModuleType, ModuleType, ModuleType]:
    """Sprawdź wszystkie kopie przed wykonaniem. Nie dodawaj katalogu do sys.path."""
    if not (sys.flags.isolated and sys.flags.no_site and sys.flags.dont_write_bytecode):
        raise SystemExit("Użyj python -I -S -B.")
    if root.drive.startswith("\\\\"):
        raise SystemExit("Wymagany katalog lokalny.")
    sources = {}
    for path, digest in DIGESTS.items():
        try:
            data = (root / path).read_bytes().replace(b"\r\n", b"\n")
        except OSError:
            raise SystemExit(f"Brak odczytu {path}") from None
        if hashlib.sha256(data).hexdigest() != digest:
            raise SystemExit(f"Odrzucono zmieniony plik {path}")
        sources[path] = data

    def load(path: str) -> ModuleType:
        module = ModuleType("_artemis050_" + Path(path).stem)
        # dataclasses z odroczonymi adnotacjami odczytuje sys.modules.
        sys.modules[module.__name__] = module
        exec(compile(sources[path], path, "exec"), module.__dict__)
        return module

    # ScreenIndex wymaga tylko jednej funkcji z modułu z zależnościami graficznymi.
    # Wykonujemy jej oryginalną definicję, pomijając resztę tamtego modułu.
    tree = ast.parse(sources[BOUNDS], filename=BOUNDS)
    tree.body = [node for node in tree.body
                 if isinstance(node, ast.FunctionDef) and node.name == "parse_bounds"]
    bounds = ModuleType("artemis.utils.visualization")
    bounds.re = re
    sys.modules[bounds.__name__] = bounds
    exec(compile(tree, BOUNDS, "exec"), bounds.__dict__)
    return load(PLAN), load(GEOMETRY), load(INDEX)


def expect(condition: bool, label: str) -> None:
    if not condition:
        raise SystemExit("BŁĄD " + label)
    print("OK", label)


def check_plan(plan: ModuleType) -> None:
    first = "- [/] Otwórz próbną listę\n  - verify: Widok listy\n- [ ] Odczytaj pozycję\n"
    change = "- [x] Otwórz próbną listę\n- [/] Odczytaj pozycję\n"
    before, after = plan.parse_plan(first), plan.parse_plan(change)
    expect(not before.all_top_level_done and not plan.parse_plan("").all_top_level_done,
           "plan_incomplete")
    lost = plan.missing_check_items(before, after)
    expect(len(lost) == 1 and lost[0].text == "Widok listy", "removed_check")
    fixed = plan.restore_missing_check_items(first, change)
    expect(fixed == "- [x] Otwórz próbną listę\n  - verify: Widok listy\n- [/] Odczytaj pozycję\n",
           "restored_at_parent")
    expect(plan.restore_missing_check_items(first, fixed) is None, "no_duplicate")
    # Dwie obserwacje ograniczeń. Nie są kryteriami akceptacji dla AccessOS.
    orphan = plan.restore_missing_check_items(first, "- [/] Odczytaj pozycję\n")
    expect(orphan == "- [/] Odczytaj pozycję\n- verify@end: Widok listy\n",
           "observed_orphan_deferred")
    nested = plan.parse_plan("- [x] Odczytaj\n  - [!] Pobierz wynik\n")
    expect(nested.all_top_level_done, "observed_done_despite_blocked_child")


def check_geometry(geo: ModuleType) -> None:
    state = SimpleNamespace(operator_raw_data={"width": 1080, "height": 2400})
    ctx = SimpleNamespace(device=SimpleNamespace(device_width=720, device_height=1280))
    size = geo.resolve_screen_size(ctx, state)
    expect(size == (1080, 2400), "observation_over_device")
    expect(geo.norm_to_pixel(500, 500, *size) == (540, 1200), "center")
    expect(not geo.is_valid_norm_point([-1, 200]), "negative_rejected")
    expect(geo.is_valid_norm_point([1000, 1000])
           and geo.norm_to_pixel(1000, 1000, *size) == (1080, 2400),
           "observed_out_of_bounds_at_maximum")


def check_index(index_module: ModuleType) -> None:
    rows = [
        {"text": "Zobacz   szczegóły", "bounds": "[10,20][180,60]", "clickable": True},
        {"content-desc": "Zobacz szczegóły", "bounds": "[10,120][180,160]", "clickable": True},
        {"text": "Zobacz szczegóły", "bounds": "[10,220][180,260]"},
        {"text": "Ukryty", "bounds": "[100,110][100,140]"},
    ]
    index = index_module.ScreenIndex.from_hierarchy(rows, width=200, height=200)
    hits = index.exact_matches(" ZOBACZ SZCZEGÓŁY ")
    expect(len(index) == 2, "offscreen_and_zero_area_ignored")
    expect([hit.center for hit in hits] == [(95, 40), (95, 140)], "two_polish_targets")
    expect(not index.exact_matches("szczegóły") and len(index.search_text("szczegóły")) == 2,
           "fuzzy_only")
    # Sztuczna pozycja OCR. Nie wykonujemy rozpoznawania tekstu.
    combined = [{"text": "Lista", "bounds": "[10,20][180,60]",
                 "ocr_elements": [{"text": "Lista", "bounds": "[10,20][180,60]"}]}]
    same = index_module.ScreenIndex.from_hierarchy(combined, width=200, height=200)
    expect([e.source for e in same.exact_matches("Lista")] == ["ocr"],
           "observed_ocr_first_for_identical_box")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("upstream", type=Path, help="lokalny katalog źródeł ARTEMIS")
    args = parser.parse_args()
    plan, geometry, index = load_verified(args.upstream)
    print("source_reference", REVISION)
    check_plan(plan)
    check_geometry(geometry)
    check_index(index)


if __name__ == "__main__":
    main()
