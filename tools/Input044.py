"""Isolate emulator transport from recognition on six copies of one synthetic question."""
import re
import subprocess as sp
import time
import wave
import AudioCheck as qa


def run():
    stub, headers = qa.check_device()
    assert not qa.adb("reverse","--list").strip()
    out = qa.local / ("input44-" + str(time.time_ns()))
    out.mkdir()
    with wave.open(str(qa.local / "v-input11.wav"),"rb") as src:
        assert src.getparams()[:3] == (1,2,16000) and src.getnframes()==90160
        src.setpos(19200)
        with wave.open(str(out / "wifi.wav"),"wb") as w:
            w.setparams((1,2,16000,0,"NONE",""))
            w.writeframes(src.readframes(21120))
    print(out,flush=True)
    tested = 0
    with sp.Popen(["adb.exe","-s","emulator-5574","shell","am","instrument","-w","-r","-e",
                   "inputDiagnostics","yes","pl.accessos.test/pl.accessos.PilotChecks"],
                  text=True, stdout=sp.PIPE, creationflags=sp.CREATE_NO_WINDOW) as p:
        for line in p.stdout:
            print(line.strip(),flush=True)
            match = re.search(r"input_ready=(\d+)",line)
            if match:
                index=int(match[1])
                assert index==tested
                if index%2:
                    qa.send(stub,headers,str(out / "wifi"))
                else:
                    stub.injectAudio(qa.timed_packets(2.1,[(.24,str(out / "wifi"))]),
                                     metadata=headers,timeout=6)
                tested+=1
    qa.check_device()
    assert tested==6


if __name__=="__main__":
    run()
