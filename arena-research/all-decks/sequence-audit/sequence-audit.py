"""Offline multi-card audit, without observing or touching a live match."""
import argparse
from collections import Counter
from dataclasses import asdict, dataclass
import json
from audit import PLAYABLE, deck, make, cmd, health, ELIXIR_ONE

@dataclass(frozen=True)
class Scene:
    name:str; first:str; second:str; xy1:tuple; xy2:tuple; gap:int; respond:int; reserve:int

SCENES=(
    Scene('same-tick-air','balloon','bats',(13,14),(13,13),0,28,8),
    Scene('same-tick-air-reversed','bats','balloon',(13,13),(13,14),0,28,8),
    Scene('burst-tank-support','giant','witch',(13,14),(13,12),4,36,8),
    Scene('split-lane-pressure','bandit','battle-ram',(13,14),(4,14),2,32,8),
    Scene('building-punish','royal-hogs','earthquake',(13,14),(9,21),38,26,8),
    Scene('bait-after-first-visible','princess','goblin-barrel',(13,14),(3,26),50,26,5),
    Scene('bait-wait-for-second','princess','goblin-barrel',(13,14),(3,26),50,80,5),
    Scene('cheap-miner-wallbreakers','wall-breakers','miner',(13,14),(4,25),3,36,5),
)
POINTS=((4,8),(8,11),(4,14),(13,14),(4,26))

def matchup(e, actor_card, owner, scene, point=None):
    foe=1-owner
    theirs=tuple(dict.fromkeys((scene.first,scene.second,*deck(scene.second))))[:8]
    ours=deck(actor_card)
    s=e.reset((ours,theirs) if owner==0 else (theirs,ours),seed=619,shuffle_decks=False)
    if actor_card=='mirror':
        p=[None,None];p[owner]=cmd(0,owner,5,9)
        if not e.step(p,ticks=36).command_results[owner].accepted:
            raise AssertionError('mirror cycle prefix rejected')
    assert actor_card in s.players[owner].hand
    s.players[owner].elixir=scene.reserve*ELIXIR_ONE
    start=s.tick; old_hp=(health(s,owner),health(s,foe))
    plans=[(0,foe,scene.first,scene.xy1),(scene.gap,foe,scene.second,scene.xy2)]
    if point is not None: plans.append((scene.respond,owner,actor_card,point))
    # Sorting is stable, so the two same-tick orders still have a defined order.
    planned_ours=None;marks=[]; foe_spend=0
    for t,seat,card,xy in sorted(plans,key=lambda x:x[0]):
        if s.tick<start+t:
            e.step((None,None),ticks=start+t-s.tick)
        if seat==owner and s.terminated:
            planned_ours={'accepted':False,'reason':'ended-before-response'};continue
        hand=s.players[seat].hand
        if card not in hand:
            if seat==foe:raise AssertionError('enemy card not observable in fixture '+card)
            planned_ours={'accepted':False,'reason':'not-in-hand'};continue
        before=s.players[seat].elixir
        p=[None,None];p[seat]=cmd(hand.index(card),seat,*xy)
        q=e.step(p,ticks=0).command_results[seat]
        spent=before-s.players[seat].elixir
        if seat==foe:
            if not q.accepted:raise AssertionError(f'{scene.name} refused {card}: {q.reason}')
            foe_spend+=spent
            marks.append({'card':card,'tick':t,'spent_milli':spent})
        else:
            planned_ours={'accepted':q.accepted,'reason':q.reason or None,'spent_milli':spent,
                          'available_milli_before':before,'available_milli_after':s.players[seat].elixir}
    if s.tick<start+360:e.step((None,None),ticks=start+360-s.tick)
    if planned_ours is None: planned_ours={'accepted':True,'spent_milli':0}
    return dict(**planned_ours,own_hp_loss=old_hp[0]-health(s,owner),
        rival_hp_loss=old_hp[1]-health(s,foe),foe_spent_milli=foe_spend,foe=marks)

def run(path, cards):
    e=make(); r=Counter()
    with open(path,'w') as out:
        for card in cards:
            for side in (0,1):
                for scene in SCENES:
                    wait=matchup(e,card,side,scene)
                    for xy in POINTS:
                        result=matchup(e,card,side,scene,xy)
                        assert result['foe']==wait['foe']
                        if result['accepted']:
                            result['own_saved_vs_wait']=wait['own_hp_loss']-result['own_hp_loss']
                            result['extra_rival_damage_vs_wait']=result['rival_hp_loss']-wait['rival_hp_loss']
                        r['played' if result['accepted'] else 'refused']+=1
                        r[scene.name]+=1
                        out.write(json.dumps(dict(card=card,side=side,scene=asdict(scene),cell=xy,
                            result=result,wait=wait),sort_keys=True)+'\n')
    return dict(r)
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('out');p.add_argument('--shard',type=int,default=0);p.add_argument('--shards',type=int,default=1);p.add_argument('--limit',type=int)
    a=p.parse_args()
    print(json.dumps(run(a.out,PLAYABLE[a.shard::a.shards][:a.limit]),sort_keys=True))
