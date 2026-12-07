"""Construct a reproducible covering design. Nothing here counts as a battle."""
import csv, itertools, json, random, sys
from collections import Counter
def build(names,seed=169):
    rnd=random.Random(seed)
    names=sorted(set(names))
    if len(names)<8:raise ValueError('eight distinct card families required')
    missing=set(itertools.combinations(names,2))
    selected=[];weights=Counter()
    while missing:
        # Sorted population makes the seeded tie breaking OS/order independent.
        start=min(missing, key=lambda p:(weights[p[0]]+weights[p[1]],p))
        pick=list(start)
        rank={c:rnd.random() for c in names}
        while len(pick)<8:
            rest=[c for c in names if c not in pick]
            pick.append(max(rest,key=lambda c:(sum(tuple(sorted((c,v))) in missing for v in pick),
                                            -weights[c],rank[c])))
        row=tuple(sorted(pick))
        missing.difference_update(itertools.combinations(row,2))
        weights.update(row)
        selected.append(row)
    return selected
def main():
    with open(sys.argv[1],newline='') as f:source=list(csv.DictReader(f,delimiter='\t'))
    fam={v['key'] for v in source}
    decks=build(fam)
    assert len(decks)==len(set(decks))
    assert all(len(x)==len(set(x))==8 and set(x)<=fam for x in decks)
    pairs=set(p for d in decks for p in itertools.combinations(d,2))
    want=set(itertools.combinations(sorted(fam),2))
    assert pairs==want
    with open(sys.argv[2],'w',newline='') as f:
        w=csv.writer(f,delimiter='\t')
        w.writerow(('id','cohort','families','status'))
        for i,d in enumerate(decks):w.writerow((f'cover-{i:04d}','generated-cover',','.join(d),'not-simulated'))
    print(json.dumps({'families':len(fam),'pair_requirements':len(want),'constructed_decks':len(decks),'fights_run':0}))
if __name__=='__main__':main()
