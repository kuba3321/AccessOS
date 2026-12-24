"""Two synthetic turns on AOSP 5574. Never use host audio. Check recorded answers by ear."""
import array
import ctypes
import queue
import sys
import threading
import wave
from Starts043 import qa, pkg, time, shell, wait, tap


def stream(pending, ended):
    # Register a virtual input before Android opens AudioRecord. In real-time
    # mode the emulator drops stale frames rather than blocking between turns.
    fmt = qa.pb.AudioFormat(samplingRate=16000,channels=0,format=1,mode=1)
    timer = ctypes.windll.winmm
    precise = timer.timeBeginPeriod(1) == 0
    due = time.perf_counter()
    try:
        while not ended.is_set():
            try:
                data = pending.get_nowait()
            except queue.Empty:
                data = bytes(640)
            yield qa.pb.AudioPacket(format=fmt,audio=data)
            due = max(due + .020,time.perf_counter())
            time.sleep(max(0,due-time.perf_counter()))
    finally:
        if precise:
            timer.timeEndPeriod(1)


def run():
    stub, headers = qa.check_device(pkg)
    assert not qa.adb("reverse","--list").strip()
    assert any("versionName="+x in shell("dumpsys","package",pkg) for x in ("0.4.4","0.4.5"))
    out = qa.local / ("turn44-" + str(time.time_ns()))
    out.mkdir()
    print(out, flush=True)
    with wave.open(str(qa.local / "v-input11.wav"),"rb") as src:
        assert src.getparams()[:3] == (1,2,16000) and src.getnframes()==90160
        src.setpos(19200)
        with wave.open(str(out / "wifi.wav"),"wb") as w:
            w.setparams((1,2,16000,0,"NONE",""))
            w.writeframes(src.readframes(21120))
    events=[]
    realtime = sys.argv[1:] == ["--stream"]
    burst = sys.argv[1:] == ["--burst"]
    if sys.argv[1:] and not (realtime or burst):
        raise ValueError("Unexpected mode")
    pending = queue.Queue()
    ended = threading.Event()
    injection = None
    worker=threading.Thread(target=qa.capture,args=(stub,headers,events,75),daemon=True)
    shell("am","start","-S","-W","-n",pkg+"/pl.accessos.MainActivity")
    try:
        time.sleep(7)
        wait("Uruchom mikrofon bez internetu")
        worker.start()
        if realtime:
            injection = stub.injectAudio.future(stream(pending,ended),metadata=headers,timeout=65)
            time.sleep(.8)
        tap()
        for source in ("wifi","time"):
            wait("Słucham lokalnie",10)
            pos=len(events)
            begin=time.monotonic()
            ref=shell("date","+%H:%M")
            name = str(out / source) if source=="wifi" else source
            if realtime:
                if injection.done():
                    injection.result()
                    raise RuntimeError("Injection ended early")
                with wave.open(str(qa.local / (name+".wav")),"rb") as wav:
                    assert wav.getparams()[:3]==(1,2,16000)
                    while block := wav.readframes(320):
                        pending.put(block.ljust(640,bytes(1)))
            elif burst:
                qa.send(stub, headers, name)
            else:
                # Match the input-only diagnostic. Pace the frames for each
                # capture independently. Do not feed stale silence across turns.
                with wave.open(str(qa.local / (name+".wav")),"rb") as wav:
                    duration = wav.getnframes()/wav.getframerate()
                stub.injectAudio(qa.timed_packets(duration+.78,[(.24,name)]),metadata=headers,timeout=8)
            loud=[]
            while time.monotonic()-begin<9:
                loud=[t for t,p in list(events[pos:]) if p and max(map(abs,array.array("h",p)))>60]
                if loud and time.monotonic()-loud[-1]>.6:
                    break
                time.sleep(.15)
            end=shell("date","+%H:%M")
            print(source, ref, end, len(loud),"audible packets",flush=True)
            assert len(loud)>3, "missing response"
        wait("Słucham lokalnie",10)
        tap()
        wait("Uruchom mikrofon bez internetu")
        print("home after STOP",flush=True)
    finally:
        ended.set()
        issue=None
        if injection:
            try:
                injection.result(timeout=3)
            except Exception as problem:
                issue = problem
            finally:
                injection.cancel()
        with wave.open(str(out / "reply.wav"),"wb") as w:
            w.setparams((1,2,16000,0,"NONE",""))
            for _,p in list(events):
                w.writeframesraw(p)
        shell("am","force-stop",pkg)
        qa.check_device(pkg)
        if issue:
            raise issue


if __name__=="__main__":
    run()
