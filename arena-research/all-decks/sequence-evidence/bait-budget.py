"""Paired elixir-bait experiment: defend first pressure or hold for the second."""
from audit import make,deck,cmd,health,ELIXIR_ONE
from itertools import product
import json,sys

def trial(e,side,reserve,react_first):
    foe=1-side; theirs=('princess','goblin-barrel',*deck('princess')[1:])[:8]
    ours=deck('arrows')
    dec=e.reset((ours,theirs) if side==0 else (theirs,ours),seed=950,shuffle_decks=False)
    dec.players[side].elixir=reserve*ELIXIR_ONE
    actions=[(0,foe,'princess',(13,14)),(50,foe,'goblin-barrel',(3,26)),
             (80,side,'musketeer',(14,8))]
    if react_first:actions.append((26,side,'arrows',(4,18)))
    events=[]
    for t,owner,card,xy in sorted(actions):
        if dec.tick<t:e.step((None,None),ticks=t-dec.tick)
        hand=dec.players[owner].hand
        old=dec.players[owner].elixir;choices=[None,None]
        choices[owner]=cmd(hand.index(card),owner,*xy)
        r=e.step(choices,ticks=0).command_results[owner]
        assert owner==side or r.accepted
        events.append(dict(tick=t,seat='ours' if owner==side else 'rival',card=card,accepted=r.accepted,why=r.reason,
                           before=old,spent=old-dec.players[owner].elixir))
    e.step((None,None),ticks=360-dec.tick)
    return {'reserve':reserve,'side':side,'reacted_early':react_first,'events':events,'tower_hp_ours':health(dec,side)}

if __name__=='__main__':
    e=make()
    rows=[trial(e,*arg) for arg in product([0,1],range(3,9),[False,True])]
    assert len(rows)==24
    assert all(next(v for v in r['events']if v['card']=='musketeer')['why']=='insufficient_elixir'
               for r in rows if r['reserve']==5 and r['reacted_early'])
    assert all(next(v for v in r['events']if v['card']=='musketeer')['accepted']
               for r in rows if r['reserve']==5 and not r['reacted_early'])
    with open(sys.argv[1],'w') as f:json.dump(rows,f,indent=2)
    for r in rows:
        if r['reserve']==5:print(r['side'],r['reacted_early'],r['tower_hp_ours'],r['events'][-1])
