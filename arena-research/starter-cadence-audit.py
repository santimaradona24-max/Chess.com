"""Offline sampling sensitivity, not promotion of archived frames to live gameplay."""
from collections import Counter
import re
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import numpy as np

WIDTH,HEIGHT=384,345
def sweep(root,stem,adjacent):
    original=[l.split('\t') for l in (root/(stem+'.tsv')).read_text().splitlines() if not l.startswith('#')]
    pictures=np.memmap(root/(stem+'.rgb'),dtype=np.uint8,mode='r').reshape(-1,HEIGHT,WIDTH,3)
    assert len(original)==len(pictures)
    band=[img[50:155,42:133].astype(np.int16) for img in pictures]
    # Each candidate stream starts from one phase and independently recomputes
    # the actor-band motion from samples that it would actually have taken.
    with TemporaryDirectory() as temp:
        for stride in range(2,8):
            gates=Counter()
            ages=[]
            for phase in range(stride):
                prev=None
                rows=[]
                for k in range(phase,len(original),stride):
                    cols=original[k].copy()
                    cols[0]='0'
                    adjacent_count=int(cols[22])
                    cols[22]='0'
                    if prev is not None and cols[7]=='1' and original[prev][7]=='1':
                        delta=np.abs(band[k]-band[prev]).sum(axis=2)
                        motion=int(np.count_nonzero(delta>32))
                        cols[22]=str(min(motion,adjacent_count) if adjacent else motion)
                        ages.append(int(cols[2])-int(original[prev][2]))
                    rows.append('\t'.join(cols))
                    prev=k
                name=Path(temp)/'cadence_phase.tsv'
                name.write_text('\n'.join(rows)+'\n')
                stdout=subprocess.check_output(['java','-cp',str(root/'lab'/'host'),'ArchiveFusionProbe',str(name)],text=True)
                assert 'LAB_MARKER' not in stdout
                if stem=='B':
                    marks=re.findall(r'floor-only historical receipt at (\d+) ms',stdout)
                    if marks:print('  phase',phase,','.join(marks))
                for key,count in re.findall(r'([A-Z_]+)=(\d+)',stdout.splitlines()[-1]):
                    gates[key]+=int(count)
            print(stem,'step',stride,'medianMs',round(float(np.median(ages))),dict(gates))

def main(root):
    for stem in 'ABC':
        print('INTERVAL MOTION ONLY');sweep(root,stem,False)
        print('INTERVAL + ADJACENT FRAME MOTION');sweep(root,stem,True)
if __name__=='__main__':
    main(Path(sys.argv[1]))
