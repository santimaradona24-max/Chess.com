import json,sys
from collections import Counter
from concurrent.futures import ProcessPoolExecutor
from dataclasses import asdict
from pathlib import Path
import match100 as m

def trace(task):
    real=m.step;seq=[]
    def capture(s,moves):
        out=real(s,moves)
        seq.append((s,moves,out))
        return out
    m.step=capture
    try: row=m.battle(task)
    finally:m.step=real
    side=row['side'];ix=lambda lane:2*side+lane
    eix=lambda lane:2*(1-side)+lane
    issues=Counter()
    examples=[]
    for s,moves,t in seq:
        a=moves[side]
        our_hurt=tuple(s.hp[ix(l)]-t.hp[ix(l)] for l in (0,1))
        air=tuple(any(u.side!=side and m.CARDS[u.card].air and abs(u.x-(0 if side==0 else m.N))<=5 and u.lane==l for u in s.units) for l in (0,1))
        flags=[]
        if a.card and not m.CARDS[a.card].hp and s.hp[eix(a.lane)]==0 and not any(u.side!=side and u.lane==a.lane and abs(u.x-a.x)<=2 for u in s.units):flags.append('hechizo vacío')
        if a.card and m.CARDS[a.card].tower_only and s.hp[eix(a.lane)]==0:flags.append('tanque al carril sin torre')
        if a.card and a.lane!=max(range(2),key=lambda l:our_hurt[l]) and max(our_hurt)>75:flags.append('daño importante en otro carril')
        if a.card and m.CARDS[a.card].cost>=4 and max(our_hurt)>0 and not any(m.CARDS[x].cost*2<=t.elixir[side] and (not any(air) or m.CARDS[x].targets_air) for x in t.cycle[side][:4]):flags.append('gasto deja defensa sin elixir')
        if s.time<=3 and a.card and m.CARDS[a.card].cost>=4 and t.elixir[side]<4 and t.elixir[1-side]>=4:
            flags.append('apertura cara sin reserva')
        if not a.card and s.elixir[side]>=20:flags.append('espera en elixir lleno')
        for f in flags:issues[f]+=1
        if flags:examples.append({'tick':s.time,'action':asdict(a),'hp':s.hp,'hurt':our_hurt,'flags':flags})
    row['issue_counts']=dict(issues);row['examples']=examples
    row['trace']=[{'t':s.time,'moves':[asdict(a) for a in moves],'hp':s.hp,'end':t.hp,
                   'elixir':s.elixir,'hands':[list(x[:4]) for x in s.cycle]} for s,moves,t in seq]
    return row

def main():
    all_rows=json.loads(Path('audit/match100.json').read_text())
    losses=[x for x in all_rows if x['outcome']=='P']
    variant=sys.argv[1] if len(sys.argv)>1 else ''
    tasks=[(x['archetype'],x['seed'],x['side'],*([variant] if variant else [])) for x in losses]
    with ProcessPoolExecutor(max_workers=4) as pool: rows=list(pool.map(trace,tasks,chunksize=2))
    assert len(rows)==38 and (variant or all(z['outcome']=='P' for z in rows))
    print('Resultados en los mismos 38 escenarios inicialmente perdidos:',dict(Counter(z['outcome'] for z in rows)))
    counts=Counter()
    for z in rows:counts.update(z['issue_counts'])
    print('Indicadores revisados:',dict(counts))
    for k in counts:
        match=next(z for z in rows if k in z['issue_counts'])
        event=next(e for e in match['examples'] if k in e['flags'])
        print(k,match['archetype'],match['seed'],match['side'],event)
    Path(f'audit/loss-diagnostics{('-'+variant) if variant else ''}.json').write_text(json.dumps(rows,ensure_ascii=False,indent=1))
if __name__=='__main__':main()
