"""Pixel 10 Pro XL only. Touch input here represents the user's emergency STOP or interruption."""
from pathlib import Path
import sys
import time
import json
sys.path.insert(0, str(Path(__file__).parent))
from PlayQA import connect, shell, run, trace, dest, frozen

def until(token, seconds=15):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        lines = trace()
        if token in lines:
            return lines
        if "closed" in lines:
            raise RuntimeError(lines[-450:])
        time.sleep(.045)
    raise RuntimeError("timeout " + token)

def test(stage, token, location, wait):
    shell("am", "force-stop", "pl.accessos.fixture")
    shell("input", "keyevent", "HOME")
    time.sleep(.8)
    run("logcat", "-c")
    if stage != "mic":
        run("shell", "-T", "run-as pl.accessos sh -c 'umask 077; cat > files/live.transcript'",
            data=json.loads(frozen.read_bytes())[0]["q"].encode())
    shell("input", "keyevent", "KEYCODE_ASSIST")
    until(token, 35)
    time.sleep(wait)
    if stage == "mic":
        (dest / "listen.png").write_bytes(run("exec-out", "screencap", "-p"))
    before = trace()
    assert "closed" not in before
    if stage == "nav":
        assert "result=" not in before
    start = time.monotonic()
    if location:
        shell("input", "tap", *location)
    else:
        shell("input", "keyevent", "HOME")
    until("closed", 3)
    ms = round(1000 * (time.monotonic() - start))
    time.sleep(6.5 if stage == "delay" else 1.4)
    after = trace()
    assert "played=true" not in after and after.count("closed") == 1 and after.count("show flags") == 1
    assert "activity=" not in after.split("closed")[-1] and "speech" not in after.split("closed")[-1]
    if stage != "speech":
        assert "result=true" not in after
    (dest / ("stop-" + stage + ".txt")).write_text(after + "\nhost_ms " + str(ms), encoding="utf8")
    print("PASS", stage, ms, flush=True)

if __name__ == '__main__':
    assert run("emu","avd","name").splitlines()[0] == b"AccessOS_Play_QA"
    assert "1344x2992" in shell("wm", "size") and "480" in shell("wm","density")
    assert shell("settings","get","global","airplane_mode_on") == "1"
    assert shell("settings","get","global","wifi_on") == "0"
    connect()
    bottom = ("1000","2780")
    top = ("670","273")
    if sys.argv[1:] == ["delay"]:
        test("delay", "Analizuję ekran", top, .65)
    else:
        test("mic", "listening", bottom, .2)
        test("nav", "Otwieram aplikację", top, .34)
        test("speech", "AccessLive: speech", bottom, .38)
        test("background", "Otwieram pocztę", None, .08)
