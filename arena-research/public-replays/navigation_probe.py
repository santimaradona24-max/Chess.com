"""Host-only three-button Android navigation witness, not a general HUD reader."""
import numpy as np
import sys
from pathlib import Path

def white_pixels(im):
    return (im.min(axis=2)>120)&(np.ptp(im,axis=2)<40)

def three_button_hud(mask):
    # Use separate regions. The left region alone resembles an elixir digit.
    for dy in range(-4,5):
        for dx in range(-4,5):
            left=mask[134+dy:146+dy,125+dx:143+dx]
            if left.sum()<174:
                continue
            left_home=mask[135+dy:144+dy,226+dx:231+dx]
            right_home=mask[135+dy:144+dy,249+dx:255+dx]
            bottom_home=mask[149+dy:152+dy,234+dx:247+dx]
            if left_home.sum()<10 or right_home.sum()<10 or bottom_home.sum()<14:
                continue
            right_mid=mask[138+dy:142+dy,340+dx:354+dx]
            right_tip=mask[137+dy:142+dy,335+dx:341+dx]
            right_high_tip=mask[130+dy:134+dy,335+dx:341+dx]
            right_low_tip=mask[146+dy:150+dy,335+dx:341+dx]
            if right_mid.sum()>=40 and right_tip.sum()>=10 and right_high_tip.sum()+right_low_tip.sum()<=7:
                return True
    return False

if __name__=='__main__':
    for f in map(Path,sys.argv[1:]):
        meta=np.loadtxt(f.with_name(f.stem+'-index.csv'),dtype=int,delimiter=',')
        imgs=np.memmap(f,mode='r',dtype=np.uint8).reshape(-1,175,480,3)
        assert imgs.shape[0]==len(meta)
        scores=[i for i,im in enumerate(imgs) if three_button_hud(white_pixels(im))]
        print(f.stem,len(imgs),len(scores),[int(meta[i][1])*250 for i in scores])
