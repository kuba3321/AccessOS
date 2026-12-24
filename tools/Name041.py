"""Repeat the filename test across all three starting views after a speech change."""
from Screen041 import batch
from Check041 import guard,sh
if __name__=='__main__':
    for t in (2,1,3):
        guard()
        assert not sh('ls -A /sdcard/Download')
        try:
            batch('Spoken041r'+str(t),t,[10])
        finally:
            guard()
            if sh('if test -f /sdcard/Download/Lato.txt; then cat /sdcard/Download/Lato.txt; fi')=='12345678901234567890123456789012345':
                sh('rm /sdcard/Download/Lato.txt')
            sh('input keyevent HOME')
    from Check041 import run
    print("SYSTEM REGRESSION",flush=True)
    for question in ('Przypomnij, numer której wersji Androida widzi ta komórka.', 'A w kalendarzu co za dzień mi się wyświetla?'):
        run(question)
