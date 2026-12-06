"""End-to-end offline audit: native registered pose + spend evidence, pixels, then decision."""
import argparse
from pathlib import Path
import sys
from PIL import Image

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from tactical_gate import Observation, ObservedCard, Place, choose
from metal_field import (as_pixels, friendly_right_body, safe_own, standing,
                         target_unchanged, body_bank, barrel_seen, ATTACK_POINT, DEFENSE_POINT)
from metal_lite_art import load_bank, pixels, read


def load_image(p):
    with Image.open(p) as f:
        return as_pixels(f)


def audit(base, pitch_folder, hud_folder, witness, sample_ms, kind):
    bank=load_bank(base/'hud')
    clean=load_image(base/'early/0042.png')
    barrel=body_bank(load_image(base/'early/0123.png'))
    prior_body=None
    previous=None
    shown=[]
    detected=[]
    for row in witness.read_text().splitlines():
        fields=row.split()
        n=int(fields[0]); pose=fields[1]
        elixir,*cost=map(int,fields[2:])
        img=load_image(pitch_folder / (f'{n:04}.png' if kind=='defense' else f'{n:03}.png'))
        body=friendly_right_body(img)
        outward=bool(prior_body and body and abs(body[0]-prior_body[0])<=5
                     and 5<=prior_body[1]-body[1]<=25)
        prior_body=body if pose=='metal/0,0' else None
        aim=None
        f=hud_folder/f'{n:04}.png'
        if pose=='metal/0,0' and elixir>=2 and f.exists():
            hand=read(pixels(f),bank)
            approaching=barrel_seen(img,barrel)
            clear=safe_own(img,clean)
            for slot,(name,score,gap) in enumerate(hand):
                if name not in ('bats','miner'):
                    continue
                enemy=name=='miner'; xy=ATTACK_POINT if enemy else DEFENSE_POINT
                flag=target_unchanged(img,clean,xy)
                obs=Observation(n,elixir,ObservedCard(name,slot,cost[slot],n,cost[slot]>0),
                                Place(*xy,'left','opponent' if enemy else 'own',n,flag),
                                True,False,clear,clear,
                                opponent_target_standing=standing(img,True),
                                own_target_standing=standing(img,False),
                                friendly_pressure_lane='right' if outward else None,
                                approaching='skeleton_barrel' if approaching else None,
                                approach_lane='left' if approaching else None,
                                defense_line_has_splash=False if clear and approaching else None)
                cue=choose(obs)
                if cue is not None and (aim is None or cue.intent.value=='defensa'):
                    aim=cue
        if aim is not None:
            detected.append(n)
            if previous is not None and previous[1]==aim and sample_ms*(n-previous[0])<=700:
                shown.append((n,aim.intent.value,aim.card,aim.point))
        previous=(n,aim) if aim is not None else None
    return detected,shown


if __name__=='__main__':
    p=argparse.ArgumentParser()
    p.add_argument('base',type=Path);p.add_argument('ground',type=Path)
    args=p.parse_args()
    for kind, size in [('defense',1000/12),('attack',500)]:
        root, hud=(args.base/'early',args.base/'hud') if kind=='defense' else (args.ground,args.base/'hud-ground')
        candidates,shown=audit(args.base,root,hud,args.base/f'{kind}-signals.txt',size,kind)
        print(f'{kind}: held frames {candidates}; emitted {shown}')
        expected=set(range(125,129)) if kind=='defense' else {33,34}
        current={item[0] for item in shown}
        if not (current and current<=expected):
            raise SystemExit(f'expected supported windows {expected} only, got {current}')
