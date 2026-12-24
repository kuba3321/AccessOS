"""Offline 5580 only. Synthetic questions, one-shot input, no human microphone."""
import subprocess as sp, json, time, sys, re, wave, base64
from pathlib import Path
import hashlib
import WalkRecord as rec
rec.EXPLORE=True
rec.SERIAL,rec.PORT,rec.AVD="5580","8562","AccessOS_Play_QA"
rec.ADB=["adb.exe","-s","emulator-5580"]
def adb(*args,data=None):
    return sp.check_output(rec.ADB+list(args),input=data,timeout=10).decode().strip()
def sh(*args,data=None):return adb("shell",*args,data=data)
def log():
    return adb("logcat","-d","-t","2000","-v","epoch","-s","AccessLive:I","MilaWalk:I","AndroidRuntime:E")
def guard():
    rec.offline()
    with rec.grpc.insecure_channel("127.0.0.1:8562") as ch:rec.connect(ch)
    assert sh("cmd role get-role-holders android.app.role.ASSISTANT")=="pl.accessos"
def feed(name,raw):
    sh("-T","run-as pl.accessos sh -c 'umask 077; mkdir -p files && base64 -d > files/"+name+"'",data=base64.b64encode(raw))
def run(q,walk=False,pcm=False):
    guard()
    if pcm:
        with wave.open(".local/"+q+".wav") as w:
            assert w.getparams()[:3]==(1,2,16000)
            raw=w.readframes(w.getnframes())
            feed('live.pcm',bytes(8000)+raw+bytes(20000))
    else:feed('walk.once' if walk else 'live.transcript',q.encode())
    before=log().splitlines()
    if walk:sh('am broadcast -a pl.accessos.WALK -n pl.accessos/.WalkStart')
    else:sh('input keyevent KEYCODE_ASSIST')
    deadline=time.monotonic()+65
    while True:
        time.sleep(.2)
        events=[l for l in log().splitlines() if l not in before]
        if any('closed' in l or 'end=' in l or 'FATAL EXCEPTION' in l for l in events): break
        if time.monotonic()>deadline: raise RuntimeError(events[-8:])
    print(*events,sep='\n',flush=True)
    time.sleep(.45)
    return events
if __name__=='__main__':
    assert hashlib.sha256(Path("benchmark/accept041.json").read_bytes()).hexdigest()=="ee8e22f1c3d6cc326af0db5c5c581ff4e0c1ed3d626b8ebc6efbc5a2d95ebc46"
    cases=json.loads(Path('benchmark/accept041.json').read_text(encoding='utf8'))
    for arg in sys.argv[1:]:
        print('CASE',arg,flush=True)
        if arg.isdigit():
            n=int(arg)
            run(cases[n-1][1],9<=n<=15 or n==19)
        else:run(arg,pcm=True)
