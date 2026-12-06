"""Candidate visual landmark for conventional blue-water, two-bridge arenas."""
from dataclasses import dataclass

@dataclass(frozen=True)
class River:
    y: float
    bridges: tuple[float,float]
    confidence: float  # heuristic match score, not a probability

def runs(flags):
    start=None
    for i,on in enumerate([*flags,False]):
        if on and start is None: start=i
        if not on and start is not None:
            yield start,i
            start=None

def find_river(image, *, thin_channel=False):
    w,h=160,round(image.height*160/image.width)
    if not 210<=h<=470:return None
    pixels=image.convert("RGB").resize((w,h)).load()
    def water(c):
        r,g,b=c
        return g>r+13 and b>r+19 and b>=g-16 and 48<b<249
    ys=range(int(.29*h),int(.66*h))
    rows={y:[water(pixels[x,y]) for x in range(w)] for y in ys}
    candidates=[]
    for a,b in runs([sum(rows[y])>=(.58 if thin_channel else .62)*w for y in ys]):
        if not (.008 if thin_channel else .018)*h<=b-a<=(.045 if thin_channel else .12)*h:continue
        section=[rows[y] for y in list(ys)[a:b]]
        gaps=list(runs([sum(row[x] for row in section)<.25*len(section) for x in range(w)]))
        left=[(p,q) for p,q in gaps if 5<=q-p<=30 and .07*w<=(p+q)/2<=.35*w]
        right=[(p,q) for p,q in gaps if 5<=q-p<=30 and .65*w<=(p+q)/2<=.94*w]
        if len(left)!=1 or len(right)!=1:continue
        x1,x2=((p+q)/(2*w) for p,q in (left[0],right[0]))
        if not .55<x2-x1<.86:continue
        score=sum(sum(row) for row in section)/(w*len(section))
        candidates.append(River((ys.start+(a+b)/2)/h,(x1,x2),score))
    return candidates[0] if len(candidates)==1 else None
