from Check041 import *
from Interrupt041 import wait
guard()
sh('input keyevent HOME')
time.sleep(.65)
before=log().splitlines()
feed('walk.once','Czy na liście w Kontaktach coś widać?'.encode())
sh('am broadcast -a pl.accessos.WALK -n pl.accessos/.WalkStart')
wait(before,'begin tasks')
sh('am start -a android.intent.action.ASSIST -n pl.accessos/.AssistantShortcut')
time.sleep(.85)
after=[l for l in log().splitlines() if l not in before]
print(after)
sh('input keyevent BACK')
sh('am broadcast -a pl.accessos.CANCEL_WALK -n pl.accessos/.WalkStart')
assert any('end=cancel' in x for x in after) and any('trusted=false' in x for x in after)
