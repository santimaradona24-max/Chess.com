"""Aggregate held-fixed survival constraints, not game advice or actual legal cells."""
from pathlib import Path
from collections import defaultdict,Counter
import argparse
import csv
import hashlib
import json

CARDS={0:'Caballero',1:'Arqueras',41:'Esbirros',3:'Flechas',
       7:'Bola de Fuego',2:'Gigante',6:'Mosquetera',5:'Mini P.E.K.K.A.'}

def read(path):
    by=defaultdict(dict);total=Counter()
    with path.open() as stream:
        for r in csv.DictReader(stream,delimiter='\t'):
            threat=r.pop('threat')
            r={k:int(v) for k,v in r.items()}
            p=r['x_relative'],r['row']
            key=threat,r['card']
            assert p not in by[key] and r['paid']+r['rejected']==8
            assert all(0<=r[k]<=r['paid'] for k in ('zero_pre','zero_late','worse_late','cleared_late','own_loss_late'))
            assert r['zero_late']<=r['zero_pre']
            total.update({k:r[k] for k in ('paid','rejected')})
            by[key][p]=r
    assert len(by)==80 and all(len(case)==612 for case in by.values())
    return by,total

def main():
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument('result',type=Path);ap.add_argument('out',type=Path)
    a=ap.parse_args();cases,total=read(a.result)
    scopes=defaultdict(set)
    by=[]
    for (threat,card),cells in cases.items():
        all_paid={p for p,r in cells.items() if r['paid']==8}
        scopes[card].add(tuple(sorted(all_paid)))
        zero_by_both={k for k,r in cells.items() if r['zero_late']==r['cleared_late']==8 and r['min_late_hp_saved']>0}
        fake_win={p for p,r in cells.items() if r['zero_pre']==8 and r['zero_late']<8}
        by.append({'threat':threat,'card':CARDS[card],
            'all_variants_payable':len(all_paid),'cells_no_damage_and_threat_clear_all':len(zero_by_both),
            'short_horizon_optimism_cells':len(fake_win),
            'any_variants_worse':sum(r['worse_late']>0 for r in cells.values()),
            'pool_second_row_target':cells[4,14]})
    with a.result.open('rb') as stream:digest=hashlib.file_digest(stream,'sha256').hexdigest()
    result={'method':'Pinned old offline simulator, no policy or real tile legality. Neither branch puts a red card after the first two injected threats. Each scope fixes the red threat, both lanes, two blue delay and two tower strengths. x is relative to the attacked lane; mirrored for right.',
            'scenarios_card_cell':len(cases)*612,'attempts':dict(total),'tsv_sha256':digest,
            'different_full_paid_masks_by_card':{CARDS[k]:len(v) for k,v in scopes.items()},
            'summaries':by}
    a.out.write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n')
    print(digest,dict(total))
    names=tuple(CARDS.values())
    print('threat order, then cards:',', '.join(names))
    for th in dict.fromkeys(r['threat'] for r in by):
        selected=[r for r in by if r['threat']==th]
        print(th, 'legal',tuple(r['all_variants_payable'] for r in selected),
            'strict',tuple(r['cells_no_damage_and_threat_clear_all'] for r in selected),
            'horizon',tuple(r['short_horizon_optimism_cells'] for r in selected))

if __name__=='__main__':main()
