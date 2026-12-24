"""Local smoke test for the fixed, empty Pixel 6 AVD. Uses synthetic Polish speech only."""
import array
import os
from pathlib import Path
import subprocess
import sys
import threading
import time
import wave
import xml.etree.ElementTree as ET

import grpc
from google.protobuf.empty_pb2 import Empty

local = Path(__file__).resolve().parents[1] / ".local"
sys.path.insert(0, str(local))
import emulator_controller_pb2 as pb
from emulator_controller_pb2_grpc import EmulatorControllerStub


def adb(*args):
    return subprocess.check_output(["adb.exe", "-s", "emulator-5574", *args], timeout=10)


def connect():
    folder = Path(os.environ["LOCALAPPDATA"]) / "Temp/avd/running"
    for path in folder.glob("pid*.ini"):
        config = dict(line.split("=", 1) for line in path.read_text().splitlines() if "=" in line)
        if (config.get("avd.name") == "AccessOS_API36" and config.get("port.serial") == "5574"
                and config.get("grpc.port") == "8556"):
            stub = EmulatorControllerStub(grpc.insecure_channel("127.0.0.1:8556"))
            headers = (("authorization", "Bearer " + config["grpc.token"]),)
            state = stub.getMicrophoneState(Empty(), metadata=headers, timeout=3)
            if state.realAudioEnabled:
                raise RuntimeError("Host mic enabled. Use a fresh -QA launch.")
            return stub, headers
    raise RuntimeError("Start AccessOS_API36 with tools/Start.ps1 -QA")


def send(stub, headers, name):
    with wave.open(str(local / (name + ".wav")), "rb") as source:
        assert (source.getframerate(), source.getnchannels(), source.getsampwidth()) == (16000, 1, 2)
        data = bytes(8000) + source.readframes(source.getnframes()) + bytes(9000)
    fmt = pb.AudioFormat(samplingRate=16000, channels=0, format=1)
    stream = (pb.AudioPacket(format=fmt, audio=data[i:i+640]) for i in range(0, len(data), 640))
    stub.injectAudio(stream, metadata=headers, timeout=6)


def timed_packets(duration, prompts):
    # Supply 20 ms frames only during active capture. Avoid overwrite on slow emulators.
    data = bytearray(int(duration * 32000))
    for offset, name in prompts:
        with wave.open(str(local / (name + ".wav")), "rb") as wav:
            assert wav.getparams()[:3] == (1, 2, 16000)
            raw = wav.readframes(wav.getnframes())
            pos = int(offset * 16000) * 2
            assert 0 <= pos <= len(data) - len(raw)
            data[pos:pos + len(raw)] = raw
    fmt = pb.AudioFormat(samplingRate=16000, channels=0, format=1, mode=0)
    import ctypes
    timer = ctypes.windll.winmm
    precise = timer.timeBeginPeriod(1) == 0
    deadline = time.monotonic()
    largest_gap = 0
    previous = deadline
    try:
        for pos in range(0, len(data), 640):
            now = time.monotonic()
            largest_gap = max(largest_gap, now - previous)
            previous = now
            yield pb.AudioPacket(format=fmt, audio=bytes(data[pos:pos+640]))
            deadline = max(deadline + .020, time.monotonic())
            time.sleep(max(0, deadline - time.monotonic()))
    finally:
        if precise:
            timer.timeEndPeriod(1)
    print("Maximum input frame gap (ms)", round(1000 * largest_gap))


def capture(stub, headers, events, duration):
    fmt = pb.AudioFormat(samplingRate=16000, channels=0, format=1)
    try:
        for packet in stub.streamAudio(fmt, metadata=headers, timeout=duration):
            events.append((time.monotonic(), packet.audio))
    except grpc.RpcError as error:
        if error.code() != grpc.StatusCode.DEADLINE_EXCEEDED:
            raise


def screen_text():
    adb("shell", "uiautomator", "dump", "/data/local/tmp/access-check.xml")
    nodes = ET.fromstring(adb("exec-out", "cat", "/data/local/tmp/access-check.xml"))
    return [node.get("text") for node in nodes.iter("node") if node.get("package") == "pl.accessos"]


def check_device(package="pl.accessos"):
    assert adb("emu", "avd", "name").splitlines()[0] == b"AccessOS_API36"
    assert b"1080x2400" in adb("shell", "wm", "size")
    assert adb("shell", "settings", "get", "secure", "accessibility_enabled").strip() == b"0"
    assert adb("shell", "settings", "get", "global", "airplane_mode_on").strip() == b"1"
    assert adb("shell", "settings", "get", "global", "wifi_on").strip() == b"0"
    if package:
        assert b"android.permission.RECORD_AUDIO: granted=true" in adb("shell", "dumpsys", "package", package)
    stub, headers = connect()
    return stub, headers


def run():
    stub, headers = check_device()
    assert "Gotowe" in screen_text(), "Wait for the greeting to finish on the home screen"
    events = []
    worker = threading.Thread(target=capture, args=(stub, headers, events, 20))
    worker.start()
    start = time.monotonic()

    def at(offset):
        time.sleep(max(0, start + offset - time.monotonic()))

    def tap():
        adb("shell", "input", "tap", "540", "1170")

    at(0.3)
    tap()
    at(2.6)  # Cold Vosk initialization on the test PC.
    stub.injectAudio(timed_packets(3, [(0.25, "read")]), metadata=headers, timeout=6)
    at(8.3)
    stop = time.monotonic()
    tap()
    at(11.5)
    before = adb("shell", "date", "+%H:%M").decode().strip()
    tap()
    at(12.4)
    stub.injectAudio(timed_packets(2.48, [(0.25, "time")]), metadata=headers, timeout=6)
    worker.join()
    after = adb("shell", "date", "+%H:%M").decode().strip()
    titles = screen_text()
    with wave.open(str(local / "audio-check.wav"), "wb") as out:
        out.setparams((1, 2, 16000, 0, "NONE", ""))
        for _, packet in events:
            out.writeframesraw(packet)
    assert before in titles or after in titles, "Clock answer missing"
    audible = [t-stop for t, packet in events if packet and max(map(abs, array.array("h", packet))) > 60]
    assert any(-0.4 < t < 0 for t in audible), "No speech during STOP. Check test timing."
    assert not any(0.5 < t < 3 for t in audible), "Audio persisted or resumed after STOP"
    assert any(t > 5 for t in audible), "No audible response to clock command"
    end = max(t for t in audible if t < 3)
    print(f"PASS. Last audible packet relative to ADB STOP: {end:+.3f} s. Listen to .local/audio-check.wav.")


if __name__ == "__main__":
    run()
