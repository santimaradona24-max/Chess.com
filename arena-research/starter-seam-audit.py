"""Research only: locate grass seams around one historical Starter tile.

Consumes aligned private RGB receipts, never draws, inspects a live application,
or treats empty-looking grass as authorization to deploy.
"""
import csv
from collections import Counter
from pathlib import Path
import sys

import numpy as np

WIDTH=384
TOP=230
HEIGHT=345

def locate(rgb):
    x_patch=rgb[384-TOP:398-TOP,85:115].astype(np.int16)
    y_patch=rgb[378-TOP:403-TOP,91:107].astype(np.int16)
    dx=np.abs(np.diff(x_patch,axis=1)).mean(axis=(0,2))
    dy=np.abs(np.diff(y_patch,axis=0)).mean(axis=(1,2))
    boundaries=[]
    for line,offset,start,end in [(dx,86,87,92),(dx,86,107,112),(dy,379,382,386),(dy,379,396,400)]:
        window=line[start-offset:end-offset+1]
        best=np.argmax(window)
        if best==0 or best==len(window)-1:
            return None
        boundaries.append((start+int(best),float(window[best])))
    # Exclude weak and spectrally flat scans; an outward search-window
    # maximum is not evidence of a cell edge.
    if any(score<4.0 for _,score in boundaries):
        return None
    left,right,top,bottom=[coordinate for coordinate,_ in boundaries]
    if not 18<=right-left<=22 or not 13<=bottom-top<=16:
        return None
    return (left,top,right,bottom)

def collect(stem):
    with stem.with_suffix('.csv').open() as f:
        rows=list(csv.DictReader(f))
    images=np.memmap(stem.with_suffix('.rgb'),dtype=np.uint8,mode='r').reshape(-1,HEIGHT,WIDTH,3)
    if len(rows)!=len(images):raise ValueError('registered sample length')
    return [(int(row['time_ms']),locate(img)) for row,img in zip(rows,images) if row['valid']=='true']

def main(root):
    for label in 'CAB':
        samples=collect(root/label)
        print(label,len(samples),Counter(box for _,box in samples).most_common(5))
        if label=='B':
            expected=next(box for time,box in samples if time==22923)
            assert expected==(89,384,109,398),expected
            left,top,right,bottom=expected
            print('22.923s geometry only',expected,'center',((left+right)/2,(top+bottom)/2))
    for fill in (0,127,255):
        assert locate(np.full((HEIGHT,WIDTH,3),fill,dtype=np.uint8)) is None
    # One synthetic rectangle confirms the coordinate conventions; an
    # obstruction deliberately erases a boundary and must not be localized.
    example=np.full((HEIGHT,WIDTH,3),60,dtype=np.uint8)
    example[384-TOP:398-TOP,89:109]=110
    assert locate(example)==(89,384,109,398),locate(example)
    example[:,100:116]=110
    assert locate(example) is None

if __name__=='__main__':
    main(Path(sys.argv[1]))
