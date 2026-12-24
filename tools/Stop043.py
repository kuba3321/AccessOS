"""On the 5574 QA emulator, measure actual output vs epoch of the panel touch."""
import array, json, re, subprocess, threading, time
from pathlib import Path
import AudioCheck as qa

def sync():
    samples = []
    for _ in range(7):
        a = time.monotonic()
        device = float(qa.adb("shell","date","+%s.%3N"))
        b = time.monotonic()
        samples.append((b-a,device-(a+b)/2))
    return min(samples)

def run():
    stub, headers = qa.check_device(None)
    assert not qa.adb("reverse","--list").strip()
    folder = qa.local / ("stop43-" + str(time.time_ns()))
    folder.mkdir()
    events = []
    worker = threading.Thread(target=qa.capture,args=(stub,headers,events,510),daemon=True)
    worker.start()
    start = sync()
    raw = subprocess.check_output(["adb.exe","-s","emulator-5574","shell","am","instrument","-w","-e",
        "stopMatrix","yes","pl.accessos.qa.test/pl.accessos.PilotChecks"],timeout=490).decode()
    end = sync()
    (folder/"result.txt").write_text(raw,"utf8")
    print(folder, "clock RTT and drift (ms)", round(start[0]*1000),round(end[0]*1000),round(1000*(end[1]-start[1])))
    assert worker.is_alive()
    sounds = [t for t,p in list(events) if p and max(map(abs,array.array("h",p))) > 60]
    data = {}
    for phase,num,stamp in re.findall(r'stop_(\w+)_(\d+)=(\d+)',raw):
        stamp = int(stamp)/1000
        near = [round(1000*(t+start[1]-stamp)) for t in sounds if -.40<t+start[1]-stamp<5.55]
        data[phase+num] = [min(near,default=None),max(near,default=None)]
    (folder/"audio.json").write_text(json.dumps(dict(start=start,end=end,windows=data,events=sounds)))
    print(data)
    if "matrix=PASS" not in raw or "INSTRUMENTATION_CODE: -1" not in raw:
        raise RuntimeError(raw[:1700])
    assert len(data)==40
    assert all(b is None or b<500 for a,b in data.values()), "audio after STOP"
    assert all(b is not None and b<=250 for k,(a,b) in data.items() if k.startswith(("speech","wait"))), "missing or delayed audio"
    qa.check_device(None)
if __name__ == "__main__":
    run()
