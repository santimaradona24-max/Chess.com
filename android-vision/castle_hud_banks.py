"""Merge only early Castle HUD art into the frozen player banks, without fitting holdout frames."""
from pathlib import Path
import gzip,struct,sys
from PIL import Image

base=Path(sys.argv[1]);dest=Path(sys.argv[2]); hud=dest/'hud'
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'replay-qa'))
from digit_evidence import glyph
from elixir_reader import numeral_mask

refs=(9,17,33,53,55,56)
assert max(refs)<58
origin=gzip.decompress((base/'hud-two.bin.gz').read_bytes())
assert origin[:4]==b'AHUD'
count=struct.unpack('>H',origin[4:6])[0]
assert len(origin)==6+count*(6+480*175*3) and count+len(refs)<=40
with gzip.open(dest/'hud-three.bin.gz','wb') as out:
    out.write(b'AHUD'+struct.pack('>H',count+len(refs))+origin[6:])
    for i in refs:
        with Image.open(hud/f'{i:04}.png') as image:
            assert image.size==(480,175)
            out.write(b'\x00?IKEY'+image.convert('RGB').tobytes())

old=(base/'spend-two.bin').read_bytes()
assert old[:4]==b'ASP1'
n=old[4]; split=5+n*(1+23*21)
k=old[split]
assert len(old)==split+1+k*(1+15*19)
levels=[];cost=[]
for frame in (9,33,56):
    with Image.open(hud/f'{frame:04}.png') as im:
        mask=numeral_mask(im,yshift=-10)
        assert mask.sum()>=25
        levels.append(bytes([10])+mask.astype('uint8').tobytes())
for frame,x,y,label in [(9,330,105,4),(33,330,105,4),(56,330,119,4),(9,240,123,6),(9,421,123,5)]:
    with Image.open(hud/f'{frame:04}.png') as im:
        mask=glyph(im,x,y)
        if 25<=mask.sum()<=120:cost.append(bytes([label])+mask.astype('uint8').tobytes())
with (dest/'spend-three.bin').open('wb') as out:
    out.write(b'ASP1'+bytes([n+len(levels)])+old[5:split]+b''.join(levels))
    out.write(bytes([k+len(cost)])+old[split+1:]+b''.join(cost))
print('frozen banks: Castle',len(refs),'art,',len(levels),'elixir,',len(cost),'cost')

# Compact shape/chroma bank for the one supported castle scenario. The wider
# diagnostic bank stays independent and is never a fallback for weak evidence.
with (dest/'castle-quick-hand.bin').open('wb') as out:
    out.write(b'CQH1'+bytes([len(refs)]))
    for i in refs:
        with Image.open(hud/f'{i:04}.png') as im:
            for x in (149,240,330,421):
                out.write(im.convert('RGB').crop((x-20,50,x+20,106)).tobytes())
