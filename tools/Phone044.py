"""Private pilot QA on the offline AOSP emulator. No speech or microphone access on the host."""
import threading
import wave
from Starts043 import qa, pkg, shell, wait, time, ui
from Permission043 import click


def run():
    stub, headers = qa.check_device(pkg)
    assert not qa.adb("reverse", "--list").strip()
    assert any("versionName="+x in shell("dumpsys","package",pkg) for x in ("0.4.4","0.4.5"))
    baseline = shell("dumpsys", "battery")
    assert "AC powered: true" in baseline and "UPDATES STOPPED" not in baseline
    folder = qa.local / ("phone44-" + str(time.time_ns()))
    folder.mkdir()
    print(folder, flush=True)
    permission = "android.permission.RECORD_AUDIO"
    events = []
    worker = threading.Thread(target=qa.capture, args=(stub, headers, events, 145),daemon=True)

    def save(name):
        (folder / (name + ".png")).write_bytes(qa.adb("exec-out", "screencap", "-p"))

    def button(text):
        click(lambda v: v.get("text") == text and v.get("clickable") == "true")

    def read(name, title, words):
        button("Sprawdź telefon")
        if name == "internet":
            wait("Czy działa internet?")
            save("menu")
        pos = len(events)
        button(title)
        time.sleep(.48)
        save(name)
        state = ui()
        print(name, state[:420], flush=True)
        assert any(w in state for w in words), name
        wait("Poproś o dostęp do mikrofonu")
        assert "running" not in shell("cmd", "appops", "get", pkg, "RECORD_AUDIO").lower()
        assert any(any(p) for _, p in events[pos:]), name
        with wave.open(str(folder / (name + ".wav")), "wb") as w:
            w.setparams((1,2,16000,0,"NONE",""))
            for _, p in list(events[pos:]):
                w.writeframesraw(p)

    unplugged = False
    try:
        shell("pm", "revoke", pkg, permission)
        shell("am", "start", "-S", "-W", "-n", pkg + "/pl.accessos.MainActivity")
        time.sleep(8)
        wait("Poproś o dostęp do mikrofonu")
        save("home")
        worker.start()
        read("internet", "Czy działa internet?", ("Tryb samolotowy jest włączony",))
        read("ring", "Dlaczego nie słyszę dzwonka?", ("Głośność dzwonka to", "Dzwonek jest wyciszony"))
        read("ac", "Zasilanie i ładowanie", ("ładowarkę sieciową",))
        unplugged = True
        shell("dumpsys", "battery", "unplug")
        # Android's battery service keeps status=CHARGING when only AC is removed.
        if "status: 2" in shell("dumpsys", "battery"):
            read("conflict", "Zasilanie i ładowanie", ("Stan telefonu zmienił się",))
        shell("dumpsys", "battery", "set", "status", "3")
        assert "status: 3" in shell("dumpsys", "battery")
        read("battery", "Zasilanie i ładowanie", ("Telefon korzysta z baterii",))
        assert not any("granted=true" in l for l in shell("dumpsys", "package", pkg).splitlines() if permission in l)
        print("PASS offline, permission denied, no mic, checked AC and battery",flush=True)
    finally:
        if unplugged:
            shell("dumpsys", "battery", "reset")
        shell("am", "force-stop", pkg)
        shell("pm", "grant", pkg, permission)
        qa.check_device(pkg)
        assert "AC powered: true" in shell("dumpsys", "battery")


if __name__ == "__main__":
    run()
