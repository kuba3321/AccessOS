"""Only on AccessOS_Flash_QA. Real Android audio, synthetic input, opt-in cloud."""
from pathlib import Path
import json
import os
import queue
import re
import secrets
import subprocess
import sys
import threading
import time
import wave

sys.path.insert(0, str(Path(__file__).resolve().parent))
from GeminiCheck import adb, env, verify, socket
import MailCheck as m
from DialogCheck import nodes
from AudioCheck import local, pb, Empty
from VoiceArchive import finish_bridge, save_daily

contradict = sys.argv[1:] == ["--device-evidence"]
device = contradict or sys.argv[1:] in (["--device"], ["--device-live"], ["--device-notice"])
live = sys.argv[1:] in (["--live"], ["--qwen-live"], ["--device-live"])
qwen_only = device or sys.argv[1:] in (["--qwen"], ["--qwen-live"])
reject_live = sys.argv[1:] == ["--reject-live"]
mode = ("voice-qwen" if qwen_only else "voice") + ("" if live else "-test")
badge = ("Qwen" if live else "Próba Qwen") if qwen_only else ("Qwen + GPT" if live or reject_live else "Próba offline")
events = []
if device:
    mode = "device-qwen" + ("" if live else "-test")
    reject_live = "--device-notice" in sys.argv
    badge = "Qwen" if live or reject_live else "Test AVD"
times = []
daily = os.environ.pop("ACCESSOS_DAILY_ID", "")
if daily:
    assert sys.argv[1:] in (["--device"], ["--device-live"]) and re.fullmatch(r"\d{8}-\d{6}-[a-f0-9]{8}", daily)
    folder = local / "daily" / daily
    plan = json.loads((folder / "plan.json").read_text(encoding="utf-8"))
    assert plan["mode"] == ("online" if live else "offline") and 3 <= len(plan["turns"]) <= 5
    assert not (folder / "report.json").exists()
start = time.monotonic()


def collect(pipe, eof):
    for line in pipe:
        name = line.rstrip()
        elapsed = time.monotonic() - start
        times.append(start + elapsed)
        events.append(name)
        if not name.startswith("judgment "):
            print(f"{elapsed:6.2f} {name}", flush=True)
    eof.set()


def expect(name, count=1, timeout=16):
    end = time.monotonic() + timeout
    while events.count(name) < count:
        if time.monotonic() >= end or any(e in events for e in ("mockError", "session_error", "session_timeout", "session_limit", "session_quiet", "session_evidence", "session_finished") if e != name):
            raise RuntimeError(f"Expected {name} x{count}. Check the event trace.")
        time.sleep(.025)


def wait(title, timeout=48):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        ui = nodes()
        strings = [n["text"] for n in ui if n["text"]]
        if title in strings:
            assert "●  " + badge in strings
            time.sleep(.36)
            return ui
    raise AssertionError(strings)


def tap(ui, prefix):
    button, = [n for n in ui if n["content-desc"].startswith(prefix)]
    assert button["enabled"] == "true"
    a, b, x, y = map(int, re.findall(r"\d+", button["bounds"]))
    adb("shell", "input", "tap", str((a+x)//2), str((b+y)//2))


class ContinuousInput:
    """Keep the QA microphone attached across idle periods and playback."""
    def __init__(self):
        self.samples = queue.Queue()
        self.rpc = None
        self.stop = threading.Event()

    def packets(self):
        fmt = pb.AudioFormat(samplingRate=16000, channels=0, format=1)
        deadline = time.monotonic()
        while not self.stop.is_set():
            try:
                data, ack = self.samples.get_nowait()
            except queue.Empty:
                data, ack = bytes(640), None
            yield pb.AudioPacket(format=fmt, audio=data)
            if ack:
                ack.set()
            now = time.monotonic()
            deadline = max(now, deadline + .020)
            self.stop.wait(deadline - now)

    def play(self, data):
        ack = threading.Event()
        for i in range(0, len(data), 640):
            self.samples.put((data[i:i+640].ljust(640, b"\0"), ack if i+640 >= len(data) else None))
        if self.rpc is None:
            # injectAudio registers its own exclusive microphone. Verify the
            # host setting before registration and again after release.
            assert not m.stub.getMicrophoneState(Empty(), metadata=m.headers, timeout=3).realAudioEnabled
            self.rpc = m.stub.injectAudio.future(self.packets(), metadata=m.headers, timeout=215)
        assert ack.wait(len(data)/32000 + 4) and not self.rpc.done(), "QA microphone stream closed"

    def close(self):
        self.stop.set()
        if self.rpc is not None:
            rpc, self.rpc = self.rpc, None
            try:
                rpc.result(timeout=4)
            finally:
                rpc.cancel()
            assert not m.stub.getMicrophoneState(Empty(), metadata=m.headers, timeout=3).realAudioEnabled
            print("PASS synthetic injection ended, AVD mic OFF", flush=True)


continuous = ContinuousInput()


def speak(number):
    # AVD injection, never a desktop input device. Allow long synthetic utterances.
    path = folder / f"input{number}.wav" if daily else local / f"v-input{number}.wav"
    with wave.open(str(path), "rb") as src:
        assert (src.getframerate(), src.getsampwidth(), src.getnchannels()) == (16000, 2, 1)
        speech = src.readframes(src.getnframes())
        if daily:
            from DailyPlan import compact_pauses
            speech = compact_pauses(speech)
        data = bytes(8000) + speech + bytes(18000)
    if "--quick" in sys.argv or (daily and plan["scenes"][0] in ("d3-wizyta", "d3-anuluj")):
        continuous.play(data)
        print(f"Input {number} | pcm {len(data)/32:.0f} ms | continuous", flush=True)
        if number == (len(plan["turns"]) if daily else 3):
            # injectAudio needs a live consumer to flush its final frames.
            continuous.close()
        return
    assert not m.stub.getMicrophoneState(Empty(), metadata=m.headers, timeout=3).realAudioEnabled
    fmt = pb.AudioFormat(samplingRate=16000, channels=0, format=1)
    began = time.monotonic()
    issued = 0
    gap = 0.0
    def packets():
        nonlocal issued, gap
        last = began
        for i in range(0, len(data), 640):
            # Bound how far ahead of playback gRPC can buffer the synthetic
            # input, without adding a full frame delay to slow deliveries.
            due = began + max(0, issued - 2) * .020
            if due > time.monotonic():
                time.sleep(max(0, due - time.monotonic()))
            now = time.monotonic()
            gap = max(gap, now - last)
            last = now
            issued += 1
            yield pb.AudioPacket(format=fmt, audio=data[i:i+640])
    try:
        m.stub.injectAudio(packets(), metadata=m.headers, timeout=max(15, len(data) / 32000 + 5))
    finally:
        if daily:
            print(f"Input {number} | pcm {len(data)/32:.0f} ms | packets {issued} | "
                  f"rpc {(time.monotonic()-began)*1000:.0f} ms | max gap {gap*1000:.0f} ms", flush=True)


def launch():
    adb("shell", "am", "start", "-S", "-W", "-n", "pl.accessos/.MainActivity")
    return wait("Gotowe", 65 if device else 48)


def settings(ui):
    tap(ui, "Usuń zapisane")
    ui = wait("Gotowe")
    tap(ui, "Długość odpowiedzi. Standardowo")
    ui = wait("Gotowe")
    tap(ui, "Forma zwracania się. Na ty")
    ui = wait("Gotowe")
    for view in (ui, launch()):
        assert {"Krótko", "Na pan"}.issubset({n["text"] for n in view})
    m.snapshot("voice-style")
    tap(view, "Odsłuchaj zapisane")
    ui = wait("Gotowe")
    tap(ui, "Usuń zapisane")
    ui = wait("Gotowe")
    assert {"Standardowo", "Na ty"}.issubset({n["text"] for n in ui})
    assert not events
    print("PASS preferences persisted through restart, spoken review and reset before connection", flush=True)
    return ui


def exercise(ui):
    m.snapshot("voice-home")
    recording = ("qwen-" if qwen_only else "voice-") + ("live" if live else "demo")
    with m.record(recording) as levels:
        tap(ui, "Mów.")
        expect("listening")
        stop = wait("Słucham", 10)
        time.sleep(.7)
        m.snapshot("voice-listen")
        speak(5 if qwen_only else 4 if live else 1)
        if live or qwen_only:
            expect("played", 1, 50)
            level = re.search(rb"level: (\d+)", adb("shell", "dumpsys", "battery"))[1].decode()
            print("AVD battery before question: " + level + "%", flush=True)
            before = len(events)
            speak(2)
            expect("read_battery", events[:before].count("read_battery") + 1, 38)
            if not qwen_only:
                expect("job_running", 1, 15)
                expect("job_idle", 1, 48)
            last = events.index("read_battery", before)
            end = time.monotonic() + 38
            while "played" not in events[last:] and time.monotonic() < end:
                time.sleep(.1)
            assert "played" in events[last:], "Battery response playback not confirmed"
            if qwen_only:
                assert not any(e.startswith(("analysis_", "job_", "sol")) for e in events)
            else:
                assert "analysis_success" in events, "Hybrid routing not confirmed"
        else:
            expect("pcmStart")
            time.sleep(.65)
            m.snapshot("voice-job")
            expect("played")
            # The synthetic Sol provider waits for a second request. Give the
            # pending analysis a chance to announce itself without blocking.
            if "--quick" in sys.argv:
                time.sleep(4.5)
                assert sum(e.startswith("cue_long ") for e in events) == 1
            speak(2)
            expect("pcmBattery")
            time.sleep(.55)
            m.snapshot("voice-battery")
            expect("solDone")
            expect("pcmResult")
            time.sleep(1.65)
            m.snapshot("voice-analysis")
            speak(3)
            expect("interrupted")
            expect("pcmStop")
            expect("played", 3)
            assert "endResult" not in events
            order = ["speech1", "callAsk", "solStart", "pcmStart", "played", "speech2", "callBattery",
                     "read_battery", "pcmBattery", "solDone", "job_ready", "played", "callGet",
                     "pcmResult", "speech3", "interrupted", "pcmStop", "played"]
            last = -1
            for event in order:
                last = events.index(event, last + 1)
            assert events.count("job_running") == 1 and events.count("speech") == 3
        tap(stop, "Stop.")
        expect("session_stop")
        after = time.monotonic()
        ui = wait("Zatrzymano", 8)
        m.snapshot("voice-stopped")
        time.sleep(.55)
        assert sum(peak > 60 for _, peak in levels) > 85
        tail = [peak for t, peak in levels if t > after + .45]
        assert len(tail) > 5 and max(tail) <= 60, "Late audio"
    if qwen_only:
        print("PASS Qwen only | two turns, real AVD battery read, playback and STOP | " + mode, flush=True)
        return
    if live:
        print("Cloud audio captured. Manual factual and pronunciation checks still required.")
        return
    print("PASS synthetic duplex + second turn during Sol + battery read + delayed result + interruption + STOP", flush=True)
    if "--quick" not in sys.argv:
        with m.record("voice-abort") as levels:
            tap(ui, "Mów.")
            expect("listening", 2)
            stop = wait("Słucham", 8)
            time.sleep(.65)
            speak(1)
            expect("pcmStart", 2)
            time.sleep(.65)
            assert any(t > time.monotonic() - .60 and p > 90 for t, p in levels)
            touched = time.monotonic()
            tap(stop, "Stop.")
            expect("session_stop", 2, 4)
            ui = wait("Zatrzymano", 8)
            time.sleep(.75)
            tail = [p for t, p in levels if t > touched + .45]
            assert len(tail) > 5 and max(tail) <= 60
            assert events.count("solDone") == 1 and events.count("endStart") == 1
            print("PASS STOP during playback with pending analysis, silent after 450 ms", flush=True)
    tap(ui, "Mów.")
    count = 2 if "--quick" in sys.argv else 3
    expect("listening", count)
    wait("Słucham", 8)
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    expect("session_stop", count, 5)
    print("PASS background disconnect", flush=True)
    if "--quick" not in sys.argv:
        ui = launch()
        tap(ui, "Mów.")
        expect("listening", count + 1)
        expect("session_quiet", 1, 32)
        wait("Rozłączono", 15)
        print("PASS silence disconnect and spoken notice", flush=True)


def lab_exercise(ui, visit):
    from contextlib import closing, nullcontext
    from ScreenQA import temporary_screen
    tap(ui, "Mów.")
    expect("listening")
    # Provider readiness alone is not proof of an AVD recorder. Wait for
    # actual PCM from Android before attaching the synthetic QA microphone.
    expect("recorder_ready", 1, 10)
    stop = wait("Słucham", 12)
    with (temporary_screen() if visit else nullcontext()), closing(continuous):
        # No UIAutomator dump while the service owns the active test tree.
        time.sleep(.8)
        if visit:
            m.snapshot(f"daily/{daily}/screen")
        interrupted = 3 if visit else 4
        acknowledgements = 0
        for n, item in enumerate(plan["turns"], 1):
            print("Question", n, item["q"], flush=True)
            before = len(events)
            with m.record(f"daily/{daily}/answer{n}") as levels:
                speak(n)
                expect("speech", n, 7)
                expect("processing", n, 9)
                if n == interrupted:
                    if visit:
                        expect("drain", n, 45)
                        time.sleep(4.5)
                        assert "mail_read_ok" in events[before:]
                    else:
                        expect("lab_delay_compare 8500", 1, 15)
                        time.sleep(3.9)
                    assert "played" not in events[before:], "Expected work still pending"
                else:
                    acknowledgements += 1
                    expect("played", acknowledgements, 50)
                    if n == interrupted + 1 and not visit:
                        expect("retired_mail", 1, 12)
                        time.sleep(1.0)
                        assert max((p for t, p in levels if t > time.monotonic() - .6), default=0) <= 60
                        assert events[before:].count("drain") == 1
                    time.sleep(.45)
            assert events[before:].count("processing") == events[before:].count("speech") == 1
            origin = times[events.index("processing", before)]
            first = next((round((t-origin)*1000) for t, p in levels if t >= origin and p > 60), None)
            assert first is not None, "No signal"
            (folder / f"delay{n}.txt").write_text(str(first), encoding="ascii")
            cues = [e for e in events[before:] if e.startswith("cue_")]
            assert len(cues) <= 1
            print("First signal", n, first, "ms", cues, flush=True)
        assert events.count("played") == 4
        assert any('"outcome":"interrupted"' in e for e in events)
        if visit:
            assert "read_screen" in events and "mail_compare_ok" in events and "mail_draft_ok" in events
            assert "mail_deadline_ok" in events
        else:
            assert "mail_search_empty" in events and "retired_mail" in events
        tap(stop, "Stop.")
        expect("session_stop")
    wait("Zatrzymano", 8)


def daily_exercise(ui):
    if live and plan["scenes"][0] in ("d3-wizyta", "d3-anuluj"):
        return lab_exercise(ui, plan["scenes"][0] == "d3-wizyta")
    tap(ui, "Mów.")
    expect("listening")
    stop = wait("Słucham", 12)
    time.sleep(.65)
    for number, item in enumerate(plan["turns"], 1):
        if number > 1:
            # The audio thread may have acknowledged playback before the
            # activity has returned to its listening state. No automatic resend.
            stop = wait("Słucham", 8)
        segment = f"daily/{daily}/answer{number}"
        print("Question", number, item["q"], flush=True)
        before = len(events)
        with m.record(segment) as levels:
            speak(number)
            expect("speech", number, 6)
            expect("played", number, 70)
            time.sleep(.4)
        assert events[before:].count("processing") == 1 and events[before:].count("speech") == 1, "Turn split"
        origin = times[events.index("processing", before)]
        first = next((round((t-origin)*1000) for t, p in levels if t >= origin and p > 60), None)
        assert first is not None, "No AVD output"
        (folder / f"delay{number}.txt").write_text(str(first), encoding="ascii")
    tap(stop, "Stop.")
    expect("session_stop")
    wait("Zatrzymano", 8)


def device_evidence(ui):
    with m.record("device-evidence") as sound:
        tap(ui, "Mów.")
        expect("listening")
        wait("Słucham", 12)
        time.sleep(.65)
        speak(6)
        expect("session_evidence", timeout=22)
        assert "contradiction_injected" in events and "read_battery" in events
        assert "played" not in events and "drain" not in events
        ui = wait("Rozłączono", 24)
        assert any("Nie mogę potwierdzić" in n["text"] for n in ui)
        assert sum(p > 60 for t, p in sound if t > times[events.index("session_evidence")]) > 25
        m.snapshot("device-evidence")
    print("PASS conflicting battery percentage blocked before playback, local spoken warning", flush=True)


def device_exercise(ui):
    from DeviceReport import report
    name = "device-live" if live else "device-offline"
    expected = [
        {"battery", "storage", "network"}, {"volume", "outputs"}, {"storage"}, {"storage"},
        {"device", "memory", "apps"}, {"clock", "wifi", "permissions"},
    ]
    windows, levels, recorded, completed = {}, [], False, False
    try:
        m.snapshot(name + "-home")
        with m.record(name) as levels:
            recorded = True
            tap(ui, "Mów.")
            expect("listening")
            stop = wait("Słucham", 12)
            time.sleep(.65)
            for turn in range(1, 7):
                before = len(events)
                speak(5 + turn)
                expect("played", turn, 66)
                time.sleep(.45)
                assert events[before:].count("processing") == 1
                assert events[before:].count("speech") == 1
                windows[turn] = times[events.index("processing", before)], time.monotonic()
                if turn in (1, 2, 4):
                    m.snapshot(name + "-" + str(turn))
            tap(stop, "Stop.")
            expect("session_stop")
            stopped = time.monotonic()
            wait("Zatrzymano", 8)
            time.sleep(.55)
            tail = [p for t, p in levels if t > stopped + .45]
            assert len(tail) > 5 and max(tail) <= 60, "Late audio"
            completed = True
    finally:
        verified = report(local, name, live, events, windows, levels, recorded, completed, expected)
    assert not any(e.startswith(("analysis_", "job_", "sol")) for e in events)
    assert verified, "A reading, plan, meter or playback check failed. Review " + name + ".json"
    print("PASS " + mode + " | six audio turns, readings, two size checks, playback and STOP", flush=True)


def notice_check():
    # Pair a LIVE client with a practice-only server. It must reject the
    # mismatch before opening a provider, even after the notice completes.
    adb("shell", "am", "start", "-S", "-W", "-n", "pl.accessos/.MainActivity")
    deadline = time.monotonic() + 15
    while True:
        ui = nodes()
        if any("Qwen w Singapurze" in n["text"] for n in ui):
            break
        assert time.monotonic() < deadline
    m.snapshot("voice-cloud-notice")
    tap(ui, "Stop.")
    ui = wait("Zatrzymano")
    assert not events
    with m.record("voice-cloud-notice") as sound:
        tap(ui, "Mów.")
        ui = wait("Gotowe", 65)
    assert sum(peak > 60 for _, peak in sound) > 180 and not events
    print("PASS interrupted live disclosure replayed in full before any connection", flush=True)
    with m.record("voice-disconnect") as sound:
        tap(ui, "Mów.")
        ui = wait("Rozłączono", 20)
    assert events == ["ready"] and sum(peak > 60 for _, peak in sound) > 15
    assert any("Mikrofon wyłączony" in n["text"] for n in ui)
    m.snapshot("voice-disconnect")
    print("PASS mismatched mode refused before provider or microphone, no fallback", flush=True)


def run():
    scope = "QWEN_SG_DEVICE_SYNTHETIC_ONCE" if device else "QWEN_SG_SYNTHETIC_ONCE" if qwen_only else "QWEN_SG_SOL_SYNTHETIC_ONCE"
    assert not live or os.environ.get("ACCESSOS_CONFIRM") == scope
    m.stub, m.headers = verify()
    m.adb = adb
    if adb("shell", "settings", "get", "secure", "accessibility_enabled").strip() != b"0":
        raise RuntimeError("QA services changed")
    print("AccessOS_Flash_QA | real mic OFF | airplane mode | Wi-Fi OFF | " + mode, flush=True)
    child = dict(env)
    if live:
        keys = ["ACCESSOS_CONFIRM", "DASHSCOPE_API_KEY"]
        if not qwen_only:
            keys.append("OPENAI_API_KEY")
        for key in keys:
            child[key] = os.environ.pop(key)
    paired = redirected = False
    app = "pl.accessos"
    def microphone_granted():
        return b"android.permission.RECORD_AUDIO: granted=true" in adb("shell", "dumpsys", "package", app)
    grant = not microphone_granted()
    command = ["node", "tools/VoiceRun.mjs", mode] + (["--contradict"] if contradict else [])
    if daily:
        command.extend(["--daily", daily])
    with subprocess.Popen(command, env=child, stdin=subprocess.PIPE,
                          stdout=subprocess.PIPE, text=True, encoding="utf-8") as bridge:
        child.clear()
        worker, eof = None, threading.Event()
        try:
            token = secrets.token_hex(32)
            bridge.stdin.write(token + "\n")
            bridge.stdin.flush()
            port = int(bridge.stdout.readline())
            reader = threading.Thread(target=collect, args=(bridge.stdout, eof), daemon=True)
            reader.start()
            worker = reader
            adb("reverse", "--no-rebind", socket, "tcp:" + str(port))
            redirected = True
            adb("shell", "-T", "run-as pl.accessos sh -c 'umask 077; mkdir -p files && set -C && cat > files/accessos.pair'",
                data=((("device-qwen" if device else "voice") if reject_live else mode) + "\n" + token + "\n").encode())
            paired = True
            if grant:
                adb("shell", "pm", "grant", app, "android.permission.RECORD_AUDIO")
            adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
            adb("shell", "wm", "dismiss-keyguard")
            if reject_live:
                notice_check()
                return
            with m.record("voice-notice") as sound:
                ui = launch()
            assert sum(peak > 60 for _, peak in sound) > 90 and not events
            if not live and not qwen_only and "--quick" not in sys.argv:
                ui = settings(ui)
            if daily:
                daily_exercise(ui)
            elif contradict:
                device_evidence(ui)
            elif device:
                device_exercise(ui)
            else:
                exercise(ui)
        finally:
            try:
                if paired:
                    adb("shell", "am", "force-stop", app)
                    adb("shell", "run-as", app, "rm", "-f", "files/accessos.pair")
                    if grant:
                        adb("shell", "pm", "revoke", app, "android.permission.RECORD_AUDIO")
                        # The emulator can be shut down as soon as the worker exits.
                        # Leave time for Android to persist its runtime permissions.
                        time.sleep(3)
                        assert not microphone_granted()
                        print("PASS temporary microphone permission revoked", flush=True)
            finally:
                try:
                    if redirected:
                        adb("reverse", "--remove", socket)
                finally:
                    try:
                        continuous.close()
                    finally:
                        finish_bridge(bridge, worker, eof)
    verify()


if __name__ == "__main__":
    if not __debug__ or sys.argv[1:] not in ([], ["--live"], ["--quick"], ["--reject-live"], ["--qwen"], ["--qwen-live"],
                                           ["--device"], ["--device-live"], ["--device-notice"], ["--device-evidence"]):
        raise RuntimeError("Use the approved QA launcher")
    if daily:
        completed = False
        try:
            run()
            completed = True
        finally:
            save_daily(folder, plan, tuple(events), completed)
    else:
        run()
