"""Stop control and real emulator audio packets. Dedicated 5580, never open host mic."""
from Check041 import guard,log,feed,sh,rec
import time,threading,sys,array
from pathlib import Path

def wait(before,token,limit=6):
    deadline=time.monotonic()+limit
    while time.monotonic()<deadline:
        events=[l for l in log().splitlines() if l not in before]
        if any(token in l for l in events):return events
        time.sleep(.035)
    raise RuntimeError(events[-6:])

def check(stage,i):
    guard()
    if stage=='public':
        assert 'assistant.pair' not in sh('run-as pl.accessos ls files')
    elif stage=='navigation':
        sh('input keyevent HOME')
        time.sleep(.5)
        feed('walk.once', 'Sprawdź, czy widać kontakty w Kontaktach.'.encode())
    else:
        feed('live.transcript', 'Ile mam wolnego miejsca w telefonie?'.encode())
    before=log().splitlines()
    if stage=='public':
        sh('am start -a android.intent.action.ASSIST -n pl.accessos/.AssistantShortcut')
        wait(before,'trusted=false')
        time.sleep(.85)
    elif stage=='navigation':
        sh('am broadcast -a pl.accessos.WALK -n pl.accessos/.WalkStart')
        wait(before,'selected=')
    else:
        sh('input keyevent KEYCODE_ASSIST')
        wait(before,'AccessLive: speech' if stage=='speech' else 'AccessLive: task')
        if stage=='speech':time.sleep(.45)
    hit=time.monotonic()
    if stage=='navigation':sh('am broadcast -a pl.accessos.CANCEL_WALK -n pl.accessos/.WalkStart')
    elif stage=='public':sh('input keyevent BACK')
    else:sh('input tap 1120 2780')
    marker='end=cancel' if stage=='navigation' else 'AccessLive: closed'
    events=wait(before,marker,3)
    time.sleep(.55 if i<9 else 3)
    after=[l for l in log().splitlines() if l not in before]
    assert after==events and not any('listening' in l or 'played=' in l for l in events),after
    if stage=='analysis':assert not any('result=' in l for l in events),events
    delay=None
    if stage=='speech':
        loud=[t for t,data in list(packets) if t>hit-.35 and max(map(abs,array.array('h',data)))>150]
        assert loud and min(loud)<hit
        delay=max(0,round((max(loud)-hit)*1000))
    print(stage,i+1,'closed','lastLoudPacketMs',delay,flush=True)

if __name__=='__main__':
    guard()
    with rec.grpc.insecure_channel("127.0.0.1:8562") as ch:
        stub,headers=rec.connect(ch)
        stream=stub.streamAudio(rec.pb.AudioFormat(samplingRate=16000,channels=0,format=1),metadata=headers,timeout=300)
        packets=[]
        stop,failed=threading.Event(),threading.Event()
        th=threading.Thread(target=rec.capture,args=(stream,stop,failed,packets),daemon=True)
        th.start()
        try:
            for stage in sys.argv[1:]:
                assert stage in ('public','speech','analysis','navigation')
                for i in range(10):
                    check(stage,i)
                    assert not failed.is_set()
        finally:
            stop.set()
            stream.cancel()
            th.join(3)
