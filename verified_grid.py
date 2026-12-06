"""Offline gate for exact cells with measured, independent ground witnesses.

This module never derives a grid from bridge positions and does not supply the
witnesses. It proves consistency for one supported geometry, not Android capture,
the legality of deploying a certain card, or real-time tracking.
"""
from dataclasses import dataclass
from math import hypot, isfinite
from arena import Arena, project, solve

STANDARD_GRID=(18,32)
MAX_ERROR_TILES=.25

@dataclass(frozen=True)
class GroundWitness:
    pixel: tuple[float,float]
    board: tuple[float,float]  # normalized game coordinates from independent reference

def _quadrant(u,v):
    hor=0 if u<=.40 else 1 if u>=.60 else None
    vert=0 if v<=.40 else 1 if v>=.60 else None
    return None if hor is None or vert is None else (hor,vert)

def verify_standard_grid(frame_size,corners,witnesses,*,verified_mode):
    """Return an Arena only for an independently identified 18×32 mode.

    The four fit corners must be measured ground positions. Four separate
    interior witnesses must cover both axes; bridge-only or UI landmarks cannot
    establish a ground-plane transform.
    """
    if verified_mode != 'standard-18x32':
        return None
    try:
        w,h=frame_size
        cols,rows=STANDARD_GRID
        corners=tuple(tuple(point) for point in corners)
        observed=tuple(witnesses)
        if len(observed)<4 or len(corners)!=4 or not w>0 or not h>0:
            return None
        if any(not isfinite(n) for point in corners for n in point):
            return None
        quadrants=set()
        pixels=set()
        for seen in observed:
            x,y=seen.pixel
            u,v=seen.board
            if not (all(map(isfinite,(x,y,u,v))) and 0<=x<w and 0<=y<h and 0<u<1 and 0<v<1):
                return None
            if (x,y) in pixels or (x,y) in corners:
                return None
            pixels.add((x,y))
            quadrants.add(_quadrant(u,v))
        if not {(0,0),(0,1),(1,0),(1,1)}.issubset(quadrants):
            return None
        first=observed[0]
        arena=Arena((w,h),corners,(first.pixel,first.board),STANDARD_GRID,
                    tolerance=hypot(MAX_ERROR_TILES/cols,MAX_ERROR_TILES/rows))
        for seen in observed:
            x,y=seen.pixel
            u,v=seen.board
            projected=project(arena.matrix,x/w,y/h)
            if projected is None or max(abs(projected[0]-u)*cols,abs(projected[1]-v)*rows)>MAX_ERROR_TILES:
                return None
        return arena
    except (ValueError,TypeError,AttributeError,OverflowError):
        return None

def overlay_geometry(frame_size,corners,witnesses,*,mode,arena_key,cell,session,revision,frame,at):
    """Serialize a verified target for the offline capture presentation contract."""
    try:
        witnesses=tuple(witnesses)
        c,r=cell
    except (TypeError,ValueError):
        return None
    if not isinstance(arena_key,str) or not arena_key:
        return None
    if type(frame) is not int or not 0<=frame<=2**53-1:
        return None
    arena=verify_standard_grid(frame_size,corners,witnesses,verified_mode=mode)
    if arena is None:
        return None
    if type(c) is not int or type(r) is not int or not (0<=c<arena.cols and 0<=r<arena.rows):
        return None
    u,v=(c+.5)/arena.cols,(r+.5)/arena.rows
    a,b,t,d,e,k,g,h=arena.matrix
    try:
        x,y=solve(((a-u*g,b-u*h,u-t),(d-v*g,e-v*h,v-k)))
    except ValueError:
        return None
    x*=arena.w
    y*=arena.h
    where=arena.locate(x,y)
    if where is None or (where.col,where.row)!=cell:
        return None
    worst=0.
    for w in witnesses:
        p,q=project(arena.matrix,w.pixel[0]/arena.w,w.pixel[1]/arena.h)
        worst=max(worst,abs(p-w.board[0])*arena.cols,abs(q-w.board[1])*arena.rows)
    return dict(verified=True,arenaKey=arena_key,session=session,revision=revision,frame=frame,at=at,
                grid=dict(mode=mode,quadrants=4,maxErrorTiles=worst),
                target=dict(col=c,row=r,x=x,y=y))
