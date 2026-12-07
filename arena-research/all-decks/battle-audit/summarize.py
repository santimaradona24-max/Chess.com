"""Aggregate measured outputs only; don't count setup baselines as candidate combats."""
from pathlib import Path
import csv,json,sys
from collections import Counter,defaultdict
def read(path):return [json.loads(l)for l in path.open()]
def group(s):
    good=[r for r in s if r['result']['accepted']]
    return {'candidates':len(s),'played':len(good),'rejected':len(s)-len(good),
            'own_damage_reduced':sum(r['result']['own_damage_avoided_vs_wait']>0 for r in good),
            'extra_enemy_damage':sum(r['result']['extra_damage_to_rival_vs_wait']>0 for r in good),
            'own_damage_increased':sum(r['result']['own_damage_avoided_vs_wait']<0 for r in good)}
def index(r):return r['card'],r['side'],r['scenario'],r['delay'],*r['tile']
def main(p):
    sample=[r for f in sorted(p.glob('batch-[0-9].jsonl')) for r in read(f) if r['scenario']!='vs-balloon']
    sample.extend(r for prefix in ('air','counter') for f in sorted(p.glob(prefix+'-[0-9].jsonl')) for r in read(f))
    assert len(sample)==13420 and len({index(r) for r in sample})==len(sample)
    cannon=read(p/'cannon-fixed.jsonl');assert len(cannon)==2304
    both={index(r):r for r in sample}
    duplicates=0
    for r in cannon:
        key=index(r)
        if key in both:
            duplicates+=1
            assert r==both[key],key
        else:both[key]=r
    assert duplicates==22
    groups=defaultdict(list)
    for r in sample:groups[r['card'],r['scenario']].append(r)
    fields=['card','scenario','candidates','played','rejected','own_damage_reduced',
            'extra_enemy_damage','own_damage_increased']
    with (p/'combat-per-card.csv').open('w',newline='') as f:
        w=csv.DictWriter(f,fields);w.writeheader()
        for (k,s),lst in sorted(groups.items()):w.writerow(dict(card=k,scenario=s,**group(lst)))
    cx={index(r):r for r in cannon}
    diff={}
    for side in (0,1):
        diff[str(side)]=sum(r['side']==side and r['delay']==16 and r['result']['accepted']
            and r['result']['own_loss']!=cx[(r['card'],side,r['scenario'],0,*r['tile'])]['result']['own_loss'] for r in cannon)
    g=json.loads((p/'geometry-final-summary.json').read_text());assert g['rows']==1124352
    trace=json.loads((p/'trace-results.json').read_text())
    aggregate={'geometry':g,'sample_by_scenario':{m:group([r for r in sample if r['scenario']==m]) for m in sorted({r['scenario']for r in sample})},
               'cannon_grid':group(cannon),'cannon_cells_changed_by_16_ticks':diff,'merged_without_duplicates':group(list(both.values())),
               'public_game_trace':trace}
    print(json.dumps(aggregate,indent=2))
if __name__=='__main__':main(Path(sys.argv[1]))
