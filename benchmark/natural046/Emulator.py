from pathlib import Path
import sys,time,re,subprocess as sp,threading,wave,xml.etree.ElementTree as ET
sys.path.insert(0,"tools")
import AudioCheck as qa
def adb(*args,timeout=12):return sp.check_output(['adb.exe','-s','emulator-5576',*args],timeout=timeout)
def sh(*args):return adb('shell',*args).decode().strip()
assert adb("emu","avd","name").splitlines()[0]==b'AccessOS_Cloud047'
assert 'Accounts: 0' in sh('dumpsys account|grep Accounts:|head -1')
assert not adb('reverse','--list').strip()
for f in (Path(qa.os.environ['LOCALAPPDATA'])/'Temp/avd/running').glob("pid*.ini"):
 c=dict(s.split('=',1) for s in f.read_text().splitlines() if '=' in s)
 if c.get('avd.name')=='AccessOS_Cloud047' and c.get('grpc.port')=='8557':
  stub=qa.EmulatorControllerStub(qa.grpc.insecure_channel("127.0.0.1:8557"))
  headers=(("authorization","Bearer "+c["grpc.token"]),)
  break
assert not stub.getMicrophoneState(qa.Empty(),metadata=headers,timeout=3).realAudioEnabled
def nodes():
 xml=adb("exec-out","uiautomator","dump","/dev/tty")
 t=ET.fromstring(xml[:xml.rindex(b'</hierarchy>')+12])
 return [n.attrib for n in t.iter('node') if n.get('package')=='pl.accessos.pilot']
def tap(x,y):sh('input','tap',str(x),str(y))

import json, array
d=Path("dowody/0.4.6")
if len(sys.argv)!=3 or sys.argv[2]!='--approved-live':
 raise SystemExit('Requires approved provider tests on isolated QA device')
name=sys.argv[1]
def shot(label):
 path=d/(label+".png")
 if not path.exists():path.write_bytes(adb('exec-out','screencap','-p'))
def screenNodes():
 try:return nodes()
 except (ValueError,ET.ParseError,sp.SubprocessError):return []
def state():return [v['text'] for v in screenNodes() if v['text']]
def start():
 assert 'Tu Mila' in state()
 tap(540,1200)
 for _ in range(22):
  screen=screenNodes()
  if any(v['text']=='STOP' for v in screen):
   for v in screen:
    if v['text']=='Mów' and v['enabled']=='true':
     shot('Zgoda')
     l,a,r,b=map(int,re.findall(r'\d+',v['bounds']))
     return (l+r)//2,(a+b)//2
 raise ValueError('disclosure')
scenes={'Barwa':(33,[(1,6),(8.2,10),(12.3,7)]),'Dialog':(69,[(1,5),(12,14),(22,15),(39,16),(50,17)]),
 'Przerwanie':(37,[(1,18),(9,10),(12.3,7),(26,19)]),
 'Kontrola':(22,[(1,6)]),'Powrot':(30,[(1,13),(12,11)]),
 'Awaria':(21,[(1,12)])}
duration,qs=scenes[name]
assert not (d/(name+'.wav')).exists()
xy=start()
audio=[]
base=time.monotonic()
marker=sh("date +%s.%3N")
def stamp():
 return [x for x in sh('logcat -d -v epoch -s AccessLive:I MilaTiming:I').splitlines() if x.strip() and x.split()[0].replace('.','').isdigit() and float(x.split()[0])>=float(marker)]
offset=lambda:round(time.monotonic()-base,3)
threading.Thread(target=qa.capture,args=(stub,headers,audio,duration+29),daemon=True).start()
events=[]
inputs=[]
def add(what):
 events.append((offset(),what))
 print(events[-1],flush=True)
def generator():
 for p in qa.timed_packets(duration,[(at,'natural46/p'+str(i)) for at,i in qs]):
  inputs.append((time.monotonic(),p.audio))
  yield p
def inject():
 try:stub.injectAudio(generator(),metadata=headers,timeout=duration+18)
 except Exception as e:add(type(e).__name__)
try:
 add('open')
 tap(*xy)
 for _ in range(75):
  if any('ready_ms=' in x for x in stamp()):break
  time.sleep(.095)
 else:raise ValueError('no audio')
 add('ready')
 shot("Slucham")
 t=threading.Thread(target=inject,daemon=True);t.start()
 cancelled=False;logged=set()
 if name=='Awaria':
  sh('svc wifi disable');sh("cmd connectivity airplane-mode enable");add("network off")
 while t.is_alive():
  lines=stamp()
  for line in lines:
   if line not in logged:
    add(line.strip());logged.add(line)
    if 'MilaTiming: final' in line:shot('Analiza')
  if any('playback_ms=' in z for z in lines):
   if name=='Kontrola' and not cancelled:
    add('STOP pressed')
    tap(532,1200)
    add('tap sent')
    cancelled=True
   else:shot('Mowa')
  time.sleep(.16)
  if any('AccessLive: closed' in z for z in lines):
   add('home');time.sleep(3);break
finally:
 if name=='Awaria':sh("cmd connectivity airplane-mode disable");sh('svc wifi enable')
 if not any('AccessLive: closed' in z for z in stamp()):tap(537,1190);add('end')
 time.sleep(1)
 for at,i in qs:
  with wave.open('.local/natural46/p'+str(i)+'.wav') as w:ln=w.getnframes()/16000
  n=int(at*50)
  if n<len(inputs):events.append((round(inputs[n][0]-base,3),'p'+str(i)+' duration '+str(round(ln,3))))
 def channel(buffers,output):
  data=bytearray()
  for ts,buf in list(buffers):
   pos=int((ts-base)*16000)*2-(len(buf) if output else 0)
   if pos-len(data)>3200:data.extend(bytes(pos-len(data)))
   data.extend(buf)
  return array.array('h',data)
 a=channel(inputs,False);b=channel(audio,True)
 total=max(len(a),len(b),int(offset()*16000))
 def save(suffix,arr):
  with wave.open(str(d/(name+suffix+'.wav')),'wb') as w:
   w.setparams((1,2,16000,0,'NONE',''));w.writeframes(arr.tobytes())
 save('-wejscie',a);save('-wyjscie',b)
 a.extend([0]*(total-len(a)));b.extend([0]*(total-len(b)))
 save('',array.array('h',(max(-32768,min(32767,(x+y)//2)) for x,y in zip(a,b))))
 (d/(name+'.json')).write_text(json.dumps(events,ensure_ascii=False),'utf8')