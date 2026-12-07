"""Count only completed unique trial rows and hash the raw evidence in each shard."""
import json, pathlib, sys, hashlib
from collections import Counter, defaultdict
p=pathlib.Path(sys.argv[1])
k=sys.argv[2]
exp=int(sys.argv[3])
prefix='part-' if k=='opening' else ''
seen=set();summary=Counter();hold=defaultdict(Counter);files=[]
for part in range(6):
    raw=p/f'{prefix}{part}.jsonl'
    declared=json.loads((p/f'{prefix}{part}.summary.json').read_text())
    calc=Counter(); h=hashlib.sha256()
    with raw.open('rb') as fp:
        for b in fp:
            h.update(b); d=json.loads(b); r=d['result']; a=tuple(d['tile'])
            case=(d['card'],d['side'],d['scenario'],d['delay'],*a)
            if case in seen:raise ValueError(f'duplicate {case}')
            seen.add(case)
            c=hold[d['card']];c['candidates']+=1
            calc['candidates']+=1
            bucket='played' if r['accepted'] else 'rejected'
            calc[bucket]+=1;c[bucket]+=1
            if r['accepted']:
                if r['own_damage_avoided_vs_wait']>0:c['own_damage_reduced']+=1;calc['own_damage_reduced']+=1
                if r['extra_damage_to_rival_vs_wait']>0:c['extra_enemy_damage']+=1;calc['extra_enemy_damage']+=1
                if r['own_damage_avoided_vs_wait']<0:c['own_damage_increased']+=1;calc['own_damage_increased']+=1
    if calc['played']!=declared.get('played',0) or calc['rejected']!=declared.get('rejected',0):raise ValueError('wrong shard tally')
    summary.update(calc)
    files.append({'name':raw.name,'sha256':h.hexdigest(),'cases':calc['candidates']})
if len(seen)!=exp or len(hold)!=122:raise ValueError(f'missing cases {len(seen)}/{exp}, cards {len(hold)}/122')
if any(s['candidates']!=1152 for s in hold.values()):raise ValueError('incomplete per-card grid')
print(json.dumps({'cases':dict(summary),'cards':len(hold),'shards':files,'per_card':dict(sorted(hold.items()))},indent=2))
