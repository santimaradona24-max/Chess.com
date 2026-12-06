"""Geometry for replay frames with labelled ground-plane landmarks."""
from dataclasses import dataclass
from math import hypot, isfinite

def solve(a):
    a=[list(row) for row in a]
    n=len(a)
    for i in range(n):
        p=max(range(i,n),key=lambda j: abs(a[j][i]))
        if abs(a[p][i])<1e-9: raise ValueError("Degenerate landmarks")
        a[p],a[i]=a[i],a[p]
        divisor=a[i][i]
        a[i]=[v/divisor for v in a[i]]
        for j in range(n):
            if j!=i:
                f=a[j][i]
                a[j]=[v-f*w for v,w in zip(a[j],a[i])]
    return tuple(row[-1] for row in a)

def project(matrix,x,y):
    a,b,c,d,e,f,g,h=matrix
    w=g*x+h*y+1
    if abs(w)<1e-9: return None
    u,v=(a*x+b*y+c)/w,(d*x+e*y+f)/w
    return (u,v) if isfinite(u) and isfinite(v) else None

@dataclass(frozen=True)
class Location:
    col: int
    row: int
    side: str
    lane: str

class Arena:
    def __init__(self, frame_size, corners, check, grid, flipped=False, tolerance=.025):
        """Corners ordered top-left, top-right, bottom-right, bottom-left;
        check is (independent pixel marker, canonical normalized projection).
        Grid dimensions must come from the specific calibration, not guesswork."""
        w,h=frame_size
        if not (w>0 and h>0 and len(corners)==4 and all(isinstance(v,int) and v>1 for v in grid)):
            raise ValueError("Invalid calibration dimensions")
        self.w,self.h=w,h
        self.cols,self.rows=grid
        self.flipped=flipped
        if not all(0<=x<=w and 0<=y<=h for x,y in [*corners,check[0]]):
            raise ValueError("Landmark outside frame")
        pts=[(x/w,y/h) for x,y in corners]
        crosses=[]
        for i,p in enumerate(pts):
            q=pts[(i+1)%4];r=pts[(i+2)%4]
            crosses.append((q[0]-p[0])*(r[1]-q[1])-(q[1]-p[1])*(r[0]-q[0]))
        if min(crosses)<.005 or not (
            pts[0][0]<pts[1][0] and pts[3][0]<pts[2][0]
            and pts[0][1]<pts[3][1] and pts[1][1]<pts[2][1]
        ):
            raise ValueError("Misordered or degenerate landmarks")
        a=[]
        for (x,y),(u,v) in zip(pts,((0,0),(1,0),(1,1),(0,1))):
            a.extend(((x,y,1,0,0,0,-u*x,-u*y,u),(0,0,0,x,y,1,-v*x,-v*y,v)))
        self.matrix=solve(a)
        (x,y),(u,v)=check
        fit=project(self.matrix,x/w,y/h)
        if not fit or hypot(fit[0]-u,fit[1]-v)>tolerance:
            raise ValueError("Independent landmark disagrees with map")

    def locate(self,x,y):
        if not (0<=x<self.w and 0<=y<self.h): return None
        position=project(self.matrix,x/self.w,y/self.h)
        if position is None:return None
        u,v=position
        if not(0<=u<1 and 0<=v<1): return None
        if self.flipped: u,v=min(1-u,1-1e-12),min(1-v,1-1e-12)
        side='center' if abs(v-.5)<=1/self.rows else 'opponent' if v<.5 else 'local'
        lane='center' if abs(u-.5)<=1/self.cols else 'left' if u<.5 else 'right'
        return Location(int(u*self.cols),int(v*self.rows),side,lane)
