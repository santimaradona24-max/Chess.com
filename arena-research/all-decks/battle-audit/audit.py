"""Offline clean-room model only; no device, app, network or automated play."""
from collections import Counter
import argparse, csv, json
from crsim.cards import load_default_registry
from crsim.core import BattleEngine, Ruleset, PlayCard, ELIXIR_ONE

REG=load_default_registry()
DECK=('knight','hog-rider','musketeer','cannon','fireball','skeletons','zap','arrows','minions','giant','balloon')
NONGRID=[c.id for c in REG.cards if c.type.value=='tower_troop']
PLAYABLE=sorted(c.id for c in REG.cards if c.id not in NONGRID)
ELIXIR_STATES=(('zero',0,()),('three',3,()),('five',5,()),('full',10,()),
               ('open_left',10,('left',)),('open_right',10,('right',)),('open_both',10,('left','right')),
               ('own_left_lost',10,('own-left',)))
MODES=('opening','vs-hog','vs-balloon','supporting-knight')
POINTS=((3,4),(14,4),(3,10),(8,10),(14,10),(4,14),(13,14),(4,18),(13,18),(3,25),(14,25))
SEED=619
def deck(card):
    return tuple([card]+[c for c in DECK if c!=card][:7])
def make():
    return BattleEngine(REG, Ruleset(starting_elixir=10*ELIXIR_ONE), record_replay=False)
def cmd(slot,owner,x,y):
    if owner==1: x,y=17-x,31-y
    return PlayCard.at_tiles(slot,x+.5,y+.5)
def battle(e, card, owner, enemy):
    decks=[deck(card),deck(enemy)] if owner==0 else [deck(enemy),deck(card)]
    s=e.reset(decks,seed=SEED,shuffle_decks=False)
    if card=='mirror':
        # Attempt first action via authentic cycle: no direct insertion into the hand.
        c=[None,None]
        c[owner]=cmd(0,owner,4,12)
        q=e.step(c,ticks=35)
        if not q.command_results[owner].accepted:raise AssertionError('mirror prefix rejected')
        if card not in s.players[owner].hand:raise AssertionError('mirror not drawn after first command')
    return s,s.players[owner].hand.index(card)
def geometry(out):
    e=make();fields=['card','actor','context','elixir','legal','rejected','reasons']
    totals=Counter();reasons=Counter()
    with open(out,'w',newline='') as f:
        w=csv.DictWriter(f,fields);w.writeheader()
        for card in PLAYABLE:
            for owner in (0,1):
                for context,el,pockets in ELIXIR_STATES:
                    s,slot=battle(e,card,owner,'hog-rider')
                    s.players[owner].elixir=el*ELIXIR_ONE
                    for flank in pockets:
                        target=owner if flank.startswith('own') else 1-owner
                        lane=flank.removeprefix('own-')
                        # Synthetic tower-state fixture; no claim the match reached this state.
                        candidates=[t for t in s.entities.values() if t.owner==target and t.tower_role.startswith('princess')]
                        t=sorted(candidates,key=lambda v:v.x,reverse=owner==1)[lane=='right'];t.hp=0;t.alive=False
                    rr=Counter()
                    for y in range(32):
                        for x in range(18):
                            q=e.legal_command(owner,cmd(slot,owner,x,y))
                            rr['legal' if q.accepted else q.reason]+=1
                    n=sum(rr.values())
                    if n!=576:raise AssertionError(n)
                    totals[context]+=n;reasons.update(rr)
                    w.writerow(dict(card=card,actor=owner,context=context,elixir=el,legal=rr['legal'],
                                    rejected=n-rr['legal'],reasons=json.dumps(dict(rr),sort_keys=True)))
    return dict(rows=sum(totals.values()),cards=len(PLAYABLE),tower_troops_excluded=NONGRID,
                contexts=dict(totals),outcomes=dict(reasons))
def health(s, owner):
    return sum(max(0,t.hp) for t in s.towers(owner))
def command_batch(e,card,owner,mode,point,advanced=0):
    foe=1-owner; eid='balloon' if mode=='vs-balloon' else 'skeletons' if mode=='counterattack' else 'hog-rider'
    s,slot=battle(e,card,owner,eid)
    if mode=='supporting-knight':
        # First place a real supporting troop where available, then choose separately.
        hs=s.players[owner].hand
        support=next(c for c in ('knight','musketeer') if c in hs and c!=card)
        c=[None,None];c[owner]=cmd(hs.index(support),owner,4,10)
        if not e.step(c,ticks=55).command_results[owner].accepted:raise AssertionError('support prefix rejected')
        slot=s.players[owner].hand.index(card)
        s.players[owner].elixir=e.ruleset.maximum_elixir
    if mode=='counterattack':
        # A deliberate light test: let a surviving defender clear a real enemy wave.
        # A candidate is evaluated only after an observed clear, not alongside the defense.
        hand=s.players[owner].hand
        defender=next(c for c in ('knight','musketeer') if c in hand and c!=card)
        c=[None,None]
        c[owner]=cmd(hand.index(defender),owner,4,14)
        c[foe]=cmd(s.players[foe].hand.index(eid),foe,13,14)
        if not all(q.accepted for q in e.step(c,ticks=45).command_results):
            raise AssertionError('counterattack prefix rejected')
        for _ in range(8):
            live=[v for v in s.living_entities() if not v.is_tower]
            own=any(v.owner==owner and v.card_id==defender for v in live)
            foe_active=any(v.owner==foe for v in live)
            if own and not foe_active:break
            e.step((None,None),ticks=10)
        else:return {'accepted':False,'reason':'counterattack-prefix-not-proven'}
        slot=s.players[owner].hand.index(card)
        s.players[owner].elixir=e.ruleset.maximum_elixir
    if mode.startswith('vs-'):
        c=[None,None];c[foe]=cmd(s.players[foe].hand.index(eid),foe,13,14)
        if not e.step(c,ticks=20+advanced).command_results[foe].accepted:raise AssertionError('opponent prefix rejected')
    h=(health(s,owner),health(s,foe))
    c=[None,None]
    if point is not None:
        c[owner]=cmd(slot,owner,*point)
        safe=e.legal_command(owner,c[owner])
        if not safe.accepted:return {'accepted':False,'reason':safe.reason}
    q=e.step(c,ticks=(360 if mode=='vs-balloon' else 220)-advanced)
    if not q.command_results[owner].accepted: raise AssertionError('legal action refused at commitment')
    live=s.living_entities()
    return {'accepted':True,'own_loss':h[0]-health(s,owner),'rival_loss':h[1]-health(s,foe),
        'own_survivors':sum(v.owner==owner and not v.is_tower for v in live),
        'rival_survivors':sum(v.owner==foe and not v.is_tower for v in live)}
def rolls(out, cards, points, modes, delays):
    e=make();tot=Counter()
    with open(out,'w') as f:
        for card in cards:
            for owner in (0,1):
                for mode in modes:
                    for advanced in (delays if mode.startswith('vs-') else (0,)):
                        wait=command_batch(e,card,owner,mode,None,advanced)
                        for point in points:
                            run=command_batch(e,card,owner,mode,point,advanced)
                            key='played' if run['accepted'] else 'rejected'
                            tot[key]+=1;tot[mode]+=1
                            if run['accepted']:
                                run['own_damage_avoided_vs_wait']=wait['own_loss']-run['own_loss']
                                run['extra_damage_to_rival_vs_wait']=run['rival_loss']-wait['rival_loss']
                            f.write(json.dumps(dict(card=card,side=owner,scenario=mode,delay=advanced,tile=point,
                                                    result=run,wait=wait),sort_keys=True)+'\n')
    return dict(tot)
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('kind',choices=['geometry','sample','cannon','air','counter','opening-grid','hog-grid','air-grid','counter-grid']);p.add_argument('output')
    p.add_argument('--shard',type=int,default=0);p.add_argument('--shards',type=int,default=1);a=p.parse_args()
    if a.kind=='geometry':result=geometry(a.output)
    elif a.kind=='sample':result=rolls(a.output,PLAYABLE[a.shard::a.shards],POINTS,MODES,(0,))
    elif a.kind=='air':result=rolls(a.output,PLAYABLE[a.shard::a.shards],POINTS,['vs-balloon'],(0,))
    elif a.kind=='counter':result=rolls(a.output,PLAYABLE[a.shard::a.shards],POINTS,['counterattack'],(0,))
    elif a.kind=='opening-grid':result=rolls(a.output,PLAYABLE[a.shard::a.shards],[(x,y)for y in range(32)for x in range(18)],['opening'],(0,))
    elif a.kind in {'hog-grid','air-grid','counter-grid'}:
        mode={'hog-grid':'vs-hog','air-grid':'vs-balloon','counter-grid':'counterattack'}[a.kind]
        result=rolls(a.output,PLAYABLE[a.shard::a.shards],[(x,y)for y in range(32)for x in range(18)],[mode],(0,))
    else:result=rolls(a.output,['cannon'],[(x,y)for y in range(32)for x in range(18)],['vs-hog'],(0,16))
    print(json.dumps(result,sort_keys=True))
