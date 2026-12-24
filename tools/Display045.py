"""Temporary large-type and reduced-motion checks on the disposable 5574. Restore all changed values."""
import time, re, struct
from contextlib import ExitStack
from Starts043 import qa, pkg, shell, wait, ui
from Permission043 import click


def run():
    if not __debug__: raise RuntimeError("QA needs verification enabled")
    qa.check_device(pkg)
    assert not qa.adb("reverse","--list").strip()
    assert re.search(rb"Accounts: 0\b",qa.adb("shell","dumpsys","account"))
    assert "versionName=0.4.5" in shell("dumpsys","package",pkg)
    folder=qa.local/("display045-"+str(time.time_ns()))
    folder.mkdir()
    print(folder,flush=True)
    changes=[("system","font_scale","1.6"),("global","animator_duration_scale","0"),
             ("system","accelerometer_rotation","0"),("system","user_rotation","0")]
    def restore(group,key,value):
        if value=="null": shell("settings","delete",group,key)
        else: shell("settings","put",group,key,value)
        if shell("settings","get",group,key)!=value: raise RuntimeError("Restore failed for "+key)
    def capture(name):
        time.sleep(.45)
        assert any(pkg+"/" in s for s in shell("dumpsys","activity","activities").splitlines() if "topResumedActivity=" in s)
        shot = qa.adb("exec-out","screencap","-p")
        w,h=struct.unpack(">II",shot[16:24])
        assert (w>h)==name.startswith("Poziom"),(name,w,h)
        (folder/(name+".png")).write_bytes(shot)
    assert shell("wm","user-rotation")=="free"
    fixed=shell("wm","fixed-to-user-rotation")
    assert fixed in ("enabled","disabled","default")
    with ExitStack() as stack:
        stack.callback(shell,"wm","fixed-to-user-rotation",fixed)
        shell("wm","fixed-to-user-rotation","enabled")
        for group,key,value in changes:
            original=shell("settings","get",group,key)
            stack.callback(restore,group,key,original)
            shell("settings","put",group,key,value)
            assert shell("settings","get",group,key)==value
        stack.callback(shell,"wm","user-rotation","free")
        stack.callback(shell,"am","force-stop",pkg)
        for orientation,name in (("0","Pion"),("1","Poziom")):
            shell("wm","user-rotation","lock",orientation)
            time.sleep(1.3)
            shell("am","start","-S","-W","-n",pkg+"/pl.accessos.MainActivity")
            wait("Uruchom mikrofon bez internetu",22)
            capture(name)
            click(lambda v:v.get("package")==pkg and v.get("content-desc","").startswith("Mów."))
            wait("Słucham lokalnie")
            capture(name+"Live")
            click(lambda v:v.get("package")==pkg and v.get("text")=="STOP")
            wait("Uruchom mikrofon bez internetu")
            print(name,"STOP passed",flush=True)
            if orientation == "0":
                from Preview045 import nodes, scroll_to
                click(lambda v:v.get("package")==pkg and v.get("text")=="Głos Mili")
                wait("Odczytaj głosy i moje wybory")
                scroll_to("Luna",780)
                group=nodes()
                a,b,c=[group[x] for x in ("Luna","Selena","Elara")]
                assert a[2] < b[2] < c[2] and max(abs(b[1]-a[1]),abs(b[1]-c[1]))<5
                assert group["STOP"][0].get("enabled")=="true"
                capture("PionGlosy")
                print("Three full names stacked with STOP visible",flush=True)
            shell("am","force-stop",pkg)
    print("Display values restored")


if __name__=="__main__":
    run()
