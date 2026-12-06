"""Make a starter-arena profile from an explicitly separate calibration prefix.
Only terrain patches, empty central field pixels and card/digit crops are packed.
No account identifiers, chat controls, player portraits or full frames are exported.
"""
from pathlib import Path
import argparse,gzip,struct,sys
from PIL import Image
import numpy as np
sys.path[:0]=[str(Path(__file__).resolve().parents[1]),str(Path(__file__).resolve().parents[1]/'replay-qa')]
from anchor_guard import gray,patch,verify
from elixir_reader import numeral_mask

p=argparse.ArgumentParser()
p.add_argument('captures',type=Path);p.add_argument('spend',type=Path);p.add_argument('out',type=Path)
a=p.parse_args()
a.out.mkdir(parents=True,exist_ok=True)
def img(k,n):
    return Image.frombytes('RGB',(384,806) if k=='board' else (480,175),(a.captures/f'{k}-{n}.rgb').read_bytes())

# (Reviewed idle prefix; indices in the recorded timeline at two samples/second.)
calibration=[96,97,98]
prefix=[gray(img('board',n)) for n in calibration]
positions=[(58,341),(282,341),(62,458),(284,458),(180,526),(345,369),(42,577),(316,582)]
atlas=[patch(prefix[0],x,y,22,20) for x,y in positions]
for part in atlas:
    assert part.pixels.std()>20
    for f in prefix:
        same=patch(f,part.x,part.y,22,20)
        assert np.corrcoef(part.pixels.ravel(),same.pixels.ravel())[0,1]>.96
with (a.out/'starter.bin').open('wb') as f:
    f.write(b'ARL1')
    for part in atlas:
        f.write(struct.pack('>HH',part.x,part.y))
        f.write(part.pixels.astype(np.uint8).tobytes())

with (a.out/'starter-tactics.bin.gz').open('wb') as target, gzip.GzipFile(fileobj=target,mode='wb',mtime=0) as f:
    f.write(b'AST1')
    source=img('board',96)
    f.write(source.crop((0,230,384,575)).tobytes())
    f.write(b'CQH1'+bytes([len(calibration)]))
    for n in calibration:
        src=img('hud',n)
        for x in (149,240,330,421):
            f.write(src.crop((x-20,50,x+20,106)).tobytes())

src=a.spend.read_bytes()
assert src[:4]==b'ASP1'
levels=src[4]
end=5+levels*(1+23*21)
pair=[]
for idx,value in [(96,8),(99,9)]:
    glyph=numeral_mask(img('hud',idx),yshift=-10).astype(np.uint8)
    assert glyph.sum()>=25
    pair.append(bytes([value])+glyph.tobytes())
assert levels+len(pair)<=32
with (a.out/'spend-with-starter.bin').open('wb') as f:
    f.write(b'ASP1'+bytes([levels+len(pair)])+src[5:end]+b''.join(pair)+src[end:])
print("starter ground, card references and additional 8/9 elixir glyphs written")
