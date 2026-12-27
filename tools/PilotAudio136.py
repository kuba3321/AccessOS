"""Synthetic turns on the operator-verified AccessOS_I100 overlay.

Run with -I -B and arguments ADB QA_ASSETS EMULATOR_PID INPUT.pcm OUTPUT.wav.
Optionally append SECOND.pcm OFFLINE_PACKAGE. Verify its APK before launch.
Append THIRD.pcm as well to interrupt a playing result and request resumption
on a new recorder. OUTPUT.wav.sent2 and .sent3 confirm emulator delivery only.
The operator verifies the APK, isolated user, exclusive loopback listener and
silent system sounds first. streamAudio is a device mix, not a per-app tap.
Wait for OUTPUT.wav.ready before pressing Mów. OUTPUT.wav.sent marks injection.
Create OUTPUT.wav.stop to finish the capture early. STOP in the app is separate.
"""

from concurrent.futures import ThreadPoolExecutor
import os
from pathlib import Path
import re
import subprocess
import sys
import time
import wave

import grpc
from google.protobuf.empty_pb2 import Empty


class Refused(Exception):
    pass


def require(ok, reason):
    if not ok:
        raise Refused(reason)


def registration(pid):
    root = Path(os.environ["LOCALAPPDATA"]) / "Temp/avd/running"
    files = [p for p in (root / f"pid_{pid}.ini", root / f"pid{pid}.ini") if p.is_file()]
    require(len(files) == 1, "registration")
    values = dict(line.split("=", 1) for line in files[0].read_text().splitlines() if "=" in line)
    require((values.get("avd.name"), values.get("port.serial"), values.get("grpc.port")) ==
            ("AccessOS_I100", "5578", "8578") and values.get("grpc.token"), "identity")
    return (("authorization", "Bearer " + values["grpc.token"]),)


def audio_state(dump, uid, identify=False):
    # Inspect only current recorder/player entries, not historical events.
    records = dump.split("RecordActivityMonitor dump time:", 1)[1].split("Events log:", 1)[0]
    active = [r for r in records.split("riid ")[1:] if "active? true" in r]
    require(not active or len(active) == 1 and
            re.search(r"\bpack:pl\.accessos\.pilot(?![\w.])", active[0]), "foreign recorder")
    recorder = bool(active)
    if identify:
        require(records.count("active? true") == len(active), "unidentified recorder")
    if identify and active:
        match = re.match(r"\s*([1-9]\d*);?\s", active[0])
        require(match and not re.search(r"\bsilenced[:?=]?\s*true\b", active[0], re.I),
                "unknown or silenced recorder")
        recorder = int(match[1])
    players = dump.split("PlaybackActivityMonitor dump time:", 1)[1].split("Events log:", 1)[0]
    require("players:" in players, "unknown playback monitor")
    playing = False
    for line in players.splitlines():
        if "state:started" in line:
            require("AudioPlaybackConfiguration piid:" in line and f"u/pid:{uid}/" in line,
                    "foreign playback")
            playing = True
    return recorder, playing


def capture(stream):
    packets = []
    size = 0
    try:
        for packet in stream:
            size += len(packet.audio)
            require(size <= 65 * 32000 and not len(packet.audio) % 2, "audio bounds")
            packets.append((time.monotonic(), packet.audio))
    except grpc.RpcError as error:
        if error.code() != grpc.StatusCode.CANCELLED:
            raise
    return packets


def read_pcm(source):
    source = Path(source)
    require(source.suffix.lower() == ".pcm" and source.is_file() and source.stat().st_size <= 384000,
            "PCM path")
    pcm = source.read_bytes()
    require(0 < len(pcm) <= 384000 and len(pcm) % 2 == 0 and any(pcm)
            and pcm[:4] not in (b"RIFF", b"fLaC", b"OggS"), "synthetic PCM")
    return pcm


def run(adb, assets, pid, source, output, second=None, target=None, third=None):
    output = Path(output)
    ready, sent, stop, sent2 = (Path(str(output) + suffix) for suffix in (".ready", ".sent", ".stop", ".sent2"))
    require(output.suffix.lower() == ".wav" and output.parent.is_dir()
            and not any(os.path.lexists(p) for p in (ready, sent, stop, output)), "paths")
    pcm = read_pcm(source)
    follow = read_pcm(second) if second is not None else None
    resume = read_pcm(third) if third is not None else None
    sent3 = Path(str(output) + ".sent3")
    dual = follow is not None
    require(dual == (target is not None), "second input and package must be paired")
    if resume is not None:
        require(dual and not os.path.lexists(sent3), "third input requires two turns and fresh output")
    if dual:
        require(not os.path.lexists(sent2) and
                re.fullmatch(r"[a-zA-Z][a-zA-Z0-9_]*(?:\.[a-zA-Z][a-zA-Z0-9_]*)+", target), "target")
    sys.path.insert(0, assets)
    import emulator_controller_pb2 as pb
    from emulator_controller_pb2_grpc import EmulatorControllerStub

    def device(*args):
        return subprocess.run([adb, "-s", "emulator-5578", *args], check=True, timeout=4,
                              stdin=subprocess.DEVNULL, stdout=subprocess.PIPE,
                              stderr=subprocess.DEVNULL).stdout.decode("utf-8", "replace")

    def package_uid(pkg):
        packages = device("shell", "pm", "list", "packages", "-U", "--user", "0", pkg)
        value, = re.findall(r"(?m)^package:" + re.escape(pkg) + r"\s+uid:(\d+)\s*$", packages)
        return value

    require(device("emu", "avd", "name").splitlines()[0] == "AccessOS_I100", "AVD")
    uid = package_uid("pl.accessos.pilot")
    if dual:
        require(package_uid(target) != uid, "shared pilot UID")
        info = device("shell", f"dumpsys package {target} | grep -E 'Package \\[|android.permission.INTERNET'")
        require(f"Package [{target}]" in info and "android.permission.INTERNET" not in info,
                "offline package required")

    def foreground(pkg, expected_pid=None):
        # No UI automation client: attaching it can interrupt the real accessibility service.
        command = "dumpsys activity activities | sed -n '/topResumedActivity=/p'"
        if expected_pid:
            command = "pidof pl.accessos.pilot; " + command
        activity = device("shell", command)
        if expected_pid:
            require(activity.splitlines()[0].strip() == expected_pid, "pilot process changed")
        rows = [line for line in activity.splitlines() if "topResumedActivity=" in line]
        return len(rows) == 1 and f" u0 {pkg}/" in rows[0]

    def clock(value):
        require(re.fullmatch(r"[0-9]{10}\.[0-9]{9}", value), "device clock")
        return int(value.replace(".", ""))

    def result_event(since, expected):
        # Bound the log on the guest. Only these two pilot markers can cross ADB.
        rows = device("shell",
                      f"logcat -b main -d -T {since} --pid={pilot} -v threadtime -v epoch -v usec "
                      "-s MilaAndroid:I | grep -E ' I +MilaAndroid *: resultAudio=(playing|listening)$'; "
                      "date +%s.%N").splitlines()
        now = clock(rows.pop())
        if not rows:
            return False
        event = re.fullmatch(r"\s*([0-9]{10})\.([0-9]{3,9})\s+" + pilot +
                             r"\s+\d+\s+I\s+MilaAndroid\s*: resultAudio=(playing|listening)", rows[-1])
        require(event, "unrecognized pilot marker")
        stamp = int(event[1] + event[2].ljust(9, "0"))
        return event[3] == expected and clock(since) < stamp <= now and now - stamp <= 3_000_000_000

    def state():
        return audio_state(device("shell", "dumpsys", "audio"), uid, dual)

    fmt = pb.AudioFormat(samplingRate=16000, channels=0, format=1)

    def packets(clip, lead=12_800, tail=12_800):
        data = bytes(lead) + clip + bytes(tail)
        start = time.monotonic()
        for i in range(0, len(data), 640):
            time.sleep(max(0, start + i / 32000 - time.monotonic()))
            if stop.exists():
                return
            yield pb.AudioPacket(format=fmt, audio=data[i:i+640])

    headers = registration(pid)
    with grpc.insecure_channel("127.0.0.1:8578") as channel:
        stub = EmulatorControllerStub(channel)

        def guarded():
            require(registration(pid) == headers, "changed emulator")
            require(not stub.getMicrophoneState(Empty(), metadata=headers, timeout=3).realAudioEnabled,
                    "host microphone")

        guarded()
        require(not state()[0], "recorder already active")
        ready.touch(exist_ok=False)
        print("5578 ready", flush=True)
        deadline = time.monotonic() + 120
        while not (first := state()[0]):
            require(not stop.exists() and time.monotonic() < deadline, "recorder wait")
            time.sleep(.10)
        if dual:
            require(foreground("pl.accessos.pilot"), "pilot not foreground")
        pilot = None
        if resume is not None:
            pilot = device("shell", "pidof", "pl.accessos.pilot").strip()
            require(re.fullmatch(r"[1-9][0-9]*", pilot), "pilot process")
        guarded()
        require(not stop.exists() and state()[0] == first, "recorder lost")
        call = stub.injectAudio.future(packets(pcm), metadata=headers, timeout=18)
        try:
            while not call.done():
                require(not stop.exists(), "input stopped")
                recorder, _ = state()
                require(not dual or not recorder or recorder == first, "changed first recorder")
                time.sleep(.10)
            call.result()
        finally:
            call.cancel()
            guarded()
        require(not stop.exists(), "input stopped")
        if resume is not None:
            since = device("shell", "date", "+%s.%N").strip()
            clock(since)
        sent.touch(exist_ok=False)
        print("5578 sent", flush=True)

        # Keep the mix in RAM until attribution checks finish. Include the
        # polling interval on either edge of a verified pilot playback.
        start = time.monotonic()
        windows = []
        seen = {first}
        selected = None
        injection = None
        delivered = False
        resumed = False
        with ThreadPoolExecutor(max_workers=1) as worker:
            stream = stub.streamAudio(fmt, metadata=headers, timeout=70)
            audio = worker.submit(capture, stream)
            previous, playing = start, False
            try:
                while True:
                    require(not audio.done(), "output stream closed")
                    recorder, current = state()
                    now = time.monotonic()
                    require(now - previous < 1, "playback monitor stalled")
                    if playing or current:
                        windows.append((previous, now))
                    if stop.exists() or now - start >= 60:
                        break
                    previous, playing = now, current
                    pending = dual and (not delivered or resume is not None and not resumed)
                    if pending:
                        interrupt = resume is not None and not delivered
                        if injection is not None:
                            # Confirm the target at completion too. The follow-up
                            # has no injected silence tail to outlive its recorder.
                            turn = "third" if delivered else "second"
                            require(recorder == selected and (interrupt or not current) and foreground(target, pilot),
                                    f"{turn} input window lost")
                            if injection.done():
                                injection.result()
                                guarded()
                                require(not stop.exists(), f"{turn} input stopped")
                                injection = None
                                if delivered:
                                    sent3.touch(exist_ok=False)
                                    resumed = True
                                    print("5578 sent3", flush=True)
                                else:
                                    if interrupt:
                                        since = device("shell", "date", "+%s.%N").strip()
                                        clock(since)
                                    sent2.touch(exist_ok=False)
                                    delivered = True
                                    print("5578 sent2", flush=True)
                        elif resume is not None and recorder:
                            # The result recorder can start before its AudioTrack.
                            # Never reuse any earlier recorder for the resume request.
                            candidate = recorder != first if interrupt else recorder not in seen
                            if interrupt:
                                seen.add(recorder)
                            if (candidate and current == interrupt and
                                    result_event(since, "playing" if interrupt else "listening")):
                                require(foreground(target, pilot), "result window lost")
                                guarded()
                                require(state() == (recorder, interrupt) and not stop.exists()
                                        and not audio.done(), "result recorder lost")
                                selected = recorder
                                clip = follow if interrupt else resume
                                injection = stub.injectAudio.future(packets(clip, 1280, 0),
                                                                   metadata=headers, timeout=18)
                        elif resume is None and recorder and recorder not in seen:
                            # MilaConversation re-arms while planning. Do not reuse that
                            # recorder when the front activity gives way to Voice61.
                            seen.add(recorder)
                            if foreground(target):
                                guarded()
                                require(not current and state() == (recorder, False) and
                                        not stop.exists() and not audio.done(), "second recorder lost")
                                selected = recorder
                                # Voice61 waits for a stable view before opening AudioRecord.
                                # Leave just two 20 ms frames before the synthetic utterance.
                                injection = stub.injectAudio.future(packets(follow, 1280, 0),
                                                                   metadata=headers, timeout=18)
                    time.sleep(.02 if dual and (not delivered or resume is not None and not resumed) else .10)
            finally:
                if injection is not None:
                    injection.cancel()
                stream.cancel()
                guarded()
            frames = audio.result()
    require(windows, "no pilot playback")
    # Preserve pauses between replies without retaining unrelated mixed frames.
    reply = b"".join(data if any(a <= at <= b for a, b in windows) else bytes(len(data))
                     for at, data in frames if windows[0][0] <= at <= windows[-1][1])
    require(any(reply), "no pilot output")
    with output.open("xb") as file, wave.open(file, "wb") as wav:
        wav.setparams((1, 2, 16000, 0, "NONE", ""))
        wav.writeframes(reply)
    print(f"5578 WAV samples={len(reply)//2}", flush=True)
    require(not dual or delivered, "second input not completed")
    require(resume is None or resumed, "third input not completed")


if __name__ == "__main__":
    try:
        require(len(sys.argv) in (6, 8, 9) and re.fullmatch(r"[1-9]\d*", sys.argv[3]), "arguments")
        run(*sys.argv[1:])
    except Exception as error:
        # Never print RPC details, device output or emulator credentials.
        reason = str(error) if isinstance(error, Refused) else type(error).__name__
        print(f"5578 stopped: {reason}", file=sys.stderr)
        sys.exit(1)
