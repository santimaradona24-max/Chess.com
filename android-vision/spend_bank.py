"""Export elixir and card price glyphs frozen before the player holdout."""
import json
from pathlib import Path
import sys
from PIL import Image

root=Path(sys.argv[1])
qa=Path(__file__).resolve().parents[1]/'replay-qa'
sys.path.insert(0,str(qa))
from digit_evidence import PLAYER_CENTERS,PLAYER_SAMPLES,glyph
from elixir_reader import numeral_mask

spec=json.loads((qa/'player-hud.json').read_text())['p']
first=min(map(int,spec['holdout']))
levels=[]
for n,i in [(2,8),(3,4),(4,7),(5,11),(6,13),(8,14)]:
    assert i<first and i not in spec['negative']
    with Image.open(root/'hands-p'/f'{i:03}.png') as im:
        levels.append((n,numeral_mask(im)))
for n,at in [(1,35.667),(7,66.333),(9,70.667)]:
    assert at<(first-1)*5
    with Image.open(root/f'early-elixir-{n}.png') as im:
        levels.append((n,numeral_mask(im)))
if len(sys.argv)>3:
    source=Path(sys.argv[3])
    # Additional geometry family: the bar is 10px higher relative to the panel.
    # Values were read from the early public reel, separately from held-out frames.
    transfer=json.loads(Path(__file__).with_name('metal-hud.json').read_text())
    for n,i in [(4,37),(5,25),(6,73),(7,77),(8,57),(9,1),(10,5)]:
        assert i+14<=min(map(int,transfer['holdout']))
        with Image.open(source/f'{i:03}.png') as im:
            hud=im.convert('RGB').resize((480,1006),Image.Resampling.BILINEAR).crop((0,835,480,1010))
            levels.append((n,numeral_mask(hud,yshift=-10)))
costs=[]
for n,refs in PLAYER_SAMPLES.items():
    for i,slot,y in refs:
        assert i<first
        with Image.open(root/'hands-p'/f'{i:03}.png') as im:
            costs.append((n,glyph(im,PLAYER_CENTERS[slot],y)))
with open(sys.argv[2],'wb') as out:
    out.write(b'ASP1')
    for bank in [levels,costs]:
        out.write(bytes([len(bank)]))
        for n,m in bank:
            assert m.sum()>=25
            out.write(bytes([n])+m.astype('uint8').tobytes())
