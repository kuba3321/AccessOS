from Check041 import *
def batch(name,trial,items):
    guard()
    assert "assistant.pair" in sh("run-as pl.accessos ls files")
    assert re.fullmatch('[a-zA-Z0-9]+',name)
    base=Path(".local/d4")/name
    proc=sp.Popen([sys.executable,'tools/WalkRecord.py',name,'--explore'],stdout=sp.PIPE)
    assert proc.stdout.readline().strip()==b'READY'
    try:
        cases=json.loads(Path('benchmark/accept041.json').read_text(encoding='utf8'))
        for n in items:
            guard()
            if n==10:
                assert not sh('ls -A /sdcard/Download')
                sh('printf 12345678901234567890123456789012345 > /sdcard/Download/Lato.txt && touch -t 202612121200 /sdcard/Download/Lato.txt')
            if n==19:
                assert sh('ls -A /sdcard/Download')=='Lato.txt'
                sh('printf 123456 > /sdcard/Download/Zima.txt')
            if n in (10,19): sh('am force-stop com.google.android.documentsui')
            if n in (9,10,11,12,19): package='com.google.android.documentsui'
            elif n in (13,14):package='com.google.android.contacts'
            else:package=None
            if trial==1 or not package:sh('input keyevent HOME')
            elif trial==2:sh('am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n '+package+('/com.android.documentsui.LauncherActivity' if package.endswith('documentsui') else '/com.android.contacts.activities.PeopleActivity'))
            else:sh('am start -a android.settings.SETTINGS')
            time.sleep(.8)
            print("CASE",n,flush=True)
            run(cases[n-1][1],9<=n<=15 or n==19)
    finally:
        base.with_suffix('.end').touch()
        assert proc.wait(timeout=45)==0
if __name__=='__main__':
    guard()
    assert not sh('ls -A /sdcard/Download')
    try:
        t=int(sys.argv[2])
        batch(sys.argv[1]+'Files',t,[9,10,11,12,19])
        batch(sys.argv[1]+'Apps',t,[13,14,15])
    finally:
        guard()
        for f,v in [('Lato','12345678901234567890123456789012345'),('Zima','123456')]:
            path='/sdcard/Download/'+f+'.txt'
            if sh('if test -f '+path+'; then cat '+path+'; fi')==v:sh('rm '+path)
        sh('input keyevent HOME')
