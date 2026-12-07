"""Offline RGB replay witness. A team-colour cue is not a card identity.
No game integration; two classes only. Reuse two_card_probe.py data on disk.
"""
import argparse
import json
from time import perf_counter
from pathlib import Path

import numpy as np
from scipy import ndimage
from two_card_probe import TARGETS, TEMPLATES, read, score

RADII = {"giant": 9, "balloon": 15}
# Centre relative to a visible enemy level badge, not a fixed screen lane.
WINDOWS = {"giant": (-2, 22, 12, 37), "balloon": (-10, 10, 3, 26)}
LIMITS = {"giant": .60, "balloon": .69}
EXTRA_POSES = {
    "giant": [(14,285,300),(15,284,308),(17,273,328),(19,252,339),
              (20,240,347),(21,223,369),(22,206,380),(23,193,384),(25,243,395)],
    "balloon": [(17,324,266),(19,320,290)],
}


def badges(frame, roi):
    """Pink level badge must contain a bright glyph; white terrain alone is insufficient."""
    x0, y0, x1, y1 = roi
    height, width, channels = frame.shape
    if channels != 3 or not (0 <= x0 < x1 <= width and 0 <= y0 < y1 <= height):
        raise ValueError("invalid replay ROI or channels")
    r, g, b = frame[y0:y1, x0:x1].transpose(2, 0, 1)
    pink = (r > .49) & (r - g > .28) & (b - g > .12) & (r > b + .15)
    # Find bright glyph pixels surrounded by local pink, independent of bar width.
    pale = (r > .7) & (g > .62) & (b > .62) & (np.abs(g - b) < .19)
    surround = ndimage.uniform_filter(pink.astype('f'), size=11, mode='constant')
    glyph = pale & (surround >= .10)
    region = ndimage.binary_dilation(glyph, structure=np.ones((3,3)))
    labeled, _ = ndimage.label(region)
    out = []
    for i, box in enumerate(ndimage.find_objects(labeled), 1):
        if box is None:
            continue
        ys, xs = box
        h, w = ys.stop - ys.start, xs.stop - xs.start
        if not (5 <= h <= 14 and 4 <= w <= 15):
            continue
        gy, gx = np.where(glyph[box] & (labeled[box] == i))
        if not (5 <= len(gx) <= 65 and np.ptp(gy) >= 2 and np.ptp(gx) >= 2):
            continue
        out.append((int(np.rint(gx.mean() + xs.start + x0)),
                    int(np.rint(gy.mean() + ys.start + y0))))
    return out


def bank(root, extra=True):
    return {
        kind: [read(root / f"clip-{at}.png")[y-r:y+r+1, x-r:x+r+1]
               for at, (x,y) in entries] + (
                [read(root / f"train-{at:02d}.png")[y-r:y+r+1, x-r:x+r+1]
                 for at, x, y in EXTRA_POSES[kind]] if extra else [])
        for kind, entries in TEMPLATES.items()
        for r in (RADII[kind],)
    }


def _peak(frame, templates, kind, anchor):
    ax, ay = anchor
    dx0, dx1, dy0, dy1 = WINDOWS[kind]
    height,width = frame.shape[:2]
    rx, ry = max(t.shape[1]//2 for t in templates), max(t.shape[0]//2 for t in templates)
    x0, y0 = max(rx, ax+dx0),max(ry, ay+dy0)
    x1, y1 = min(width-rx, ax+dx1+1),min(height-ry, ay+dy1+1)
    if x1 <= x0 or y1 <= y0:
        return None
    # FFT only the relevant search window plus the exact convolution halo;
    # the crop has no new zero padding in the scored window.
    crop = frame[y0-ry:y1+ry,x0-rx:x1+rx]
    inner = (slice(ry,ry+y1-y0),slice(rx,rx+x1-x0))
    scores = np.maximum.reduce([score(crop, t)[inner] for t in templates])
    y,x = np.unravel_index(scores.argmax(),scores.shape)
    quality = float(scores[y,x])
    return quality,kind,(x0+int(x),y0+int(y)),anchor


def observe(frame, refs, roi):
    anchors = badges(frame, roi)
    if not anchors or len(anchors) > 32:
        return anchors, []
    candidates = []
    for anchor in anchors:
        votes = []
        for kind, templates in refs.items():
            hit = _peak(frame, templates, kind, anchor)
            if hit is not None and hit[0] >= LIMITS[kind]:
                votes.append(hit)
        votes.sort(reverse=True)
        if votes and (len(votes) < 2 or votes[0][0] - votes[1][0] >= .075):
            candidates.append(votes[0])
    survivors = []
    for c in sorted(candidates, reverse=True):
        # Overlapping badges cannot count twice as independent card sightings.
        if not any(np.hypot(c[2][0]-p[2][0],c[2][1]-p[2][1])<13 for p in survivors):
            survivors.append(c)
    # Keep unmatched team cues as observations, not as identified cards;
    # they must not be passed as verified enemies or a deployment order.
    return anchors, survivors


NEGATIVES = ("1-14", "1-17", "1-20", "1-24", "2-5", "2-8", "2-11", "3-16", "3-19")


def evaluate(root, out, extra=True, negatives=False):
    refs = bank(root, extra=extra)
    rows = []
    summary = {k: dict(expected=0, correct=0,false=0) for k in refs}
    joint_exp = joint_ok = 0
    runtime = []
    for at, labels in TARGETS.items():
        frame = read(root / f"test-{at}.png")
        begin = perf_counter()
        anchors, results = observe(frame, refs, (18, 188, 343, 449))
        runtime.append((perf_counter() - begin) * 1_000)
        detections = []
        ok = set()
        for quality,kind,xy,anchor in results:
            correct = kind in labels and kind not in ok and np.hypot(
                xy[0]-labels[kind][0],xy[1]-labels[kind][1]) <= 14
            if correct:
                ok.add(kind)
            summary[kind]["correct" if correct else "false"] += 1
            detections.append(dict(kind=kind,xy=xy,anchor=anchor,score=round(quality,3),correct=bool(correct)))
        for kind in labels:
            summary[kind]["expected"] += 1
        joint_exp += len(labels)==2
        joint_ok += len(ok)==2
        rows.append(dict(seconds=at, labels=labels, anchors=anchors, detections=detections))
    report=dict(by_card=summary,joint=dict(expected=joint_exp,correct=joint_ok),
                timings_ms=dict(median=round(float(np.median(runtime)),2), max=round(max(runtime),2)),
                frames=rows)
    if negatives:
        checks = []
        for source in NEGATIVES:
            frame = read(root / f"neg-{source}.png")
            anchors, detections = observe(frame, refs, (18, 188, 343, 449))
            checks.append(dict(source=source, team_cues=len(anchors),
                               calls=[dict(kind=k, center=xy, score=round(s,3)) for s,k,xy,_ in detections]))
        report["negatives"] = checks
    out.write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps({k:v for k,v in report.items() if k!="frames"}))
    return report


if __name__ == "__main__":
    p=argparse.ArgumentParser()
    p.add_argument('frames',type=Path)
    p.add_argument('output',type=Path)
    p.add_argument('--no-extra-poses', action='store_true')
    p.add_argument('--negatives', action='store_true')
    a=p.parse_args()
    evaluate(a.frames,a.output,extra=not a.no_extra_poses, negatives=a.negatives)
