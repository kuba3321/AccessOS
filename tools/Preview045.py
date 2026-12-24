"""Verify the bundled private pilot's 15 offline playback starts and undo on an empty test profile."""
from Starts043 import qa, pkg, shell, wait, ET, time, re
from threading import Thread
import array, json, wave, hashlib
from pathlib import Path
from Voices045 import verify

groups = ["Luna Selena Elara", "Diana Kalisto Hekate", "Lira Wega Astra", "Leda Miranda Rea", "Talasa Dione Asteria"]

def nodes():
    shell("uiautomator","dump","/data/local/tmp/a43.xml")
    tree=ET.fromstring(qa.adb("exec-out","cat","/data/local/tmp/a43.xml"))
    result={}
    for v in tree.iter("node"):
        if v.get("package")==pkg and v.get("clickable")=="true":
            x,y,r,b=map(int,re.findall(r"\d+",v.get("bounds")))
            result[v.get("text")] = (v, (x+r)//2, (y+b)//2, b-y)
    return result


def tap(ctrl):
    v,x,y,height=ctrl
    assert v.get("enabled")=="true" and height>0
    shell("input","tap",str(x),str(y))


def scroll_to(name,margin=0):
    for _ in range(10):
        d=nodes()
        if name in d and d[name][3]>=106 and d[name][2] < 2210-margin:
            return d
        shell("input","swipe","485","1775","485","1230","390")
        time.sleep(.45)
    raise RuntimeError("Not in viewport: "+name)


def main():
    if not __debug__: raise RuntimeError("QA needs verification enabled")
    apk = Path("wydania/AccessOS-0.4.5-pilot.apk")
    verify(apk)
    stub,headers=qa.check_device(pkg)
    assert not qa.adb("reverse","--list").strip()
    assert re.search(rb"Accounts: 0\b",qa.adb("shell","dumpsys","account"))
    assert "versionName=0.4.5" in shell("dumpsys","package",pkg)
    with apk.open("rb") as file:
        expected = hashlib.file_digest(file,"sha256").hexdigest()
    assert shell("sha256sum",shell("pm","path",pkg).removeprefix("package:")).split()[0]==expected
    assert "Physical size: 1080x2400" in shell("wm","size")
    folder=qa.local/("previews045-"+str(time.time_ns()))
    folder.mkdir()
    print(folder,flush=True)
    records=[]
    audio=[]
    def open_list():
        shell("am","start","-S","-W","-n",pkg+"/pl.accessos.MainActivity")
        wait("Uruchom mikrofon bez internetu",22)
        tap(nodes()["Głos Mili"])
        wait("Odczytaj głosy i moje wybory")
    def shot(name):
        assert any(pkg+"/" in s for s in shell("dumpsys","activity","activities").splitlines() if "topResumedActivity=" in s)
        (folder/(name+".png")).write_bytes(qa.adb("exec-out","screencap","-p"))
    try:
        open_list()
        shot("Glosy")
        d=scroll_to("Luna",420)
        if any(s.startswith("Cofnij") for s in d): raise RuntimeError("Existing preference. Use a clean AVD.")
        Thread(target=qa.capture,args=(stub,headers,audio,330),daemon=True).start()
        for group in groups:
            for name in group.split():
                d=scroll_to(name,255)
                assert d[name][0].get("content-desc","").startswith("Posłuchaj. "+name)
                begin=time.monotonic()
                tap(d[name])
                time.sleep(2.1)
                d=nodes()
                assert d[name][0].get("selected")=="true",name
                assert d["Zapamiętaj głos "+name][0].get("enabled")=="true",name
                stop=time.monotonic()
                tap(d["STOP"])
                time.sleep(.53)
                signal=[t for t,b in list(audio) if t>=begin and b and max(map(abs,array.array("h",b)))>120]
                assert signal and signal[-1]>begin+1.6 and -.4 < signal[-1]-stop < .38,name
                assert time.monotonic() - stop >= .5 and any(t>stop+.48 for t,_ in audio),name
                records.append(dict(name=name,afterStopMs=round(1000*(signal[-1]-stop))))
                print(name,"OK",flush=True)
                if name=="Luna":
                    shot("Luna")
                    tap(d["Zapamiętaj głos Luna"])
                    wait("Zapamiętano głos Luna")
                    d=nodes()
                    tap(d["Selena"])
                    tap(d["STOP"])
                    d=nodes()
                    assert d["Cofnij wybór głosu Luna"][0].get("enabled")=="true"
                    open_list()
                    d=scroll_to("Luna",410)
                    assert d["Luna"][0].get("content-desc","").endswith("Zapamiętana")
                    shot("Zapamietano")
                    tap(d["Cofnij wybór głosu Luna"])
                    time.sleep(.6)
                    assert not nodes()["Luna"][0].get("content-desc","").endswith("Zapamiętana")
                    print("STOP, restart, undo OK",flush=True)
        assert len(records)==15
        open_list()
        assert "Zapamiętana" not in scroll_to("Luna",420)["Luna"][0].get("content-desc","")
        print("Undo survives restart",flush=True)
    finally:
        shell("am","force-stop",pkg)
        (folder/"records.json").write_text(json.dumps(records,ensure_ascii=False,indent=2),"utf8")
        with wave.open(str(folder/"output.wav"),"wb") as w:
            w.setparams((1,2,16000,0,"NONE",""))
            for _,p in list(audio): w.writeframesraw(p)
        qa.check_device(pkg)


if __name__=="__main__":
    main()
