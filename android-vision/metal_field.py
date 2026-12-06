"""Replay-only hypothesis: a measured metal-arena defense and a protected opposite-lane push."""
import numpy as np
from numpy.lib.stride_tricks import sliding_window_view

ATTACK_POINT=(77,244)  # front of the left enemy tower, the observed Miner emergence area
DEFENSE_POINT=(57,383)  # own side of left bridge, independently witnessed Bats selection


def as_pixels(im):
    return np.asarray(im.convert('RGB'), dtype=np.int16)


def friendly_right_body(a):
    r,g,b=a[246:339,287:318].transpose(2,0,1)
    y,x=np.nonzero((r>195)&(g>83)&(b<105)&(r-g>37)&(g-b>29))
    return (float(np.median(x))+287,float(np.median(y))+246) if 120<=len(x)<=620 else None


def safe_own(a, clean):
    diff=np.max(abs(a-clean),axis=2)>42
    if diff[373:463,107:277].sum()>65 or diff[372:459,280:364].sum()>125:
        return False
    # A compact observed blue level marker can explain one changed patch on
    # the near left. A red glyph or another changed patch never gets waived.
    r,g,b=a[377:435,22:76].transpose(2,0,1)
    yy,xx=np.nonzero((b>160)&(g>125)&(r<130)&(b-r>80)&(g-r>55))
    if 50<=len(xx)<=155 and np.ptp(xx)<=30:
        x=int(np.median(xx))+22;y=int(np.median(yy))+377
        box=(slice(y-11,min(y+62,480)),slice(max(x-18,0),x+34))
        r,g,b=a[box].transpose(2,0,1)
        if np.count_nonzero((r>226)&(r-g>103)&(r-b>75)&diff[box])>12:
            return False
        diff[box]=False
    return bool(diff[372:459,19:98].sum()<=90)


def standing(a, enemy):
    # Existing standing Crown Tower must retain its color-specific HP badge.
    if enemy:
        r,g,b=a[153:163,62:105].transpose(2,0,1)
        return bool(np.count_nonzero((r>180)&(r-g>66)&(r-b>41))>=28)
    r,g,b=a[488:510,58:104].transpose(2,0,1)
    return bool(np.count_nonzero((b>149)&(g-r>31)&(b-r>52))>=34)


def target_unchanged(a, clean, point):
    x,y=point
    roi=(slice(y-5,y+6),slice(x-5,x+6))
    return bool(np.count_nonzero(np.max(abs(a[roi]-clean[roi]),axis=2)<=34)>=85)


def body_bank(a):
    return a[300:316,24:47].mean(axis=2).astype(np.float32)


def barrel_seen(a, bank):
    r,g,b=a[254:299,20:63].transpose(2,0,1)
    if np.count_nonzero((r>169)&(r-g>54)&(r-b>49))<180:
        return False
    crop=a[291:332,16:63].mean(axis=2).astype(np.float32)
    windows=sliding_window_view(crop,bank.shape).copy()
    windows-=windows.mean(axis=(-2,-1),keepdims=True)
    normalized=bank-bank.mean()
    score=(windows*normalized).sum(axis=(-2,-1))/(np.linalg.norm(normalized)*np.sqrt((windows**2).sum(axis=(-2,-1)))+.01)
    return bool(score.max()>=.78)
