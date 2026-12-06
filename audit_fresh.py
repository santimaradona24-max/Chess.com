from concurrent.futures import ProcessPoolExecutor
from collections import Counter
import json,sys
from pathlib import Path
from match100 import battle,PACKS
def main():
    keys=[(p,n,s) for p in PACKS for n in range(10,15) for s in (0,1)]
    variant=sys.argv[1] if len(sys.argv)>1 else '2fase-attack'
    tasks=[(*key,v) for key in keys for v in ('guard',variant)]
    with ProcessPoolExecutor(max_workers=4) as pool:rows=list(pool.map(battle,tasks,chunksize=2))
    base,new=rows[::2],rows[1::2]
    for p in [*PACKS,'Total']:
        print(p,*[dict(Counter(x['outcome'] for x in y if p=='Total' or x['archetype']==p)) for y in (base,new)])
    Path(f'audit/{variant}-fresh.json').write_text(json.dumps({'base':base,'new':new},ensure_ascii=False,indent=1))
if __name__=='__main__':main()
