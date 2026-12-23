"""Exercise the actual Android app through the AVD microphone and speaker."""
import array
from contextlib import contextmanager
import re
import sys
import threading
import time
import wave

import grpc
from AudioCheck import adb, check_device, local, pb, screen_text, send


@contextmanager
def record(name):
    stream = stub.streamAudio(pb.AudioFormat(samplingRate=16000, channels=0, format=1),
                              metadata=headers, timeout=220)
    levels = []
    errors = []

    def collect():
        with wave.open(str(local / (name + ".wav")), "wb") as out:
            out.setparams((1, 2, 16000, 0, "NONE", ""))
            try:
                for packet in stream:
                    now = time.monotonic()
                    data = array.array("h", packet.audio)
                    if data:
                        levels.append((now, max(map(abs, data))))
                        out.writeframesraw(packet.audio)
            except grpc.RpcError as error:
                if error.code() != grpc.StatusCode.CANCELLED:
                    errors.append(error.code())

    worker = threading.Thread(target=collect)
    worker.start()
    try:
        time.sleep(0.25)
        yield levels
    finally:
        stream.cancel()
        worker.join()
    assert not errors, errors
    assert any(p > 60 for _, p in levels), "No audio from emulator"


def tap():
    adb("shell", "input", "tap", "540", "1170")


def say(name, cold=False):
    tap()
    time.sleep(2.4 if cold else 0.9)
    send(stub, headers, name)


def position(screen):
    for text in screen:
        match = re.match(r"Zdanie (\d+) z 20\b", text)
        if match:
            return int(match[1])
    return None


def wait_for(title, index=None, timeout=14):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        screen = screen_text()
        if title in screen and position(screen) == index:
            return screen
    raise AssertionError(f"Expected {title} at {index}. Got {screen}")


def full_mail():
    seen = []
    with record("long-mail") as levels:
        say("mail", cold=True)
        started = time.monotonic()
        while time.monotonic() - started < 190:
            screen = screen_text()
            if "Koniec wiadomości" in screen and "Od nowa" in screen:
                break
            number = position(screen)
            if "Czytam mail" in screen and number and (not seen or number != seen[-1]):
                seen.append(number)
                print("Sentence", number, flush=True)
        else:
            raise AssertionError("Reader did not finish")
        assert seen == list(range(1, 21)), seen
        assert sum(peak > 60 for _, peak in levels) > 500, "Too little audible content"
        print(f"PASS. All 20 positions in order. Elapsed {time.monotonic()-started:.1f} s.")
    print("Check the recorded output in .local/long-mail.wav")


def snapshot(name):
    (local / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))


def pause_at(levels, number):
    screen = wait_for("Czytam mail", number, timeout=23)
    snapshot("mail-reading")
    # Avoid measuring the quiet gap between two sentences.
    deadline = time.monotonic() + 0.6
    while not any(t > time.monotonic() - 0.12 and p > 60 for t, p in levels):
        assert time.monotonic() < deadline, "Expected speech when pressing STOP"
        time.sleep(0.015)
    stop = time.monotonic()
    tap()
    paused = wait_for("Pauza", number)
    assert screen[screen.index("Czytam mail")+1] == paused[paused.index("Pauza")+1], "Different sentence"
    assert not any(t > stop + 0.5 and p > 60 for t, p in levels), "Speech after STOP"
    last = max(t for t, p in levels if p > 60)
    print(f"STOP on sentence {number}. Last audible packet {last-stop:+.3f} s", flush=True)
    return paused


def replay(name):
    with record(name) as levels:
        say("sentence")
        wait_for("Powtarzam", 3)
        wait_for("Pauza", 3)
    # Exclude the two microphone tones and the silence before the reply.
    voice = [t for t, p in levels if t > levels[0][0] + 2.0 and p > 60]
    assert len(voice) > 40
    return voice[-1] - voice[0]


def controls():
    with record("mail-opening") as levels:
        say("mail", cold=True)
        pause_at(levels, 3)
        snapshot("mail-paused")
    with record("mail-clock"):
        before = adb("shell", "date", "+%H:%M").decode().strip()
        say("time")
        time.sleep(5)
        screen = screen_text()
        after = adb("shell", "date", "+%H:%M").decode().strip()
        assert position(screen) == 3 and (before in screen or after in screen), screen
    with record("mail-resumed") as levels:
        say("resume")
        wait_for("Czytam mail", 3)
        pause_at(levels, 4)
    with record("mail-back") as levels:
        say("back")
        pause_at(levels, 3)
    regular = replay("mail-one")
    with record("mail-slower") as levels:
        say("slow")
        paused = pause_at(levels, 3)
        assert any("Wolniej" in item for item in paused)
        snapshot("mail-slow")
    slow = replay("mail-one-slow")
    print(f"Single sentence at normal and slow pace: {regular:.2f} s -> {slow:.2f} s", flush=True)
    assert slow > 1.08 * regular, "Slower voice not confirmed in audio"
    with record("mail-close"):
        say("finish")
        wait_for("Zakończono")
        time.sleep(4)
        say("resume")
        wait_for("Brak wiadomości")
        snapshot("mail-closed")
        # Title also appears at speech start. Capture the full recovery hint.
        time.sleep(5)
    print("PASS. Mail, STOP, clock, resume, back, replay, speed, close, refused resume.")


if __name__ == "__main__":
    stub, headers = check_device()
    wait_for("Gotowe", timeout=22)
    if "--full" in sys.argv:
        full_mail()
    else:
        controls()
