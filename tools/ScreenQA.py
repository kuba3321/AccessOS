"""Temporary, restricted lab service on the AccessOS_Flash_QA AVD only."""
from contextlib import contextmanager
from pathlib import Path
import subprocess
import sys
import time

sys.path.insert(0, str(Path(__file__).resolve().parent))
from GeminiCheck import adb, env, serial, verify

COMPONENT = "pl.accessos/pl.accessos.LabScreenService"
RUNNER = "pl.accessos.test/pl.accessos.PilotChecks"


def setting(name):
    return adb("shell", "settings", "get", "secure", name).decode().strip()


@contextmanager
def temporary_screen(*, instrumentation=False):
    verify()
    names = ("enabled_accessibility_services", "accessibility_enabled")
    initial = [setting(k) for k in names]
    if initial[0] not in ("null", "") or initial[1] != "0":
        raise RuntimeError("Unexpected QA accessibility state")
    try:
        for name, value in zip(names, (COMPONENT, "1")):
            adb("shell", "settings", "put", "secure", name, value)
        # A finished instrumentation process can already have been stopped
        # by Android. Its own test checks the bound service and the tree.
        if not instrumentation:
            time.sleep(1.2)
            assert setting(names[0]) in (COMPONENT, "pl.accessos/.LabScreenService")
            assert setting(names[1]) == "1"
        yield
    finally:
        verify()
        if setting(names[0]) not in (COMPONENT, "pl.accessos/.LabScreenService", "", "null"):
            raise RuntimeError("Unexpected service change")
        for name, value in zip(names, initial):
            if value == "null":
                adb("shell", "settings", "delete", "secure", name)
            else:
                adb("shell", "settings", "put", "secure", name, value or "''")
        time.sleep(.65)
        assert [setting(k) for k in names] == initial
        print("PASS temporary screen service reverted", flush=True)


def checks():
    import MailCheck as m
    m.stub, m.headers = verify()
    suites = sorted(p.stem for p in Path("app/src/test/java/pl/accessos").glob("*Test.kt"))
    def test(name, argument, value):
        proc = subprocess.Popen(["adb.exe", "-s", serial, "shell", "am", "instrument", "-w",
                                 "-e", argument, value, RUNNER], stdout=subprocess.PIPE, env=env)
        try:
            if value == "allowed":
                time.sleep(1)
                with temporary_screen(instrumentation=True):
                    result = proc.communicate(timeout=30)[0].decode()
            else:
                result = proc.communicate(timeout=180)[0].decode()
        finally:
            if proc.poll() is None:
                proc.kill()
                proc.wait()
        print(result)
        assert name in result and "INSTRUMENTATION_CODE: -1" in result
    with m.record("d3-cues") as signal:
        test("pilot=PASS", "suites", ",".join(suites))
    assert sum(peak > 60 for _, peak in signal) > 100
    print("PASS local audio on AVD", flush=True)
    for mode in ("denied", "allowed", "denied"):
        test("screenLab=PASS " + mode, "screenLab", mode)


if __name__ == "__main__":
    if not __debug__:
        raise RuntimeError("Assertions required")
    checks()
