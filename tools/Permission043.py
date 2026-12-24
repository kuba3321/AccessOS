"""Exercise Android's own permission dialog. Only for a fresh offline QA pilot on AVD 5574."""
from Starts043 import qa, pkg, shell, wait, ET, time, tap, re
import threading, wave

def click(predicate):
    for attempt in range(3):
        shell("uiautomator","dump","/data/local/tmp/a43.xml")
        nodes=ET.fromstring(qa.adb("exec-out","cat","/data/local/tmp/a43.xml"))
        for v in nodes.iter("node"):
            if v.get("package") in (pkg,"com.android.permissioncontroller") and predicate(v):
                l,t,r,b=map(int,re.findall(r'\d+',v.get("bounds")))
                shell("input","tap",str((l+r)//2),str((t+b)//2))
                return
        time.sleep(.35)
    raise RuntimeError("no matching permission control")

def main():
    stub,headers=qa.check_device(None)
    assert not qa.adb("reverse","--list").strip()
    permission="android.permission.RECORD_AUDIO"
    assert b"android.permission.RECORD_AUDIO: granted=true" not in qa.adb("shell","dumpsys","package",pkg)
    out = qa.local / ("permissions-" + str(time.time_ns()))
    out.mkdir()
    print(out,flush=True)
    for allow in (False,True):
        shell("am","start","-S","-W","-n",pkg+"/pl.accessos.MainActivity")
        time.sleep(7)
        wait("Poproś o dostęp do mikrofonu")
        tap()
        target="permission_allow_foreground_only_button" if allow else "permission_deny_button"
        events=[]
        worker=threading.Thread(target=qa.capture,args=(stub,headers,events,14),daemon=True)
        worker.start()
        click(lambda v:v.get("resource-id","").endswith("/"+target))
        time.sleep(8)
        with wave.open(str(out/("allow.wav" if allow else "deny.wav")),"wb") as w:
            w.setparams((1,2,16000,0,"NONE",""))
            for _,p in list(events): w.writeframesraw(p)
        assert any(any(p) for _,p in events)
        assert "MilaFrontActivity" not in shell("dumpsys","activity","top",pkg)
        assert "running" not in shell("cmd","appops","get",pkg,"RECORD_AUDIO").lower()
        assert ("android.permission.RECORD_AUDIO: granted=true" in shell("dumpsys","package",pkg))==allow
        print("allow" if allow else "deny","no auto start, feedback captured",flush=True)
    wait("Uruchom mikrofon bez internetu")
    tap()
    time.sleep(3)
    assert "MilaFrontActivity" in shell("dumpsys","activity","top",pkg)
    shell("input","keyevent","KEYCODE_SLEEP")
    try:
        time.sleep(1.5)
        assert "MilaFrontActivity" not in shell("dumpsys","activity","top",pkg)
        print("screen off closed Live")
    finally:
        shell("input","keyevent","KEYCODE_WAKEUP")
        shell("wm","dismiss-keyguard")
        shell("am","force-stop",pkg)
if __name__=="__main__":
    main()
