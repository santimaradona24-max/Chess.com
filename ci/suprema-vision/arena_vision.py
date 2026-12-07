"""Offline, registered replay input only. No Android/game-state integration."""
from dataclasses import dataclass, replace
from functools import lru_cache
from itertools import permutations
import numpy as np
from scipy import ndimage
from PIL import Image, ImageDraw


@dataclass(frozen=True)
class Seen:
    kind: str | None
    x: float
    y: float


@dataclass(frozen=True)
class Track:
    key: int
    kind: str | None
    x: float
    y: float
    vx: float
    vy: float
    at: int
    hits: int
    present: bool = True
    doubts: int = 0


class ReplayObserver:
    """Pixel candidates on a clean, registered test board; does not infer hidden cards."""
    def __init__(self, empty, templates):
        self.empty = np.asarray(empty, dtype=np.int16)
        self.templates = {name: self.signature(mask) for name, mask in templates.items()}

    @staticmethod
    def signature(mask):
        h,w=mask.shape
        ys=np.minimum(h-1,((np.arange(16)+.5)*h/16).astype(int))
        xs=np.minimum(w-1,((np.arange(16)+.5)*w/16).astype(int))
        return mask[ys[:,None],xs[None,:]].astype(bool)

    def observe(self, frame):
        current = np.asarray(frame, dtype=np.int16)
        if current.shape != self.empty.shape or current.ndim != 3 or current.shape[2] != 3:
            raise ValueError("registered RGB geometry required")
        # Positive red allegiance marker is a fixture convention; other assets
        # require independent verified allegiance before use in the adviser.
        red = current[:, :, 0]
        mask = ((np.max(np.abs(current-self.empty), axis=2) >= 36) &
                (red-current[:, :, 1] >= 40) & (red-current[:, :, 2] >= 40)).astype(np.uint8)
        labels, count = ndimage.label(mask, structure=np.ones((3,3),dtype=np.uint8))
        out = []
        for i,sl in enumerate(ndimage.find_objects(labels),1):
            if sl is None:continue
            component_mask=labels[sl]==i
            ys,xs=np.where(component_mask)
            area=xs.size
            if area<14:continue
            h,w=component_mask.shape
            center=(float(xs.mean()+sl[1].start),float(ys.mean()+sl[0].start))
            # Large merged components are kept as unknown and cannot trigger deployment.
            component = self.signature(component_mask)
            scores = []
            if area <= 230 and min(w,h)>=4 and max(w,h)<=24:
                for name, ref in self.templates.items():
                    score = int((component & ref).sum()) / max(1, int((component | ref).sum()))
                    scores.append((score, name))
            scores.sort(reverse=True)
            kind = scores[0][1] if scores and scores[0][0]>=.81 and (len(scores)<2 or scores[0][0]-scores[1][0]>=.10) else None
            out.append(Seen(kind, *center))
        return out


class Tracker:
    """Tracks several IDs globally with independent clocks; ambiguous frames fail closed."""
    TRACK_TTL = 420
    def __init__(self):
        self.epoch = None
        self.now = -1
        self.next_key = 1
        self.tracks = ()

    def update(self, seen, now, epoch):
        if self.epoch != epoch:
            self.epoch, self.now, self.tracks = epoch, -1, ()
        if now < 0 or now <= self.now:
            return ()
        self.now = now
        # Assignment is explicitly bounded. A frame with excessive observations
        # is not silently truncated or interpreted as a sparse scene.
        if len(seen)>8:
            self.tracks = ()
            return ()
        prior = tuple(t for t in self.tracks if now-t.at<=self.TRACK_TTL)
        if len(prior) > 8:
            self.tracks = ()
            return ()
        candidates = []
        for i,t in enumerate(prior):
            dt=now-t.at
            row=[]
            for j,d in enumerate(seen):
                px,py=t.x+t.vx*dt,t.y+t.vy*dt
                d2=(d.x-px)**2+(d.y-py)**2
                if d2 <= (5+.04*dt)**2 and (not t.kind or not d.kind or t.kind==d.kind):
                    row.append((j, d2+(3 if not d.kind else 0)))
            candidates.append(row)
        @lru_cache(maxsize=None)
        def best(i, used):
            if i==len(prior):
                return (0, 0., ())
            n,c,tail=best(i+1,used)
            opts=[(n,c,(-1,)+tail)]
            for j,loss in candidates[i]:
                if used&(1<<j):continue
                n,c,tail=best(i+1,used|(1<<j))
                opts.append((n-1,c+loss,(j,)+tail))
            return min(opts)
        matched=best(0,0)[2]
        used=set(matched)
        tracks=[]
        for t,j in zip(prior,matched):
            if j<0:
                tracks.append(replace(t,present=False))
                continue
            d=seen[j]; dt=now-t.at
            guessed=t.kind or d.kind
            hits=t.hits+1 if guessed==d.kind and d.kind else 0
            tracks.append(Track(t.key,guessed,d.x,d.y,(d.x-t.x)/dt,(d.y-t.y)/dt,now,hits,
                               True,0 if d.kind else t.doubts+1))
        for j,d in enumerate(seen):
            if j not in used:
                tracks.append(Track(self.next_key,d.kind,d.x,d.y,0.,0.,now,1 if d.kind else 0))
                self.next_key+=1
        self.tracks=tuple(tracks)
        return self.tracks


@dataclass(frozen=True)
class VerifiedMove:
    card: str
    tile: tuple[int,int]
    cost: int
    covers: frozenset[int]
    earliest: int
    latest: int
    epoch: int
    proven: bool


def choose(tracks, options, hand, elixir, now, epoch, goal_y, width=18, height=32):
    """Use only separately validated tiles; ETA is a replay estimate, not the real game clock."""
    tracks={t.key:t for t in tracks if t.present and t.kind and t.hits>=2 and
            t.at==now and t.vy>.001 and t.y<goal_y}
    deadlines={k:now+round((goal_y-t.y)/t.vy) for k,t in tracks.items()}
    if not 0<=elixir<=10 or not deadlines:
        return ()
    valid=[m for m in options if m.proven and m.epoch==epoch and m.card in hand and
           type(m.cost) is int and 0<m.cost<=elixir and len(m.tile)==2 and
           all(type(v) is int for v in m.tile) and 0<=m.tile[0]<width and 16<=m.tile[1]<height and
           m.latest>=max(now,m.earliest) and m.covers and m.covers<=deadlines.keys()]
    urgent=tuple(k for k in sorted(deadlines,key=lambda k:(deadlines[k],k)))
    def key(seq):
        clocks=[]; covered=set()
        for i,m in enumerate(seq):
            when=max(now if not i else clocks[-1]+160,m.earliest)
            if when>m.latest or any(when>deadlines[k] for k in m.covers):
                return None
            if not m.covers-covered:
                return None
            covered.update(m.covers)
            clocks.append(when)
        # Critical shorter deadlines dominate, then cheaper and earlier actions.
        return tuple(k not in covered for k in urgent)+(sum(m.cost for m in seq),tuple(clocks),tuple((m.card,m.tile) for m in seq))
    all_seq=[(m,) for m in valid if m.earliest<=now]
    all_seq.extend((a,b) for a,b in permutations(valid,2) if a.card!=b.card and a.tile!=b.tile and
                   a.earliest<=now and a.cost+b.cost<=elixir)
    usable=[(result,seq) for seq in all_seq if (result:=key(seq)) is not None]
    return min(usable,key=lambda r:r[0])[1] if usable else ()


def display(frame, move, now, epoch, continuing):
    """Draw only the currently actionable, reverified first step; no fictitious second ring."""
    image=frame.copy()
    if (move is None or not continuing or not move.proven or move.epoch!=epoch or
            not move.earliest<=now<=move.latest or not (0<=move.tile[0]<18 and 16<=move.tile[1]<32)):
        return image
    h,w=image.shape[:2]
    x,y=move.tile
    center=(round((x+.5)*w/18),round((y+.5)*h/32))
    p=Image.fromarray(image)
    r=max(2,round(min(w/18,h/32)*.43))
    x,y=center
    ImageDraw.Draw(p).ellipse((x-r,y-r,x+r,y+r),outline=(55,255,125),width=2)
    return np.asarray(p)
