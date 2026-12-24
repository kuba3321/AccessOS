"""Only the offline pilot on the isolated 5574. Read UI, no private content or cloud configuration."""
import json, time, re, xml.etree.ElementTree as ET
import AudioCheck as qa

pkg = "pl.accessos.pilot"
def shell(*args):
    return qa.adb("shell", *args).decode("utf8").strip()

def ui():
    shell("uiautomator", "dump", "/data/local/tmp/a43.xml")
    nodes = ET.fromstring(qa.adb("exec-out","cat","/data/local/tmp/a43.xml"))
    return " ".join((v.get("text","")+" "+v.get("content-desc","")) for v in nodes.iter("node") if v.get("package")==pkg)

def wait(label,timeout=12):
    until = time.monotonic()+timeout
    while time.monotonic()<until:
        if label in ui(): return
    raise RuntimeError("Missing state: "+label)

def tap():
    shell("input","tap","540","1170")

def main():
    qa.check_device(pkg)
    assert not qa.adb("reverse","--list").strip()
    log = qa.local / ("starts-"+str(time.time_ns())+".jsonl")
    print(log, flush=True)
    for i in range(10):
        for mode in ("cold","warm"):
            t=time.monotonic()
            row = dict(index=i,mode=mode)
            try:
                if mode=="cold":
                    status=shell("am","start","-S","-W","-n",pkg+"/pl.accessos.MainActivity")
                    assert "Status: ok" in status
                    row["activity_ms"]=int(status.split("TotalTime: ")[1].split()[0])
                    time.sleep(6)
                wait("Uruchom mikrofon bez internetu")
                time.sleep(.36)
                start=time.monotonic()
                tap()
                pid=shell("pidof",pkg)
                until=start+12
                while time.monotonic()<until:
                    lines=shell("logcat","--pid="+pid,"-d","-s","AccessLive:I")
                    marks=re.findall(r"ready_ms=(\d+)",lines)
                    if len(marks)>int(mode=="warm"):
                        row["ready_ms"]=int(marks[-1])
                        break
                    time.sleep(.15)
                else: raise RuntimeError("no microphone ready")
                if "MilaFrontActivity" not in shell("dumpsys","activity","top",pkg):
                    raise RuntimeError("no Live window")
                row["ui_observed_ms"]=int(1000*(time.monotonic()-start))
                tap()
                until = time.monotonic()+3
                while time.monotonic() < until:
                    resumed = [l for l in shell("dumpsys","activity","activities").splitlines() if "topResumedActivity=" in l]
                    closed = shell("logcat","--pid="+pid,"-d","-s","AccessLive:I").count("AccessLive: closed")
                    if any(pkg+"/pl.accessos.MainActivity" in l for l in resumed) and closed>int(mode=="warm"):
                        break
                    time.sleep(.12)
                else: raise RuntimeError("STOP did not release Live or resume home")
                row["home"]=True
            finally:
                row["elapsed"]=round(time.monotonic()-t,2)
                print(row,flush=True)
                with log.open("a") as f: f.write(json.dumps(row)+"\n")
    shell("am","force-stop",pkg)
    qa.check_device(pkg)
if __name__=="__main__":
    main()
