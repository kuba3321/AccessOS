"""One uninterrupted recording per start state. No secrets or network inference."""
from Check041 import *

def record(name,items,pcm):
    guard()
    assert re.fullmatch('[a-zA-Z0-9]+',name)
    assert 'assistant.pair' in sh('run-as pl.accessos ls files') if not pcm else 'assistant.pair' not in sh('run-as pl.accessos ls files')
    assert not sh("settings get secure enabled_accessibility_services")
    base=Path(".local/d4")/name
    proc=sp.Popen([sys.executable,'tools/WalkRecord.py',name,'--explore'],stdout=sp.PIPE)
    assert proc.stdout.readline().strip()==b'READY'
    try:
        cases=json.loads(Path('benchmark/accept041.json').read_text(encoding='utf8'))
        for n in items:
            print("CASE",n,flush=True)
            run(n if pcm else cases[n-1][1],pcm=pcm)
    finally:
        base.with_suffix('.end').touch()
        assert proc.wait(timeout=45)==0

if __name__=='__main__':
    guard()
    if sys.argv[1]=='pcm':
        sh('input keyevent HOME')
        record(sys.argv[2],['phonePower','phoneDisk','time'],True)
    else:
        t=int(sys.argv[1])
        assert t in (1,2,3)
        sh(['input keyevent HOME','am start -a android.settings.SETTINGS','am start -a android.intent.action.MAIN -n com.google.android.contacts/com.android.contacts.activities.PeopleActivity'][t-1])
        time.sleep(1)
        record(sys.argv[2],list(range(1,9))+[16,17,18,20],False)
