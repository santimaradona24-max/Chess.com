"""Check the composited compact marker against an idle capture of the same fixture."""
import math
from pathlib import Path
import sys
from PIL import Image

def linear(v):
    v=v/255.
    return v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4

def light(p):
    return .2126*linear(p[0])+.7152*linear(p[1])+.0722*linear(p[2])

def ratio(a,b):
    return (max(a,b)+.05)/(min(a,b)+.05)

def read(path):
    return Image.open(path).convert('RGB')

def measure(path):
    control=read(path/'float-idle-in-fixture.png')
    live=read(path/'float-redmi-steady.png')
    assert control.size==live.size,(control.size,live.size)
    w,h=live.size
    cx=round(w*162/384)
    cy=round(h*452/806)
    bright=[]
    for y in range(cy-math.ceil(h*13/806),cy+math.ceil(h*13/806)+1):
        for x in range(cx-math.ceil(w*16/384),cx+math.ceil(w*16/384)+1):
            p=live.getpixel((x,y))
            a=control.getpixel((x,y))
            if p[1]-p[0]>48 and p[1]-p[2]>32 and max(abs(u-v) for u,v in zip(a,p))>15:
                bright.append((x,y))
    assert len(bright)>=20, f'{path}: painted mint pixels missing'
    strong=0
    ratios=[]
    base=[]
    d=math.ceil(w*2.6/384)
    for x,y in bright:
        v=light(live.getpixel((x,y)))
        base.append(ratio(v,light(control.getpixel((x,y)))))
        best=1
        for ny in range(y-d,y+d+1):
            for nx in range(x-d,x+d+1):
                if (nx-x)**2+(ny-y)**2>d**2:continue
                paint=light(live.getpixel((nx,ny)))
                grid=light(control.getpixel((nx,ny)))
                # Count only a darker neighbour introduced by Arena, not pre-existing grass seams.
                if grid-paint<.065:continue
                best=max(best,ratio(v,paint))
        ratios.append(best)
        strong+=best>=3
    ratios.sort()
    base.sort()
    print(f'{path}: {w}×{h} {strong}/{len(bright)} mint pixels with nearby new dark contrast ≥3:1; '
          f'median best contrast {ratios[len(ratios)//2]:.2f}, mint vs original terrain {base[len(base)//2]:.2f}')
    assert strong>=max(10,math.ceil(len(bright)*.35)),f'{path}: insufficient actual outline contrast'

if __name__=='__main__':
    if len(sys.argv)<2:raise SystemExit('provide at least one evidence directory')
    for path in sys.argv[1:]:measure(Path(path))
