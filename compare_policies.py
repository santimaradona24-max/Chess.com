import json,sys
from collections import Counter
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path
from match100 import PACKS,battle
def main():
    mode,split=sys.argv[1:3]
    seeds=range(0,10,2) if split=='dev' else range(1,10,2) if split=='holdout' else range(10)
    tasks=[(p,n,s,mode) for p in PACKS for n in seeds for s in (0,1)]
    with ProcessPoolExecutor(max_workers=4) as pool: rows=list(pool.map(battle,tasks,chunksize=2))
    base=json.loads(Path('audit/guard-all.json' if mode.startswith('2fase-') else 'audit/match100.json').read_text())
    old={(x['archetype'],x['seed'],x['side']):x for x in base}
    keys=lambda r:(r['archetype'],r['seed'],r['side'])
    for q in [*PACKS,'Total']:
        sub=[x for x in rows if q=='Total' or x['archetype']==q]
        before=Counter(old[keys(x)]['outcome'] for x in sub)
        after=Counter(x['outcome'] for x in sub)
        print(q,dict(before),dict(after))
    Path(f'audit/{mode}-{split}.json').write_text(json.dumps(rows,ensure_ascii=False,indent=1))
if __name__=='__main__':main()
