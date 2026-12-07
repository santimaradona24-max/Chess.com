"""Probe every historical opponent card in an ordered two-card sequence."""
import argparse
from collections import Counter
import importlib
import json
from audit import DECK, PLAYABLE, cmd, deck, health, make

def begin(e, target, anchor, seat):
    opponent=(target,anchor,*[c for c in DECK if c not in (target,anchor)])[:8]
    ours=deck('musketeer')
    s=e.reset((ours,opponent) if seat==0 else (opponent,ours),seed=142,shuffle_decks=False)
    return s
def deploy(e,s,owner,card,other_lane):
    hand=s.players[owner].hand
    if card not in hand:return 'not-in-hand',None
    # Opponent positions differ by lane. For each, look for the nearest cell actually allowed.
    px,py=(4 if other_lane else 13),14
    for x,y in sorted(((x,y)for x in range(18)for y in range(32)),
                       key=lambda z:(abs(z[0]-px)+abs(z[1]-py),z[1],z[0])):
        c=cmd(hand.index(card),owner,x,y)
        q=e.legal_command(owner,c)
        if q.accepted:
            cs=[None,None];cs[owner]=c
            old=s.players[owner].elixir
            result=e.step(cs,ticks=0).command_results[owner]
            if not result.accepted:raise AssertionError('preflight and commit disagreed')
            return 'played',{'cell':[x,y],'spent':old-s.players[owner].elixir}
        if q.reason not in ('illegal_placement','occupied_placement'):
            return q.reason,None
    return 'no-legal-cell',None

def main(output):
    e=make();counter=Counter()
    with open(output,'w') as f:
        for target in PLAYABLE:
            anchor='skeletons' if target!='skeletons' else 'zap'
            for seat in (0,1):
                for order in (0,1):
                    for gap in (0,12,72):
                        s=begin(e,target,anchor,seat);foe=1-seat
                        first,second=(target,anchor) if order==0 else (anchor,target)
                        # Mirror is not dealt in the opening model. Treat it as a meaningful
                        # exclusion in the first slot and test it second after a real card.
                        if first=='mirror':
                            a,b='mirror-not-first','no-prefix'; first_row=second_row=None
                        else:
                            a,first_row=deploy(e,s,foe,first,False)
                            e.step((None,None),ticks=gap)
                            b,second_row=deploy(e,s,foe,second,True)
                        if a==b=='played':
                            e.step((None,None),ticks=320-gap)
                            dmg=(health(s,seat),health(s,foe))
                            counter['simulated_two_plays']+=1
                        else:
                            dmg=None;counter['sequence_refused']+=1
                        f.write(json.dumps(dict(target=target,opponent_anchor=anchor,order=[first,second],
                           side=seat,gap=gap,orders=[a,b],placements=[first_row,second_row],tower_hp=dmg))+'\n')
    assert sum(counter.values())==len(PLAYABLE)*12
    print(json.dumps(counter,sort_keys=True))
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('output');a=p.parse_args();main(a.output)
