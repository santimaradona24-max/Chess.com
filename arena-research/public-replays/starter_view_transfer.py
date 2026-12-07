"""Audit horizontal registration between three player views and fixed RoyaleTV samples.

Private player pixel dumps must remain local. This measures static art only,
not a tap, troop footpoint, tile permission, outcome, or tactic.
"""
import argparse
import csv
from pathlib import Path

import numpy as np
from PIL import Image

W = 384
Y0, Y1 = 230, 575
TV_Y_GAIN, TV_Y_BIAS = 1.085526, 82.638
BOXES = ((60, 461, 102, 482), (281, 461, 323, 482))


def player(index, pixels, timestamp):
    with Path(index).open() as f:
        rows = list(csv.DictReader(f))
    times = [int(r['index']) for r in rows
             if int(r['time_ms']) == int(timestamp) and r['valid'] == 'true']
    if len(times) != 1 or Path(pixels).stat().st_size != len(rows)*(Y1-Y0)*W*3:
        raise ValueError("invalid or ambiguous registered player timestamp")
    return np.memmap(pixels, dtype=np.uint8, mode='r',
                     shape=(len(rows), Y1-Y0, W, 3))[times[0]].astype(np.int16)


def wood_edges(im, base, y):
    r, g, b = im[y-base:y-base+12].transpose(2, 0, 1)
    mask = ((r >= 126) & (r-g >= 20) & (g-b >= 26)).sum(0) >= 10
    values = []
    for lo, hi in ((46, 116), (268, 340)):
        xs = np.flatnonzero(mask[lo:hi]) + lo
        selected = max(np.split(xs, np.flatnonzero(np.diff(xs) != 1)+1), key=len)
        if not 24 <= len(selected) <= 46:
            return None
        values.extend([int(selected[0]), int(selected[-1])])
    return np.asarray(values, dtype=float)


def patch_fit(own, tv, box):
    x0, y0, x1, y1 = box
    colors = own[y0-Y0:y1-Y0, x0:x1].astype(float)
    base = colors-colors.mean((0, 1))
    base_norm = np.linalg.norm(base)
    picks = []
    for dy in range(-6,7):
        yy = TV_Y_GAIN*np.arange(y0,y1)+TV_Y_BIAS+dy
        a = yy.astype(int)
        frac = (yy-a)[:,None,None]
        for dx in range(-9,10):
            patch=tv[a,x0+dx:x1+dx]*(1-frac)+tv[a+1,x0+dx:x1+dx]*frac
            patch-=patch.mean((0,1))
            total=base_norm*np.linalg.norm(patch)
            score=(base*patch).sum()/total if total else -1.
            picks.append((float(score),dx,dy))
    return max(picks)


def run(args):
    own = np.array([player(index, pixels, time) for index,pixels,time in args.player])
    player_edges=np.asarray([wood_edges(frame,Y0,348) for frame in own])
    if player_edges.shape!=(len(own),4):
        raise ValueError("a player reference failed the fixed bridge edge filter")
    tvs = []
    for path in args.tv:
        view = np.asarray(Image.open(path).convert('RGB'),np.int16)
        if view.shape != (854,384,3):
            raise ValueError("need exact TV view sized 384 by 854")
        edge = wood_edges(view,0,459)
        if edge is None:
            print("reject wood-edge",Path(path).name)
        else:
            tvs.append((path,view,edge))
    if len(tvs)<2:
        raise ValueError("need at least two distinct accepted TV frames")
    p = np.median(player_edges,axis=0)
    q = np.median([r[2] for r in tvs],axis=0)
    gain,bias=np.polyfit(p,q,1)
    edge_error=np.stack([q0-(gain*p0+bias) for p0 in player_edges for _,_,q0 in tvs])
    print("player edges",p.tolist(),"TV edges",q.tolist())
    print(f"xTV={gain:.8f}*xPlayer{bias:+.6f}; edge MAE {np.abs(edge_error).mean():.3f}; max {np.abs(edge_error).max():.3f} px")
    good=[]
    for own_view in own:
        for _,tv,_ in tvs:
            for region in BOXES:
                score,dx,dy=patch_fit(own_view,tv,region)
                if score>=.90:
                    x=(region[0]+region[2])/2
                    good.append((score,dx,dy,abs(gain*x+bias-x-dx)))
    n=len(own)*len(tvs)*len(BOXES)
    print(f"Princess roof holdout: {len(good)}/{n} passed >=0.90 normalized match")
    if good:
        result=np.asarray(good)
        print(f"Pearson min={result[:,0].min():.3f}, dx range [{result[:,1].min():.0f},{result[:,1].max():.0f}], dy range [{result[:,2].min():.0f},{result[:,2].max():.0f}], x MAE={result[:,3].mean():.3f}, max={result[:,3].max():.3f}")


if __name__=='__main__':
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--player',nargs=3,action='append',required=True,
                     metavar=('LOCAL_CSV','LOCAL_RGB','TIMESTAMP_MS'))
    cli.add_argument('--tv',nargs='+',required=True,metavar='PUBLIC_PNG')
    run(cli.parse_args())
