"""Local integration test. Only a separate, offline AccessOS_Flash_QA emulator."""
import os
from pathlib import Path
import re
import secrets
import subprocess
import time

import MailCheck as m
from AiCheck import submit
from DialogCheck import nodes
import AudioCheck

serial = "emulator-5578"
socket = "localabstract:pl.accessos.bridge"
env = {k: v for k, v in os.environ.items() if not k.upper().startswith(("OPENAI_", "ACCESSOS_", "GEMINI_", "GOOGLE_", "DASHSCOPE_", "QWEN_"))}


def adb(*args, data=None):
    return subprocess.check_output(["adb.exe", "-s", serial, *args], input=data, timeout=15, env=env)


def verify():
    if (adb("emu", "avd", "name").splitlines()[0] != b"AccessOS_Flash_QA"
            or adb("shell", "settings", "get", "global", "airplane_mode_on").strip() != b"1"
            or adb("shell", "settings", "get", "global", "wifi_on").strip() != b"0"):
        raise RuntimeError("Expected offline AccessOS_Flash_QA")
    folder = Path(os.environ["LOCALAPPDATA"]) / "Temp/avd/running"
    for path in folder.glob("pid*.ini"):
        config = dict(line.split("=", 1) for line in path.read_text().splitlines() if "=" in line)
        if (config.get("avd.name") == "AccessOS_Flash_QA" and config.get("port.serial") == "5578"
                and config.get("grpc.port") == "8560"):
            stub = AudioCheck.EmulatorControllerStub(AudioCheck.grpc.insecure_channel("127.0.0.1:8560"))
            headers = (("authorization", "Bearer " + config["grpc.token"]),)
            if stub.getMicrophoneState(AudioCheck.Empty(), metadata=headers, timeout=3).realAudioEnabled:
                raise RuntimeError("Host mic enabled")
            return stub, headers
    raise RuntimeError("QA AVD unavailable")


def wait(title):
    end = time.monotonic() + 55
    while time.monotonic() < end:
        ui = nodes()
        strings = [n["text"] for n in ui if n["text"]]
        if title in strings and any(n["content-desc"].startswith("Mów.") for n in ui):
            assert "●  Google Gemini" in strings, strings
            time.sleep(.4)
            return ui
    raise AssertionError(strings)


def check():
    level = re.search(rb"level: (\d+)", adb("shell", "dumpsys", "battery"))[1].decode()
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    with m.record("flash-notice") as sound:
        adb("shell", "am", "start", "-S", "-W", "-n", "pl.accessos/.MainActivity")
        ui = wait("Gotowe")
    assert sum(peak > 60 for _, peak in sound) > 100
    m.snapshot("flash-ready")
    with m.record("flash-answer") as sound:
        submit(ui, "Ile mam baterii")
        result = wait("Odpowiedź")
    assert sum(peak > 60 for _, peak in sound) > 25
    strings = [n["text"] for n in result if n["text"]]
    assert "Odczyt z telefonu • bateria" in strings, strings
    assert "Próba lokalna. Bateria ma " + level + "%." in strings, strings
    m.snapshot("flash-result")
    print("PASS offline mock • Google Gemini notice, source label, battery " + level + "% and audio")


if __name__ == "__main__":
    if not __debug__:
        raise RuntimeError("Assertions required")
    m.stub, m.headers = verify()
    m.adb = adb
    print("AccessOS_Flash_QA • host microphone OFF • airplane mode • Wi-Fi OFF", flush=True)
    paired = redirected = False
    with subprocess.Popen(["node", "tools/GeminiMock.mjs"], env=env, stdin=subprocess.PIPE,
                          stdout=subprocess.PIPE, text=True, encoding="utf-8") as bridge:
        try:
            token = secrets.token_hex(32)
            bridge.stdin.write(token + "\n")
            bridge.stdin.flush()
            port = int(bridge.stdout.readline())
            adb("reverse", "--no-rebind", socket, "tcp:" + str(port))
            redirected = True
            adb("shell", "-T", "run-as pl.accessos sh -c 'umask 077; mkdir -p files && set -C && cat > files/accessos.pair'",
                data=("gemini\n" + token + "\n").encode())
            paired = True
            check()
        finally:
            try:
                if paired:
                    adb("shell", "run-as", "pl.accessos", "rm", "-f", "files/accessos.pair")
            finally:
                if redirected:
                    adb("reverse", "--remove", socket)
                output, _ = bridge.communicate(input="stop\n", timeout=10)
        print(output.strip())
        assert bridge.returncode == 0
