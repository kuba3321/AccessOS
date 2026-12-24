"""Record an isolated offline AVD. No UI events, microphone input or logcat."""
import os
from pathlib import Path
import queue
import re
import subprocess as sp
import sys
import threading
import time
import uuid
import wave

import grpc
import imageio_ffmpeg
from google.protobuf.empty_pb2 import Empty

LOCAL = Path(__file__).resolve().parents[1] / ".local"
sys.path.insert(0, str(LOCAL))
import emulator_controller_pb2 as pb
from emulator_controller_pb2_grpc import EmulatorControllerStub

EXPLORE = sys.argv[2:] == ["--explore"]
SERIAL, PORT, AVD = ("5580","8562","AccessOS_Play_QA") if EXPLORE else ("5582","8564","AccessOS_Gmail_QA")
ADB = ["adb.exe", "-s", "emulator-"+SERIAL]
RATE = 16000
LIMIT = 140


def adb(*args, timeout=8):
    return sp.check_output(ADB + list(args), timeout=timeout, stderr=sp.DEVNULL).strip()


def offline():
    if (adb("emu", "avd", "name").splitlines()[0] != AVD.encode() or
            adb("shell", "settings", "get", "global", "airplane_mode_on") != b"1" or
            adb("shell", "settings", "get", "global", "wifi_on") != b"0"):
        raise RuntimeError("Unexpected or online AVD")
    if EXPLORE and not re.search(rb"Accounts: 0\b", adb("shell","dumpsys","account")):
        raise RuntimeError("Expected empty account list")


def connect(channel):
    folder = Path(os.environ["LOCALAPPDATA"]) / "Temp/avd/running"
    for path in folder.glob("pid*.ini"):
        try:
            config = dict(line.split("=", 1) for line in path.read_text().splitlines() if "=" in line)
        except (OSError, UnicodeError):
            continue
        if (config.get("avd.name"), config.get("port.serial"), config.get("grpc.port")) == (AVD, SERIAL, PORT):
            stub = EmulatorControllerStub(channel)
            headers = (("authorization", "Bearer " + config["grpc.token"]),)
            check_mic(stub, headers)
            return stub, headers
    raise RuntimeError("Missing authenticated AVD")


def check_mic(stub, headers):
    if stub.getMicrophoneState(Empty(), metadata=headers, timeout=3).realAudioEnabled:
        raise RuntimeError("Host mic enabled")


def capture(stream, stop, failed, packets):
    try:
        for packet in stream:
            if stop.is_set():
                return
            if packet.audio:
                if len(packet.audio) % 2:
                    raise ValueError()
                packets.append((time.monotonic(), packet.audio))
    except Exception:
        pass
    if not stop.is_set():
        failed.set()


def save_audio(path, packets, start, end):
    # streamAudio may block while the AVD is silent. Preserve such gaps rather
    # than moving the next utterance ahead of the observed screen action.
    length = round((end - start) * RATE)
    written = 0
    received = 0
    with path.open("xb") as file, wave.open(file, "wb") as wav:
        wav.setparams((1, 2, RATE, 0, "NONE", ""))
        for instant, data in packets:
            offset = round((instant - start) * RATE) - len(data) // 2
            if offset < 0:
                data = data[-offset * 2:]
            if not data or written >= length:
                continue
            if offset - written > RATE // 10:
                gap = min(offset, length) - written
                wav.writeframesraw(bytes(gap * 2))
                written += gap
            data = data[:(length - written) * 2]
            wav.writeframesraw(data)
            written += len(data) // 2
            received += len(data)
        if not received:
            raise RuntimeError("No audio packets")
        wav.writeframesraw(bytes(2 * (length - written)))


def owned(pid, remote, interrupt=False):
    # Verify both executable and our unique output argument in the very shell
    # that signals the process. Never use pidof, killall or a device-wide stop.
    action = f"kill -INT {pid}" if interrupt else f"test -s {remote}"
    script = (f'test "$(cat /proc/{pid}/comm)" = screenrecord && '
              f'test "$(tr \'\\000\' \'\\n\' </proc/{pid}/cmdline | tail -n 1)" = {remote} && '
              f'{action} && echo yes')
    try:
        return adb("shell", script, timeout=3) == b"yes"
    except sp.CalledProcessError:
        return False


def record(base, stream):
    ready, end = base.with_suffix(".ready"), base.with_suffix(".end")
    raw, sound = base.with_suffix(".mp4"), base.with_suffix(".wav")
    remote = "/data/local/tmp/accessos-" + uuid.uuid4().hex + ".mp4"
    command = (f'echo $$; exec /system/bin/screenrecord --size 864x1920 '
               f'--bit-rate 9000000 --time-limit {LIMIT} {remote}')
    stop, failed = threading.Event(), threading.Event()
    packets = []
    worker = threading.Thread(target=capture, args=(stream, stop, failed, packets), daemon=True)
    worker.start()
    process = None
    pid = None
    try:
        process = sp.Popen(ADB + ["shell", "-T", command], stdin=sp.DEVNULL,
                           stdout=sp.PIPE, stderr=sp.DEVNULL)
        first = queue.Queue()
        threading.Thread(target=lambda: first.put(process.stdout.readline()), daemon=True).start()
        line = first.get(timeout=8).strip()
        if not re.fullmatch(rb"[1-9][0-9]{1,8}", line):
            raise RuntimeError("Missing screenrecord PID")
        pid = int(line)
        start = time.monotonic()
        while not owned(pid, remote):
            if process.poll() is not None or failed.is_set() or time.monotonic() - start > 10:
                raise RuntimeError("Screen recorder did not start")
            time.sleep(.10)
        if process.poll() is not None or failed.is_set():
            raise RuntimeError("Recorder stopped")
        ready.touch(exist_ok=False)
        print("READY", flush=True)
        while not end.exists() and time.monotonic() - start < LIMIT:
            if failed.is_set():
                raise RuntimeError("Audio stream failed")
            if process.poll() is not None:
                if time.monotonic() - start < LIMIT - 1:
                    raise RuntimeError("Video stopped early")
                break
            time.sleep(.05)
    finally:
        finish = time.monotonic()
        stop.set()
        stream.cancel()
        if process is not None and pid is not None and process.poll() is None:
            owned(pid, remote, interrupt=True)
        worker.join(timeout=3)
    if process.wait(timeout=12) != 0 or worker.is_alive() or failed.is_set():
        raise RuntimeError("Recorder finalization failed")
    offline()
    adb("pull", remote, str(raw), timeout=55)
    if raw.stat().st_size != int(adb("shell", "stat", "-c", "%s", remote)) or raw.stat().st_size < 128:
        raise RuntimeError("Incomplete video")
    adb("shell", "rm", "-f", remote)
    save_audio(sound, packets, start, finish)
    return raw, sound


def main():
    if len(sys.argv) != 2 + int(EXPLORE) or not re.fullmatch(r"[a-zA-Z0-9]+", sys.argv[1]):
        raise ValueError("Expected ASCII alphanumeric name")
    base = LOCAL / "d4" / sys.argv[1]
    final = base.with_name(base.name + "-audio.mp4")
    if base.is_reserved() or any(p.exists() for p in (final, *(base.with_suffix(ext)
            for ext in (".ready", ".end", ".wav", ".mp4")))):
        raise FileExistsError("Use a fresh name")
    offline()
    ffmpeg = imageio_ffmpeg.get_ffmpeg_exe()
    base.parent.mkdir(parents=True, exist_ok=True)
    with grpc.insecure_channel("127.0.0.1:"+PORT) as channel:
        stub, headers = connect(channel)
        fmt = pb.AudioFormat(samplingRate=RATE, channels=0, format=1)
        stream = stub.streamAudio(fmt, metadata=headers, timeout=LIMIT + 25)
        raw, sound = record(base, stream)
        check_mic(stub, headers)
    sp.run([ffmpeg, "-nostdin", "-v", "error", "-n", "-i", str(raw), "-i", str(sound),
            "-map", "0:v:0", "-map", "1:a:0", "-c:v", "copy", "-c:a", "aac",
            "-b:a", "64k", "-movflags", "+faststart", str(final)], check=True, timeout=60)
    print("DONE", raw.name, sound.name, final.name, flush=True)


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        # Never log gRPC errors, headers, process output, device content or credentials.
        print("WalkRecord failed:", type(exc).__name__, file=sys.stderr)
        sys.exit(1)
