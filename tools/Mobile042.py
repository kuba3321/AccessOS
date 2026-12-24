"""Local Android 36 only. No account, host microphone, external calls or cloud credentials."""
import os
import base64
import hashlib
import subprocess as sp
import threading
import time
import wave
from pathlib import Path
import AudioCheck as qa

root = Path(__file__).resolve().parents[1]
serial = ["adb.exe", "-s", "emulator-5574"]
port = "tcp:18792"
out = root / ".local"


def adb(*args, **kwargs):
    return sp.check_output([*serial, *args], timeout=235, **kwargs)


def run():
    stub, headers = qa.check_device(None)
    if port.encode() in adb("reverse","--list"):
        raise RuntimeError("Port zajęty")
    targets = root / "app/build/outputs/apk"
    for apk in (targets / "mobileQa/app-mobileQa.apk",
                targets / "androidTest/mobileQa/app-mobileQa-androidTest.apk"):
        if b"Success" not in adb("install","-r",str(apk)):
            raise RuntimeError("Instalacja nie powiodła się")
    with wave.open(str(out / "phonePower.wav"),"rb") as wav:
        if wav.getparams()[:3] != (1,2,16000):
            raise RuntimeError("Nieprawidłowa próbka")
        pcm = bytes(9600) + wav.readframes(wav.getnframes())
    with wave.open(str(out / "v-input11.wav"), "rb") as wav:
        assert wav.getparams()[:3] == (1,2,16000) and wav.getnframes()==90160
        wav.setpos(19200)
        wifi = bytes(9600) + wav.readframes(21120)
    env = {k:v for k,v in os.environ.items() if k.upper() in ("PATH","SYSTEMROOT","WINDIR","TEMP","TMP")}
    with sp.Popen(["node.exe", "backend42/stub.mjs", "18792"], stdout=sp.PIPE, env=env, cwd=root,
                  creationflags=sp.CREATE_NO_WINDOW) as node:
        bound = False
        try:
            if node.stdout.readline().strip() != b"QA 127.0.0.1:18792":
                raise RuntimeError("Serwer QA nie odpowiedział")
            adb("reverse",port,port)
            bound = True
            adb("shell","-T","run-as pl.accessos.qa sh -c 'mkdir -p files && base64 -d > files/test042.pcm'",input=base64.b64encode(pcm))
            observed = adb("shell","run-as pl.accessos.qa sha256sum files/test042.pcm").split()[0].decode()
            if observed != hashlib.sha256(pcm).hexdigest():
                raise RuntimeError("PCM damaged in transit")
            adb("shell","-T","run-as pl.accessos.qa sh -c 'base64 -d > files/wifi044.pcm'",input=base64.b64encode(wifi))
            assert adb("shell","run-as pl.accessos.qa sha256sum files/wifi044.pcm").split()[0].decode()==hashlib.sha256(wifi).hexdigest()
            audio = []
            worker = threading.Thread(target=qa.capture,args=(stub,headers,audio,230),daemon=True)
            worker.start()
            began = time.monotonic()
            result = adb("shell","am","instrument","-w","-e","mobile","yes",
                         "pl.accessos.qa.test/pl.accessos.PilotChecks").decode()
            print(result)
            if "plans_v2=PASS" not in result or "wifi_pcm=PASS" not in result or "local_no_http=PASS" not in result or "disconnect=PASS" not in result or "INSTRUMENTATION_CODE: -1" not in result:
                raise RuntimeError("Testy nie przeszły")
            events = list(audio)
            if not events or not any(any(packet) for _, packet in events):
                raise RuntimeError("Brak nagrania z emulatora")
            with wave.open(str(out / f"mobile-{time.time_ns()}.wav"), "wb") as target:
                target.setparams((1,2,16000,0,"NONE",""))
                for at,packet in events:
                    if at >= began:
                        target.writeframesraw(packet)
        finally:
            node.terminate()
            if bound:
                adb("reverse","--remove",port)
                adb("shell","run-as pl.accessos.qa rm -f files/test042.pcm files/wifi044.pcm")


if __name__ == "__main__":
    run()
