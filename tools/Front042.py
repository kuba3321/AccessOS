"""Two synthetic questions on the actual device microphone path. No assistant role, no bridge."""
import array
import threading
import sys
import time
import wave
from pathlib import Path
import AudioCheck as qa

out = Path(__file__).resolve().parents[1] / ".local"


def run():
    stub, headers = qa.check_device()
    if qa.adb("reverse", "--list").strip():
        raise RuntimeError("Unexpected host connection")
    pkg = "pl.accessos"
    if b"ABSENT" not in qa.adb("shell","run-as pl.accessos sh -c 'test ! -e shared_prefs/mila42.xml && echo ABSENT || grep -q sealed shared_prefs/mila42.xml || echo ABSENT'"):
        raise RuntimeError("Unexpected profile")
    if sys.argv[1:] == ["--pilot"]:
        apk = out.parent / "app/build/outputs/apk/pilot/app-pilot.apk"
        if b"Success" not in qa.adb("install","-r",str(apk)):
            raise RuntimeError("Pilot install failed")
        stub, headers = qa.check_device()
    elif sys.argv[1:]:
        raise RuntimeError("Unknown argument")
    qa.adb("shell","am","start","-S","-W","-n",pkg+"/.MainActivity")
    events = []
    worker = threading.Thread(target=qa.capture,args=(stub,headers,events,39),daemon=True)
    worker.start()
    start = time.monotonic()

    def screen(name):
        (out / ("front042-"+name+".png")).write_bytes(qa.adb("exec-out","screencap","-p"))

    def at(offset):
        time.sleep(max(0, start+offset-time.monotonic()))

    def tap():
        qa.adb("shell","input","tap","540","1170")

    rpc = None
    try:
        at(10)
        screen("home")
        tap()
        at(13.6)
        screen("live")
        packets = qa.timed_packets(10, [(0.23,"phonePower"), (6.6,"time")])
        rpc = stub.injectAudio.future(packets, metadata=headers,timeout=22)

        at(17.4)
        screen("answer")
        at(20)
        before = qa.adb("shell","date","+%H:%M").decode().strip()


        at(23.3)
        screen("second")
        rpc.result(timeout=5)
        at(26.5)
        if b"MilaFrontActivity" not in qa.adb("shell", "dumpsys", "activity", "top", pkg):
            raise RuntimeError("No active Live window for STOP")
        tap()
        stopped = time.monotonic() - start
        after = qa.adb("shell","date","+%H:%M").decode().strip()
        at(30)
        screen("stop")
        packets = list(events)
        with wave.open(str(out / "front042.wav"),"wb") as target:
            target.setparams((1,2,16000,0,"NONE",""))
            for _, packet in packets:
                target.writeframesraw(packet)
        audible = [t-start for t,p in packets if p and max(map(abs,array.array("h",p))) > 60]
        print("Clock",before,after)
        for a,b in [(0,10),(14,20),(22,28),(29,30)]:
            times = [round(t,3) for t in audible if a<t<b]
            print("Sound",a,b,times[:1],times[-1:])
        if not all(any(a<t<b for t in audible) for a,b in [(0,10),(14,20),(22,28)]):
            raise RuntimeError("Check emulator output")
        foreground = qa.adb("shell","dumpsys","activity","activities").splitlines()
        if not any((b"topResumedActivity" in row or b"mResumedActivity" in row) and
                   b"pl.accessos/.MainActivity" in row for row in foreground):
            raise RuntimeError("STOP did not return to home")
        # Emulator streamAudio stops emitting packets during silence. Require
        # active capture and elapsed wall time, not synthetic silence packets.
        if not worker.is_alive() or time.monotonic() - start - stopped < 2:
            raise RuntimeError("Incomplete observation after STOP")
        print("Home resumed after STOP. Last received audio packet at",round(packets[-1][0]-start,3))
        if any(t>stopped+0.5 for t in audible):
            raise RuntimeError("Sound after STOP")
    finally:
        if rpc is not None:
            rpc.cancel()
        qa.adb("shell","am","force-stop",pkg)
        qa.check_device()


if __name__ == "__main__":
    run()
