"""Merge completed research-only sweep shards; reject missing, partial, or duplicate actors."""
import argparse, csv, re
from collections import Counter
from pathlib import Path

def read_catalog(path):
    with path.open(newline='') as file:
        rows=list(csv.DictReader(file, delimiter='\t'))
    assert rows and 'sim_id' in rows[0] and 'spell' in rows[0], 'unknown catalog'
    return rows

def merge(folder, entries, expected_shards):
    expected={int(c['sim_id']):c for c in entries if c['spell']=='0'}
    spells=len(entries)-len(expected)
    data={}
    trials=seen_unpressured=0
    for shard in range(expected_shards):
        path=folder/f'{shard}.log'
        raw=path.read_text()
        header,sep,summary=raw.rpartition('jitter=')
        if not sep: raise ValueError(f'incomplete shard {shard}')
        counts=re.fullmatch(r'\+/-1 orthogonal tile,\+/-2 ticks; verified_paid_trials=(\d+) no_mutation=true roster_nonspell=(\d+) no_pressure=(\d+) spells_out_of_scope=(\d+) shard=(\d+)/(\d+)\s*',summary)
        if not counts: raise ValueError(f'unrecognized footer in {shard}')
        n,srows,no,ns,si,st=map(int,counts.groups())
        assert (si,st,ns)==(shard,expected_shards,spells), f'incompatible shard {shard}'
        blocks=list(re.finditer(r'^enemy_id=(\d+) form=(\S+) name=(.*?) (control_no_tower_damage|cases=\d+ pressure=\d+ baseline=\d+:\d+ illegal_checks=\d+)$',header,re.M))
        assert len(blocks)==srows, f'wrong row count in {shard}'
        reached=nshard=0
        for k,m in enumerate(blocks):
            actor=int(m[1]); form,name=m[2],m[3]
            assert actor in expected and actor not in data and actor%expected_shards==shard
            assert (expected[actor]['form'],expected[actor]['name'])==(form,name)
            tail=header[m.end():(blocks[k+1].start() if k+1<len(blocks) else len(header))].strip()
            if m[4]=='control_no_tower_damage':
                assert not tail
                reached+=1
                data[actor]=(form,name,'no_pressure',-1,0)
            else:
                pattern=r'^card=(\d+) cost=(\d+) cell=(\d+),(\d+) delay=(\d+) worstBP=(-?\d+) minSaved=(-?\d+) harm=(\d+) zeroDmg=(\d+)$'
                scoped=tail.splitlines()
                each=[re.fullmatch(pattern,field.strip()) for field in scoped[:-1]]
                assert len(each)==8 and all(each)
                assert {int(e[1]) for e in each}=={0,1,41,3,7,2,6,5}, actor
                terminal=re.fullmatch(r'robust_pick=(-?\d+)',scoped[-1].strip())
                assert terminal
                pick=int(terminal[1])
                assert pick==-1 or any(int(e[1])==pick and int(e[6])>0 and int(e[8])==0 for e in each)
                assert pick!=-1 or not any(int(e[6])>0 and int(e[8])==0 for e in each)
                # Four modeled states * 3 start times * 8 defenders * 612 cells, minus rejected placements.
                # The near-clock state is already locked for each actor before enumerating cells.
                illegal=int(re.search(r'illegal_checks=(\d+)',m[4])[1])
                nshard+=4*3*8*612-illegal
                data[actor]=(form,name,'no_robust_pick' if pick<0 else 'robust_pick',pick,int(re.search(r'pressure=(\d+)',m[4])[1]))
        assert no==reached and nshard==n, (shard,no,reached,nshard,n)
        trials+=n
        seen_unpressured+=no
    assert data.keys()==expected.keys(), f'missing rows: {sorted(expected.keys()-data.keys())}'
    return trials,spells,data

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('folder',type=Path)
    p.add_argument('output',type=Path)
    p.add_argument('--catalog',type=Path,default=Path(__file__).resolve().parent/'upstream-simulator-catalog.tsv')
    p.add_argument('--shards',type=int,default=6)
    a=p.parse_args()
    trials,spells,data=merge(a.folder,read_catalog(a.catalog),a.shards)
    with a.output.open('w',newline='') as f:
        w=csv.writer(f,delimiter='\t',lineterminator='\n')
        w.writerow(['enemy_sim_id','form','sim_name','model_outcome','suggested_sim_card_id_or_none','pressurized_states_out_of_four'])
        for actor,(form,name,outcome,pick,pressure) in sorted(data.items()):w.writerow((actor,form,name,outcome,'' if pick<0 else pick,pressure))
    print('trials',trials,'spells_not_executed',spells,'actors',len(data))
    print('outcomes',dict(Counter(rec[2] for rec in data.values())))
    print('picks',dict(Counter(str(rec[3]) for rec in data.values() if rec[3]>=0)))
    print('forms',dict(Counter(rec[0] for rec in data.values())))
