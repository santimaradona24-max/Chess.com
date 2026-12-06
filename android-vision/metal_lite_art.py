"""Small visual bank for two cards, audited on the player HUD rather than deck art."""
from pathlib import Path
import argparse
import numpy as np
from PIL import Image

CENTERS = (149, 240, 330, 421)
EARLY_REFS = ("0040", "0048", "0056", "0090")
NAMES = ("miner", "poison", "bats", "berserker")


def pixels(p):
    with Image.open(p) as i:
        a = np.asarray(i.convert("RGB"), dtype=np.float32)
    if a.shape != (175, 480, 3):
        raise ValueError("expected the registered player's HUD")
    return a


def feature(a, x, y):
    patch = a[y:y+56, x:x+40].reshape(14, 4, 10, 4, 3)[:, 1:3, :, 1:3].mean((1, 3))
    r, g, b = patch.transpose(2, 0, 1)
    l = .299*r + .587*g + .114*b
    if np.sum((l - l.mean())**2) < 15000:
        return None
    res = np.stack([l, .6*(r-b), .6*(g-b)], axis=-1)
    res -= res.mean((0, 1))
    return res.flatten()/np.linalg.norm(res)


def load_bank(folder):
    data = [pixels(folder/(f+'.png')) for f in EARLY_REFS]
    return np.array([[feature(a, center-20, 50) for a in data] for center in CENTERS])


def read(hud, bank):
    result = []
    flat = bank.reshape(16, 420)
    for center in CENTERS:
        options = [feature(hud, center+dx-20, 50+dy)
                   for dx in (-2,0,2) for dy in range(-24,25,4)]
        scores = (np.array([f for f in options if f is not None]) @ flat.T)
        if not len(scores):
            result.append(('', 0, 0))
            continue
        scores = scores.reshape(-1, 4, 4).max((0,2))
        idx = np.argsort(scores, kind='stable')[::-1]
        top, runner = map(float, scores[idx[:2]])
        result.append((NAMES[int(idx[0])] if top >= .90 and top-runner >= .083 else '',top,top-runner))
    return result


if __name__ == '__main__':
    p = argparse.ArgumentParser()
    p.add_argument('base', type=Path)
    a = p.parse_args()
    bank=load_bank(a.base/'hud')
    for folder, ids in (
        ('hud', range(124,132)),
        ('hud-ground', list(range(28,48))+list(range(116,125)))
    ):
        for i in ids:
            path=a.base/folder/f'{i:04}.png'
            if path.exists():
                print(folder,i,' '.join(f'{n or "?"}:{score:.2f}/{gap:.2f}'
                                       for n,score,gap in read(pixels(path),bank)))
