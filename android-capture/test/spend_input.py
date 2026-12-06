"""For portability, compare independent Python glyph reading with Java on UV-aligned HUDs."""
import json,struct,sys
from pathlib import Path
from PIL import Image,ImageDraw
qa=Path(__file__).resolve().parents[2]/'replay-qa'
sys.path.insert(0,str(qa))
from digit_evidence import prepare_player,match
from elixir_reader import make_bank,observe

root=Path(sys.argv[1]);p=root/'hands-p'
spec=json.loads((qa/'player-hud.json').read_text())['p']
def img(i):
    with Image.open(p/f'{i:03}.png') as source:return source.convert('RGB')
levels=make_bank([(n,img(i)) for n,i in [(2,8),(3,4),(4,7),(5,11),(6,13),(8,14)]]
    +[(n,Image.open(root/f'early-elixir-{n}.png')) for n in (1,7,9)])
costs=prepare_player(p,before_frame=16)
cases=[]
for i in sorted(map(int,spec['holdout'])):
    im=img(i);cases.append((0,im))
    v=observe(im,levels).spendable
    if v is not None:
        missing=im.copy();ImageDraw.Draw(missing).rectangle((130,143,157,167),fill=(18,38,89))
        stale=im.copy();other=img(8 if v>=7 else 14)
        stale.paste(other.crop((155,155,465,170)),(155,155))
        cases += [(1,missing),(1,stale)]
cases += [(1,img(i)) for i in (1,40,41)]
out=sys.stdout.buffer;out.write(struct.pack('>i',len(cases)))
for kind,im in cases:
    readings=[observe(im,levels).spendable]+[match(im,i,costs,layout='player') for i in range(1,5)]
    if kind==1:assert readings[0] is None
    out.write(struct.pack('>Bbbbbb',kind,*(x if x is not None else -1 for x in readings)))
    out.write(im.tobytes())
