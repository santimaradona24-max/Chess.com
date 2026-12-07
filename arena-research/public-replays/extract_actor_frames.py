"""Make the explicitly labelled offline windows from the three publicly indexed replays."""
import hashlib,json,subprocess
from pathlib import Path
root=Path(__file__).resolve().parent
known=json.loads((root.parent/'real-replay-witnesses.json').read_text())['low_arena_sources']
cfg=[(7.0,3.35,'same'),(18.0,4.4,'right'),(17.0,5.3,'left')]
(root/'labels').mkdir(exist_ok=True)
for source,(at,span,tag) in zip(known,cfg):
 video=root/Path(source['path']).name
 with video.open('rb') as handle: digest=hashlib.file_digest(handle,'sha256').hexdigest()
 if source['sha256']!=digest:raise RuntimeError(f'replay SHA256 mismatch: {video.name}')
 subprocess.run(['ffmpeg','-loglevel','error','-ss',str(at),'-t',str(span),'-i',str(video),
                 '-vf','fps=6,scale=384:854','-threads','1','-y',str(root/'labels'/f'{tag}-%03d.png')],check=True)
