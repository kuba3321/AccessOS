"""Real local LLM + real emulator reads. Synthetic input only. Never starts a cloud provider."""
import json
import os
import re
import subprocess
import time

import MailCheck as m
from DialogCheck import nodes, button


def idle(expected="Odpowiedź", timeout=85):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        ui = nodes()
        strings = [n["text"] for n in ui if n["text"]]
        if "●  AI na PC" in strings and any(n["content-desc"].startswith("Mów.") for n in ui):
            time.sleep(.36)
            assert expected in strings, strings
            return ui
    raise AssertionError(strings)


def submit(ui, question):
    assert re.fullmatch(r"[a-zA-Z0-9 ]+", question)
    field, = [n for n in ui if n["class"] == "android.widget.EditText"]
    left, top, right, bottom = map(int, re.findall(r"\d+", field["bounds"]))
    m.adb("shell", "input", "tap", str((left+right)//2), str((top+bottom)//2))
    m.adb("shell", "input", "text", question.replace(" ", "%s"))
    m.adb("shell", "input", "keyevent", "66")


def observe(name, question, source, voice=False):
    ui = idle(observe.previous)
    with m.record("ai-" + name) as levels:
        if voice:
            m.say(question, cold=True)
        else:
            submit(ui, question)
        state = idle()
    observe.previous = "Odpowiedź"
    strings = [n["text"] for n in state if n["text"]]
    result = strings[strings.index("Odpowiedź") + 1]
    evidence = next(s for s in strings if s.startswith(("Odczyt z telefonu", "Odpowiedź bez")))
    print(name, question, "→", result, "|", evidence, flush=True)
    assert source in evidence, evidence
    assert sum(peak > 60 and (not voice or t - levels[0][0] > 4) for t, peak in levels) > 25
    m.snapshot("ai-" + name)
    return result


def test():
    observe.previous = "Gotowe"
    idle("Gotowe")
    m.snapshot("ai-start")
    free = int(m.adb("shell", "df", "-k", "/data").splitlines()[-1].split()[3])*1024
    level = int(re.search(rb"level: (\d+)", m.adb("shell", "dumpsys", "battery"))[1])
    release = m.adb("shell", "getprop", "ro.build.version.release").decode().strip()
    print("AVD bytes available", free, "battery", level, "Android", release, flush=True)
    assert 8e9 < free < 16e9, "These file sizes assume a particular QA partition"
    one = observe("one", "Czy zmieszcze na telefonie film o wielkosci 8 GB", "miejsce na pliki")
    two = observe("two", "A dwa takie same filmy", "miejsce na pliki")
    # These verdicts now come from the deterministic comparator. Also inspect the operands.
    assert any(abs(float(value.replace(",", ".")) - free / 1e9) < .02
               for value in re.findall(r"\d+[.,]\d+", one))
    assert one.startswith("Tak, wystarczy miejsca.") and "Potrzeba 8 GB" in one
    assert two.startswith("Nie, zabraknie miejsca.") and "Potrzeba 16 GB" in two
    button(idle(), "Nowa rozmowa")
    observe.previous = "Gotowe"
    battery = observe("power", "phonePower", "bateria", voice=True)
    assert str(level) in battery or (level == 100 and "sto procent" in battery.lower())
    # QA hardware simulation only. Restore the exact prior charge even on a failed assertion.
    capacity = re.search(rb"capacity: (\d+)", m.adb("emu", "power", "display"))[1].decode()
    assert int(capacity) == level and level != 37
    try:
        m.adb("emu", "power", "capacity", "37")
        time.sleep(1)
        assert b"level: 37" in m.adb("shell", "dumpsys", "battery")
        refreshed = observe("refresh", "A ile ma bateria teraz", "bateria")
        assert "37" in refreshed or "trzydzieści siedem" in refreshed.lower()
    finally:
        m.adb("emu", "power", "capacity", capacity)
        time.sleep(1)
        assert ("level: " + capacity).encode() in m.adb("shell", "dumpsys", "battery")
    before = m.adb("shell", "date", "+%H:%M").decode().strip()
    multi = observe("multi", "Podaj mi godzine i wersje Androida", "zegar")
    after = m.adb("shell", "date", "+%H:%M").decode().strip()
    assert any(value in multi for value in (before, after)) and release in re.sub(r"\d+:\d+", "", multi)
    general = observe("general", "Co to jest tryb samolotowy", "bez odczytu")
    assert "samolot" in general.lower() or "telefon" in general.lower()
    mail = observe("no-mail", "Przeczytaj najnowszy mail", "bez odczytu")
    assert "nie" in mail.lower()
    submit(idle(), "Opowiedz o historii internetu w dwudziestu zdaniach")
    time.sleep(.12)
    m.tap()
    idle("Zatrzymano")
    time.sleep(3)
    idle("Zatrzymano")
    print("PASS STOP and no late response", flush=True)
    observe.previous = "Zatrzymano"
    observe("recovery", "Ile mam wolnego miejsca", "miejsce na pliki")
    print("PASS local assistant on QA AVD", flush=True)


if __name__ == "__main__":
    m.stub, m.headers = m.check_device()
    env = {k: v for k, v in os.environ.items() if not k.upper().startswith(("OPENAI_", "ACCESSOS_", "GEMINI_", "GOOGLE_"))}
    bridge = subprocess.Popen(["node", "bridge/start.mjs", "local"], env=env, stdin=subprocess.PIPE,
                              stdout=subprocess.PIPE, text=True, encoding="utf-8")
    try:
        assert "• local •" in bridge.stdout.readline()
        test()
    finally:
        metrics, _ = bridge.communicate(input="\n", timeout=30)
        records = []
        for line in metrics.splitlines():
            row = json.loads(line)
            assert row["mode"] == "local" and row.get("microUsd", 0) == 0
            records.append(row)
            print(line)
        assert bridge.returncode == 0
    assert any(row.get("status") == "cancelled" for row in records)
