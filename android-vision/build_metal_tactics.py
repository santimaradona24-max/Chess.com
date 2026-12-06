"""Pack frozen early art, calm terrain, and a single visible Skeleton Barrel reference."""
import gzip
from pathlib import Path
from PIL import Image
import argparse

p=argparse.ArgumentParser()
p.add_argument('root',type=Path)
p.add_argument('output',type=Path)
a=p.parse_args()
def read(folder,number):
    with Image.open(a.root/folder/f'{number:04}.png') as im:
        return im.convert('RGB')
with a.output.open('wb') as f, gzip.GzipFile(fileobj=f,mode='wb',mtime=0) as out:
    out.write(b'AMT1')
    from PIL import Image
    ground = Image.new('RGB',(384,806))
    ground.paste(read('early',42).crop((0,230,384,480)),(0,230))
    out.write(ground.tobytes())
    for x in (149,240,330,421):
        for i in (40,48,56,90):
            out.write(read('hud',i).crop((x-20,50,x+20,106)).tobytes())
    out.write(read('early',123).crop((24,300,47,316)).tobytes())
