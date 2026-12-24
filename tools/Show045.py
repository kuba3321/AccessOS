"""Capture offline pilot screens from the isolated AVD with its host microphone off."""
from Starts043 import qa, pkg, shell, wait, ui, tap, time
from Permission043 import click
from pathlib import Path
import re, threading, wave


def run():
    if not __debug__: raise RuntimeError("QA needs verification enabled")
    stub,headers = qa.check_device(pkg)
    assert not qa.adb("reverse","--list").strip()
    assert re.search(rb"Accounts: 0\b",qa.adb("shell","dumpsys","account"))
    assert "versionName=0.4.5" in shell("dumpsys","package",pkg)
    folder=qa.local/("show045-"+str(time.time_ns()))
    folder.mkdir()
    print(folder,flush=True)
    def capture(name):
        time.sleep(.45)
        assert any(pkg+"/" in s for s in shell("dumpsys","activity","activities").splitlines() if "topResumedActivity=" in s)
        (folder/(name+".png")).write_bytes(qa.adb("exec-out","screencap","-p"))
        print(name,ui()[:310],flush=True)

    def press(name):
        click(lambda v:v.get("package")==pkg and v.get("text")==name and v.get("clickable")=="true")

    def back():
        shell("input","keyevent","KEYCODE_BACK")
        wait("Uruchom mikrofon bez internetu")
    shell("am","start","-S","-W","-n",pkg+"/pl.accessos.MainActivity")
    try:
        wait("Uruchom mikrofon bez internetu",20)
        capture("Start")
        tap()
        wait("Słucham lokalnie")
        capture("Rozmowa")
        tap()
        wait("Uruchom mikrofon bez internetu")
        press("Sprawdź telefon")
        wait("Czy działa internet?")
        capture("Telefon")
        back()
        press("Głos Mili")
        wait("Odczytaj głosy i moje wybory")
        capture("Glosy")
        packets=[]
        threading.Thread(target=qa.capture,args=(stub,headers,packets,30),daemon=True).start()
        press("Odczytaj głosy i moje wybory")
        time.sleep(2.4)
        click(lambda v:v.get("package")==pkg and v.get("content-desc","").startswith("STOP."))
        time.sleep(1.25)
        assert any(any(p) for _,p in packets)
        with wave.open(str(folder/"Glosy.wav"),"wb") as w:
            w.setparams((1,2,16000,0,"NONE",""))
            for _,p in list(packets): w.writeframesraw(p)
        back()
        press("Ustawienia i połączenie")
        capture("Ustawienia")
        press("Połączenie Mili")
        wait("To wydanie działa lokalnie")
        print("Połączenie Mili: ekran chroniony, bez zrzutu",flush=True)
    finally:
        shell("am","force-stop",pkg)


if __name__=="__main__":
    run()
