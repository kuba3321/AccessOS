"""Compare QA field and safe terminal events. Human audio review stays separate."""
from pathlib import Path
import re, json, sys

def collect(folder):
    expected=json.loads(Path('benchmark/accept041.json').read_text(encoding='utf8'))
    for t in (1,2,3):
        for name in ('done041r','final041r'):
            path=folder/(name+str(t)+'.log')
            if not path.exists():path=path.with_suffix('.txt')
            groups=re.split(r'(?m)^CASE (\d+)\s*$',path.read_text(encoding='utf8'))
            for q,segment in zip(groups[1::2],groups[2::2]):
                n=int(q)
                kind='system' if n<=8 else 'screen' if n<=14 else 'error'
                field=expected[n-1][0]
                times={}
                for line in segment.splitlines():
                    m=re.search(r'(\d+\.\d+)\s+\d+\s+\d+ I (?:AccessLive|MilaWalk): (.+)',line)
                    if m: times[m[2]]=float(m[1])
                # Count even an interrupted task. Missing observations stay unknown.
                start=times.get('input=lab' if name=='done041r' else 'begin tasks=1')
                def elapsed(*labels):
                    if start is not None:
                        for k in labels:
                            if k in times:return round(1000*(times[k]-start))
                fieldKey=next((k for k in times if 'field=' in k),'')
                verified=fieldKey.split('=')[-1]==field
                if kind=='system':
                    ok=verified and 'result=true' in times and 'played=true' in times and 'closed' in times
                elif kind=='screen':
                    ok=verified and 'played' in times and 'end=success' in times
                elif n in (15,19):
                    code,reason=('UNAVAILABLE','unavailable') if n==15 else ('MULTIPLE','declined')
                    ok=(times.get('refusal='+code,float('inf')) <= times.get('refusal-played',-1)
                        <= times.get('end='+reason,-1) and 'refusal-played' in times and not fieldKey)
                else:ok='result=false' in times and 'played=true' in times and 'closed' in times and not fieldKey
                refusal=next((k for k in times if k.startswith('refusal=')),None)
                yield dict(kind=kind,question=n,trial=t,correct=ok and start is not None,firstMs=elapsed('speech',refusal),
                    endMs=elapsed('played=true','played','refusal-played','end=declined','end=unavailable','closed'),
                    noticeMs=elapsed('waiting'),costMicroUsd=0,critical=bool(fieldKey and not verified))
if __name__=='__main__':
    rows=list(collect(Path(sys.argv[1])))
    print(json.dumps(rows,ensure_ascii=False,indent=2))
