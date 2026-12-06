from pathlib import Path
from PIL import Image
import struct,sys
output=Path(sys.argv[1]);output.mkdir(parents=True,exist_ok=True)
source=sys.stdin.buffer
count=struct.unpack('>i',source.read(4))[0]
saved=0
for _ in range(count):
 i,valid=struct.unpack('>H?',source.read(3))
 if valid:
    raw=source.read(480*175*3)
    Image.frombytes('RGB',(480,175),raw).save(output/f'{i:04}.png')
    saved+=1
print('registered HUDs:',saved,'/',count)
