import json,time
from pathlib import Path
import numpy as np
from PIL import Image
from arena_vision import ReplayObserver, Tracker, VerifiedMove, choose, display

root=Path('evidence');root.mkdir(exist_ok=True)
templates={
    'tank-test':np.ones((12,14),dtype=bool),
    'support-test':np.array([[abs(x-6)+abs(y-6)<=6 for x in range(13)] for y in range(13)]),
    'flank-test':np.array([[x<3 or y>=10 for x in range(12)] for y in range(13)]),
}
template_variants=lambda mask,flip: np.flip(mask,axis=1) if flip else mask
height,width=128,126
ys,xs=np.indices((height,width))
base=np.zeros((height,width,3),dtype=np.uint8)
base[:]=[28,79,88]
base[(xs//7+ys//4)%2==0]=[47,101,110]
stepns=[]
frames=seqs=checks=ambiguous=0

def paint(im, mask, x, y, color):
    h,w=mask.shape
    im[y:y+h,x:x+w][mask]=color

def verified_for(tracks,now,epoch):
    group={q.key for q in tracks if q.kind in ('tank-test','support-test') and q.present and q.hits>=2}
    flank={q.key for q in tracks if q.kind=='flank-test' and q.present and q.hits>=2}
    return [
        VerifiedMove('Counter A',(4,21),4,frozenset(group),now,now+400,epoch,True),
        VerifiedMove('Counter B',(13,22),3,frozenset(flank),now+160,now+500,epoch,True),
        VerifiedMove('Mala casilla',(4,15),1,frozenset(group|flank),now,now+500,epoch,True),
        VerifiedMove('Sin prueba',(5,20),1,frozenset(group|flank),now,now+500,epoch,False)
    ]

for seed in range(2048):
    rng=np.random.default_rng(seed)
    ref=np.clip(base.astype(int)+int(rng.integers(-10,11)),0,255).astype(np.uint8)
    mirror=seed%2
    tr=Tracker()
    det=ReplayObserver(ref,templates)
    same={}
    for j in range(8):
        at=100*j+(seed%47)+4
        a=ref.copy()
        off=int(rng.integers(-1,2))
        moves=[('tank-test',20,26+j*4),('support-test',27,7+j*4),('flank-test',86,27+j*3)]
        hue=(int(rng.integers(159,245)),int(rng.integers(41,105)),int(rng.integers(30,100)))
        for name,x,y in moves:
            if mirror:x=width-x-14
            paint(a,templates[name],x+off,y,hue)
        # Off-palette ally and sparse red speckles must not become rival tracks.
        paint(a,templates['support-test'],52,70,(57,130,212))
        a[95+rng.integers(0,14),50+rng.integers(0,24)]=[220,45,30]
        t0=time.perf_counter_ns()
        ds=det.observe(a)
        tracks=tr.update(ds,at,seed)
        stepns.append(time.perf_counter_ns()-t0)
        frames+=1
        assert {q.kind for q in ds}==templates.keys() and len(ds)==3,(seed,j,ds)
        f={q.kind:q.key for q in tracks if q.present}
        assert not same or same==f,(seed,j,same,f)
        same=f
        opts=verified_for(tracks,at,seed)
        selected=choose(tracks,opts,[q.card for q in opts],7,at,seed,102)
        if j==0:
            assert not selected
            continue
        assert [q.card for q in selected]==['Counter A','Counter B'],(seed,j,selected,tracks)
        assert len(choose(tracks,opts,[q.card for q in opts],6,at,seed,102))==1
        assert not choose(tracks,opts,[q.card for q in opts],7,at+1,seed,102)
        ring=display(a,selected[0],at,seed,True)
        assert np.any(ring!=a)
        assert np.array_equal(display(a,selected[1],at,seed,True),a)
        assert np.array_equal(display(a,selected[0],at+401,seed,True),a)
        assert np.array_equal(display(a,selected[0],at,seed+1,True),a)
        assert np.array_equal(display(a,selected[0],at,seed,False),a)
        checks+=8
        if seed==0 and j==4:
            Image.fromarray(ring).save(root/'synthetic-two-lane-plan.png')
            Image.fromarray(a).save(root/'synthetic-input.png')
    # The same red color with a merged silhouette cannot certify a deployment.
    m=ref.copy()
    paint(m,templates['tank-test'],22,40,(210,64,60))
    paint(m,templates['tank-test'],32,45,(210,64,60))
    ds=det.observe(m)
    assert len(ds)==1 and ds[0].kind is None,(seed,ds)
    ts=tr.update(ds,at+101,seed)
    assert all(not t.present or t.hits<2 for t in ts)
    assert not choose(ts,verified_for(ts,at+101,seed),['Counter A','Counter B'],7,at+101,seed,102)
    assert tr.update(ds,at,seed)==()
    ambiguous+=1
    seqs+=1

ns=sorted(stepns)
result=dict(synthetic_sequences=seqs,pixel_frames=frames,assertions_after_confirmation=checks,
            rejected_merged_frames=ambiguous,p95_host_ms=round(ns[int(len(ns)*.95)]/1_000_000,3),
            constraints=['No live team recognition','Counter options are oracle-labeled fixtures',
            'Threats are abstract test silhouettes, not Clash Royale cards','No Android overlay or real-device result'])
(root/'summary.json').write_text(json.dumps(result,indent=2)+'\n')
print(json.dumps(result))
