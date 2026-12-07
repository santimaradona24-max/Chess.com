"""Offline negative-control study. Input frames and optional images stay outside this repo."""
import argparse
import csv
from collections import Counter
from pathlib import Path

import numpy as np
from scipy import ndimage as ndi

W, Y, H = 384, 230, 345
X0, X1, Y0, Y1 = 28, 356, 264, 431


def components(mask):
    mask = ndi.binary_closing(mask, iterations=1)
    labels, _ = ndi.label(mask, np.ones((3, 3)))
    size = np.bincount(labels.ravel())
    result = []
    for k, bounds in enumerate(ndi.find_objects(labels), 1):
        if bounds is None or not 25 <= size[k] <= 900:
            continue
        ya, yb = bounds[0].start, bounds[0].stop
        xa, xb = bounds[1].start, bounds[1].stop
        if 5 <= yb - ya <= 58 and 5 <= xb - xa <= 58:
            result.append((int(size[k]), X0 + xa, Y0 + ya, X0 + xb, Y0 + yb))
    return sorted(result, reverse=True)


def analyze(index, pixels, train_range, windows, differences):
    with index.open() as stream:
        rows = list(csv.DictReader(stream))
    n = len(rows)
    if n == 0 or pixels.stat().st_size != n * H * W * 3:
        raise ValueError("metadata/pixels length mismatch")
    stamps = [int(row['time_ms']) for row in rows]
    if any(i != int(row['index']) for i, row in enumerate(rows)) or any(
            a >= b for a, b in zip(stamps, stamps[1:])):
        raise ValueError("input order must be complete and monotonic")
    data = np.memmap(pixels, mode='r', dtype=np.uint8, shape=(n, H, W, 3))
    valid = [row['valid'] == 'true' for row in rows]
    lo, hi = train_range
    train = [i for i, stamp in enumerate(stamps) if valid[i] and lo <= stamp <= hi]
    if len(train) < 5:
        raise ValueError("need at least five accepted manually annotated blank frames")
    ys, xs = slice(Y0-Y, Y1-Y), slice(X0, X1)
    samples = np.asarray(data[train, ys, xs], dtype=np.int16)
    baseline = np.median(samples, axis=0).astype(np.int16)
    motion = np.abs(samples - baseline).sum(axis=3)
    tol = np.maximum(55, motion.max(axis=0) + 24)
    print(f'samples={n}; exact registration+HUD={sum(valid)}; reference={len(train)}')
    for lo, hi, label in windows:
        if lo <= train_range[1] and hi >= train_range[0]:
            raise ValueError("measurement window intersects reference frames")
        counts = Counter()
        for i, at in enumerate(stamps):
            if not valid[i] or not lo <= at <= hi:
                continue
            foreground = np.abs(data[i, ys, xs].astype(np.int16) - baseline).sum(axis=2) > tol
            boxes = components(foreground) if foreground.mean() < .25 else []
            left = any(x0 < 150 and x1 < 155 for _, x0, _, x1, _ in boxes)
            right = any(x0 > 230 and x1 > 234 for _, x0, _, x1, _ in boxes)
            counts[(left,right,bool(boxes),int(rows[i]['bridge']) != 0)] += 1
        print(label, sum(counts.values()), dict(sorted(counts.items())))
    if differences:
        lo, hi = differences
        good = [i for i, at in enumerate(stamps) if lo <= at <= hi and valid[i]]
        pixels_changed = []
        skipped=0
        for a,b in zip(good,good[1:]):
            if b != a + 1:
                skipped += 1
                continue
            d=np.abs(data[b,:,16:-16].astype(np.int16)-data[a,:,16:-16]).sum(axis=2)
            pixels_changed.append(int((d>32).sum()))
        print(f'consecutive differences >32 summed RGB; pairs={len(pixels_changed)}; skipped gaps={skipped}; pixels={pixels_changed}')



if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('index',type=Path)
    parser.add_argument('pixels',type=Path)
    parser.add_argument('--reference',nargs=2,type=int,required=True,metavar=('FROM_MS','TO_MS'))
    parser.add_argument('--measure',nargs=3,action='append',required=True,metavar=('FROM_MS','TO_MS','WINDOW'))
    parser.add_argument('--differences',nargs=2,type=int,metavar=('FROM_MS','TO_MS'))
    args = parser.parse_args()
    if args.reference[0] > args.reference[1] or any(int(a)>int(b) for a,b,_ in args.measure):
        parser.error("inverted interval")
    analyze(args.index,args.pixels,args.reference,[(int(a),int(b),s) for a,b,s in args.measure],args.differences)
