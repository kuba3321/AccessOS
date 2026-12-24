"""Navigation QA. ADB prepares the environment and observes. No UI actions inside a task."""
import base64
import hashlib
import json
import os
from pathlib import Path
import subprocess as sp
import sys
import time
import threading
import wave
import grpc
from google.protobuf.empty_pb2 import Empty

root = Path(__file__).resolve().parents[1]
local = root / ".local"
sys.path.insert(0, str(local))
import emulator_controller_pb2 as pb
from emulator_controller_pb2_grpc import EmulatorControllerStub

dest = local / "d4"
frozen = root / "benchmark/navigation04.json"
digest = "c94ce506127409ccd61ddc763111dbe6437f3f39f5908b611baf074f750062a2"
adb = ["adb.exe", "-s", "emulator-5580"]


def run(*args, data=None):
    return sp.check_output(adb + list(args), timeout=12, input=data)


def shell(*args):
    return run("shell", *args).decode("utf8").strip()


def connect():
    folder = Path(os.environ["LOCALAPPDATA"]) / "Temp/avd/running"
    for path in folder.glob("pid*.ini"):
        config = dict(line.split("=", 1) for line in path.read_text().splitlines() if "=" in line)
        if (config.get("avd.name") == "AccessOS_Play_QA" and config.get("port.serial") == "5580"
                and config.get("grpc.port") == "8562"):
            stub = EmulatorControllerStub(grpc.insecure_channel("127.0.0.1:8562"))
            headers = (("authorization", "Bearer " + config["grpc.token"]),)
            if stub.getMicrophoneState(Empty(), metadata=headers, timeout=3).realAudioEnabled:
                raise RuntimeError("Host mic enabled")
            return stub, headers
    raise RuntimeError("Brak Pixel QA")


def trace():
    return run("logcat", "-d", "-s", "AccessLive:I", "AndroidRuntime:E").decode("utf8")


def inject(stub, headers, ready, ended):
    source = local / "daily/20261224-093614-a10e861e/input2.wav"
    with wave.open(str(source), "rb") as wav:
        assert (wav.getframerate(), wav.getnchannels(), wav.getsampwidth()) == (16000, 1, 2)
        data = bytes(12000) + wav.readframes(wav.getnframes()) + bytes(18000)
    fmt = pb.AudioFormat(samplingRate=16000, channels=0, format=1, mode=1)
    def frames():
        while not ready.wait(.02):
            if ended.is_set():
                return
            yield pb.AudioPacket(format=fmt, audio=bytes(640))
        start = time.monotonic()
        for i in range(0, len(data), 640):
            time.sleep(max(0, start + i / 32000 - time.monotonic()))
            yield pb.AudioPacket(format=fmt, audio=data[i:i+640])
    return stub.injectAudio.future(frames(), metadata=headers, timeout=25)


def capture(stub, headers, path, ended):
    fmt = pb.AudioFormat(samplingRate=16000, channels=0, format=1)
    with wave.open(str(path), "wb") as wav:
        wav.setparams((1, 2, 16000, 0, 'NONE', ''))
        try:
            for packet in stub.streamAudio(fmt, metadata=headers, timeout=60):
                if ended.is_set():
                    break
                wav.writeframesraw(packet.audio)
        except grpc.RpcError as e:
            if e.code() != grpc.StatusCode.DEADLINE_EXCEEDED:
                raise


def exercise(item, tag, mode, mic=False):
    stub, headers = connect()
    name = item["id"]
    folder = dest / tag
    folder.mkdir(exist_ok=True)
    if name not in ("back", "return", "prev"):
        shell("am", "force-stop", "pl.accessos.fixture")
        shell("input", "keyevent", "HOME")
        time.sleep(0.8)
    if name == "pcm":
        with wave.open(str(local / "daily/20261224-093614-a10e861e/input2.wav"), "rb") as wav:
            assert (wav.getframerate(), wav.getnchannels(), wav.getsampwidth()) == (16000, 1, 2)
            samples = bytes(8000) + wav.readframes(wav.getnframes()) + bytes(20000)
        # Windows adb shell may treat byte 0x1a as EOF. Verify the entire clip before invocation.
        run("shell", "-T", "run-as pl.accessos sh -c 'umask 077; base64 -d > files/live.pcm'",
            data=base64.b64encode(samples))
        assert shell("run-as", "pl.accessos", "sha256sum", "files/live.pcm").split()[0] == hashlib.sha256(samples).hexdigest()
    elif not mic:
        run("shell", "-T", "run-as pl.accessos sh -c 'umask 077; cat > files/live.transcript'",
            data=item["q"].encode())
    run("logcat", "-c")
    shell("dumpsys", "gfxinfo", "pl.accessos", "reset")
    log = dest / (mode + ".txt")
    offset = log.stat().st_size
    ended = threading.Event()
    record = threading.Thread(target=capture, args=(stub, headers, folder / (name + ".wav"), ended), daemon=True)
    record.start()
    ready = threading.Event()
    injection = inject(stub, headers, ready, ended) if mic else None
    start = time.monotonic()
    shell("input", "keyevent", "KEYCODE_ASSIST")
    sent = False
    saved = set()
    while time.monotonic() - start < 59:
        events = trace()
        if mic and "listening" in events and not sent:
            sent = True
            ready.set()
        for step in ["listening", "activity=Analizuję ekran", "speech"]:
            if step in events and step not in saved:
                saved.add(step)
                (folder / (name + str(len(saved)) + ".png")).write_bytes(run("exec-out", "screencap", "-p"))
        if "closed" in events or "FATAL EXCEPTION" in events:
            break
        time.sleep(.12)
    ended.set()
    record.join(2)
    if injection is not None:
        injection.result(timeout=3)
        assert not stub.getMicrophoneState(Empty(), metadata=headers, timeout=3).realAudioEnabled
    if "closed" not in events:
        raise RuntimeError("session did not close")
    rows = [json.loads(s) for s in log.read_bytes()[offset:].splitlines() if s.startswith(b"{")]
    expected = item["expect"]
    success = "result=true" in events and "played=true" in events
    valid = (success and rows and rows[-1].get("op") == "done" and rows[-1]["id"] == expected)
    if expected == "abort":
        valid = not success and [r.get("op") for r in rows] == ["abort"] and "played=true" in events
    result = dict(name=name, valid=bool(valid), model=mode, mic=mic, decisions=rows, events=events.splitlines())
    (folder / (name + ".json")).write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf8")
    print(name, valid, rows, flush=True)
    time.sleep(.65)
    return bool(valid)


def main():
    if run("emu", "avd", "name").splitlines()[0] != b"AccessOS_Play_QA":
        raise RuntimeError("Wrong AVD")
    if (shell("settings", "get", "global", "airplane_mode_on") != "1" or
            shell("settings", "get", "global", "wifi_on") != "0"):
        raise RuntimeError("AVD online")
    tag, mode, *which = sys.argv[1:]
    file, expected_hash = frozen, digest
    if which == ["fresh"]:
        file, expected_hash = frozen.with_name("navigation04b.json"), "b429f9f113f16ba8b78af9eefb767c05e966d50c7725c255af7ef4b938205f60"
        which = []
    if which == ["holdout"]:
        file, expected_hash = frozen.with_name("navigation04c.json"), "0b354eec78d6a559925c10f55084aa9b02a23bfa352f4b5d3032ba8a2603b830"
        which = []
    if hashlib.sha256(file.read_bytes().replace(b"\r\n", b"\n")).hexdigest() != expected_hash:
        raise RuntimeError("Zmieniono scenariusze")
    if mode not in ("mock", "local", "invalid", "delay") or not tag.isalnum():
        raise ValueError()
    if "localabstract:pl.accessos.nav tcp:18763" not in run("reverse", "--list").decode():
        raise RuntimeError("Wait for READY and pair the local bridge first")
    if shell("run-as", "pl.accessos", "stat", "-c", "%s", "files/assistant.pair") != "64":
        raise RuntimeError("Missing live pairing")
    items = json.loads(file.read_bytes())
    if which in (["voice"], ["pcm"]):
        items = [dict(id=which[0], expect="n18")]
    elif which:
        items = [i for i in items if i["id"] in which]
    if not items:
        raise ValueError()
    results = []
    for i in items:
        if i["id"] in ("back", "return", "prev") and not (results and results[-1]):
            print(i["id"], "BLOCKED: parent message not verified")
            results.append(False)
            continue
        results.append(exercise(i, tag, mode, which == ["voice"]))
    return int(not all(results))


if __name__ == "__main__":
    sys.exit(main())
