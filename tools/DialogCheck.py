"""Offline pilot, API 36. Same synthetic microphone and PCM observer as MailCheck."""
import re
import sys
import time
import xml.etree.ElementTree as ET

import MailCheck as m


def nodes():
    m.adb("shell", "uiautomator", "dump", "/data/local/tmp/access-check.xml")
    root = ET.fromstring(m.adb("exec-out", "cat", "/data/local/tmp/access-check.xml"))
    return [n.attrib for n in root.iter("node") if n.get("package") == "pl.accessos"]


def wait_idle(title, number=None, timeout=23):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        ui = nodes()
        strings = [n["text"] for n in ui if n["text"]]
        ready = any(n["content-desc"].startswith("Mów.") for n in ui)
        if ready and title in strings:
            assert m.position(strings) == number, strings
            time.sleep(.36)
            return ui
    raise AssertionError(f"Expected {title!r}, position {number}. Got {strings}")


def button(ui, title):
    node, = [n for n in ui if n["text"] == title and n["class"] == "android.widget.Button"]
    assert node["enabled"] == "true", title
    x0, y0, x1, y1 = map(int, re.findall(r"\d+", node["bounds"]))
    m.adb("shell", "input", "tap", str((x0+x1)//2), str((y0+y1)//2))


def ask(sample, title, number=None):
    clip = sample if number is not None else sample + "-closed"
    with m.record("pilot-" + clip) as levels:
        m.say(sample)
        wait_idle(title, number)
        # Exclude activation beeps. A matching title alone does not demonstrate audio.
        assert sum(t > levels[0][0]+2 and p > 60 for t, p in levels) > 25
    print(f"PASS voice {sample} -> {title} | sentence {number}", flush=True)


def dialog():
    wait_idle("Gotowe")
    with m.record("pilot-open") as levels:
        m.say("mail", cold=True)
        m.pause_at(levels, 3)
    ask("whenStart", "Start o 18:30", 3)
    ask("correct", "Przyjdź o 18:20", 3)
    m.snapshot("pilot-arrival")
    ask("fromWhere", "Źródło odpowiedzi", 3)
    m.snapshot("pilot-source")
    ask("place", "Boczna brama", 3)
    ask("confirmBy", "Piątek w południe", 3)
    ask("sensor", "Salon • 21,5 °C", 3)
    ask("inOffice", "Gabinet • 19,5 °C", 3)
    m.snapshot("pilot-office")
    ask("target", "Nastawa • 22 °C", 3)
    ask("personal", "Nie rozumiem", 3)
    with m.record("pilot-return") as levels:
        m.say("returnToMail")
        m.wait_for("Czytam mail", 3)
        m.pause_at(levels, 4)
    ask("finish", "Zakończono")
    ask("fromWhere", "Brak źródła")
    print("PASS dialogue, source, two rooms, return and clear", flush=True)


def microphone_active():
    data = m.adb("shell", "dumpsys", "audio").decode()
    section = data.split("RecordActivityMonitor dump time:", 1)[1].split("Events log:", 1)[0]
    return any("pack:pl.accessos" in record and "active? true" in record
               for record in section.split("riid "))


def early():
    # A cold start queues a greeting. Cancel before its first signal. Include
    # a positive control on the same live stream, so a dead recorder can't pass.
    m.adb("shell", "am", "force-stop", "pl.accessos")
    with m.record("pilot-early") as levels:
        m.adb("shell", "am", "start", "-W", "-n", "pl.accessos/.MainActivity")
        m.tap()
        idle = wait_idle("Zatrzymano")
        time.sleep(3)
        assert not microphone_active()
        assert not any(p > 60 for _, p in levels), "Signal before control"
        count = len(levels)
        button(idle, "Powtórz")
        wait_idle("Brak odpowiedzi")
        assert sum(p > 60 for _, p in levels[count:]) > 25
        print(f"PASS cold STOP | 0 packets above threshold before control, {count} received | audible recovery")


def microphone():
    wait_idle("Gotowe")
    for run in range(3):
        m.tap()
        m.wait_for("Słucham")
        assert microphone_active(), "No confirmed active microphone"
        start = time.monotonic()
        m.tap()
        while microphone_active():
            assert time.monotonic() - start < 2, "Microphone still active"
        elapsed = (time.monotonic() - start)*1000
        wait_idle("Zatrzymano")
        assert not microphone_active()
        print(f"PASS mic {run+1} | ADB tap to observed inactive {elapsed:.0f} ms", flush=True)
    time.sleep(8.5)
    wait_idle("Zatrzymano")
    assert not microphone_active()
    ask("sensor", "Salon • 21,5 °C")
    print("PASS microphone cancellation, late timeout and new turn", flush=True)


def buttons():
    home = wait_idle("Gotowe")
    button(home, "Pytania")
    home = wait_idle("Gotowe")
    button(home, "Salon")
    salon = wait_idle("Salon • 21,5 °C")
    button(salon, "A gabinet?")
    office = wait_idle("Gabinet • 19,5 °C")
    button(office, "Nastawa")
    target = wait_idle("Nastawa • 22 °C")
    button(target, "Czytaj mail")
    m.wait_for("Czytam mail", 1)
    m.tap()
    paused = wait_idle("Pauza", 1)
    for key, title in [("Start", "Start o 18:30"), ("Na którą?", "Przyjdź o 18:20"),
                       ("Skąd wiesz?", "Źródło odpowiedzi"), ("Miejsce", "Boczna brama"),
                       ("Termin", "Piątek w południe")]:
        button(paused, key)
        paused = wait_idle(title, 1)
        if key == "Na którą?":
            m.snapshot("pilot-questions")
        print(f"PASS button {key} | {title}", flush=True)
    button(paused, "Sterowanie")
    button(wait_idle("Piątek w południe", 1), "Dalej")
    m.wait_for("Czytam mail", 1)
    m.adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(1)
    m.adb("shell", "am", "start", "-W", "-n", "pl.accessos/.MainActivity")
    home = wait_idle("Gotowe")
    button(home, "Powtórz")
    wait_idle("Brak odpowiedzi")
    print("PASS buttons and foreground reset", flush=True)


if __name__ == "__main__":
    m.stub, m.headers = m.check_device()
    {"dialog": dialog, "mic": microphone, "buttons": buttons, "early": early}[sys.argv[1]]()
