"""One fictional question sent only to a freshly started, offline AVD 5578."""

import os
from pathlib import Path
import subprocess
import sys
import time

import grpc
from google.protobuf.empty_pb2 import Empty


def run(sdk_adb, qa_assets, owner, pcm_path):
    directory = Path(os.environ["LOCALAPPDATA"]) / "Temp" / "avd" / "running"
    files = [p for p in (directory / f"pid_{owner}.ini", directory / f"pid{owner}.ini") if p.is_file()]
    if len(files) != 1:
        raise RuntimeError("Missing owned emulator registration")
    metadata = dict(row.split("=", 1) for row in files[0].read_text().splitlines() if "=" in row)
    if (metadata.get("avd.name"), metadata.get("port.serial"), metadata.get("grpc.port")) != (
        "AccessOS_I100", "5578", "8578"
    ):
        raise RuntimeError("Unexpected emulator registration")
    sys.path.insert(0, qa_assets)
    import emulator_controller_pb2 as pb
    from emulator_controller_pb2_grpc import EmulatorControllerStub

    def adb(*args):
        return subprocess.run([sdk_adb, "-s", "emulator-5578", *args], stdout=subprocess.PIPE,
                              stderr=subprocess.DEVNULL, timeout=4, check=False)

    def isolated():
        return (adb("emu", "avd", "name").stdout.splitlines()[0] == b"AccessOS_I100" and
                adb("shell", "settings", "get", "global", "airplane_mode_on").stdout.strip() == b"1" and
                adb("shell", "settings", "get", "global", "wifi_on").stdout.strip() == b"0" and
                b"Active default network: none" in adb("shell", "dumpsys", "connectivity").stdout)

    pcm = Path(pcm_path).read_bytes()
    if not 16_000 <= len(pcm) <= 144_000 or len(pcm) % 2:
        raise RuntimeError("Unexpected synthetic PCM bounds")
    headers = (("authorization", "Bearer " + metadata["grpc.token"]),)
    with grpc.insecure_channel("127.0.0.1:8578") as channel:
        stub = EmulatorControllerStub(channel)
        if not isolated() or stub.getMicrophoneState(Empty(), metadata=headers, timeout=3).realAudioEnabled:
            raise RuntimeError("Isolation or host microphone check failed")
        Path(pcm_path + ".ready").touch(exist_ok=False)
        print("5578: isolated, host microphone disabled", flush=True)
        deadline = time.monotonic() + 180
        while time.monotonic() < deadline:
            if adb("shell", "run-as", "pl.accessos", "test", "-f", "files/pdf-scan102-mic-ready").returncode == 0:
                break
            time.sleep(.15)
        else:
            raise RuntimeError("Android never signalled local recorder readiness")
        if not isolated() or stub.getMicrophoneState(Empty(), metadata=headers, timeout=3).realAudioEnabled:
            raise RuntimeError("Isolation changed before synthetic input")
        data = bytes(14_400) + pcm + bytes(28_800)
        fmt = pb.AudioFormat(samplingRate=16_000, channels=0, format=1)

        def packets():
            start = time.monotonic()
            for index in range(0, len(data), 640):
                time.sleep(max(0, start + (index // 640) * .020 - time.monotonic()))
                yield pb.AudioPacket(format=fmt, audio=data[index:index + 640])

        stub.injectAudio(packets(), metadata=headers, timeout=10)
        if stub.getMicrophoneState(Empty(), metadata=headers, timeout=3).realAudioEnabled:
            raise RuntimeError("Unexpected host microphone state")
        print("5578: one fictional question injected, host microphone still disabled", flush=True)


if __name__ == "__main__":
    try:
        if len(sys.argv) != 5 or not sys.argv[3].isdigit():
            raise RuntimeError("Expected ADB, QA assets, emulator PID and PCM")
        run(*sys.argv[1:])
    except Exception as error:
        # Don't expose emulator authorization metadata or a connector traceback.
        message = str(error) if isinstance(error, RuntimeError) else type(error).__name__
        print(f"PDF audio input failed: {message}", file=sys.stderr)
        sys.exit(1)
