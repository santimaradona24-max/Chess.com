"""Join exact existing native boards with the research JVM outside the app."""
from pathlib import Path
import csv
import argparse
import subprocess
import struct
import re

p=argparse.ArgumentParser()
p.add_argument('--prefix',type=Path,required=True)
p.add_argument('--host',type=Path,required=True)
p.add_argument('--bank',type=Path,required=True)
p.add_argument('--phase',type=int,choices=[1,2,3,4],required=True)
a=p.parse_args()
with a.prefix.with_suffix('.csv').open() as f:rows=list(csv.DictReader(f))
raw=a.prefix.with_suffix('.rgb')
out=a.prefix.with_name(a.prefix.name+f'-jvm-{a.phase}.txt')
count=384*345*3
with raw.open('rb') as source,out.open('wb') as report:
    with subprocess.Popen(['java','-cp',str(a.host),'StarterKnightEvidence',str(a.bank)],
                          stdin=subprocess.PIPE,stdout=report) as j:
        for k,row in enumerate(rows):
            pixels=source.read(count)
            if len(pixels)!=count:raise RuntimeError('truncated board frames')
            if row['valid']!='true':
                j.stdin.write(struct.pack('>qdiB',-2,1.,0,1))
                continue
            t=int(row['time_ms'])
            j.stdin.write(struct.pack('>qdiB',t,1.,k%a.phase,1));j.stdin.write(pixels)
        if source.read(1):raise RuntimeError('unexpected extra frames')
        j.stdin.write(struct.pack('>q',-1));j.stdin.close()
        if j.wait():raise RuntimeError('JVM returned nonzero')
visible=0;pairs=0;state=None
index={int(r['time_ms']):r for r in rows}
for line in out.read_text().splitlines():
    m=re.match(r'^FRAME (\d+) (\d+) (-?\d+) (-?\d+)$',line)
    if m:
        state=[int(x) for x in m.groups()];visible+=1
    elif state and line.startswith('CLEAR '):
        pairs+=1
        record=index[state[0]]
        print(state[0],line,"motion",state[2:],"select",record['selection'],"e",record['elixir'])
print('captured',len(rows),'atlas-valid',visible,'clock-cleared pairs',pairs)
