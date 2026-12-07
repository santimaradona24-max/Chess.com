"""Audit public captured traces without treating replay coordinates as best moves."""
from hashlib import sha256
from pathlib import Path
import json, subprocess, sys
NAMES=('knight','real_ladder','scripted_ladder')
def inspect(root):
    report={}
    for name in NAMES:
        p=root/name
        ref=json.loads((p/'reference.json').read_text())
        scene=(p/'scenario.json').read_bytes()
        raw=subprocess.check_output(['zstd','-dc',str(p/'observations.jsonl.zst')])
        assert sha256(scene).hexdigest()==ref['scenario_sha256']
        assert sha256(raw).hexdigest()==ref['trace_sha256']
        frames=[json.loads(line) for line in raw.splitlines()]
        assert len(frames)==ref['observations']
        assert [f['tick'] for f in frames]==list(range(len(frames)))
        towers={e['id']:e for e in frames[0]['entities']}
        assert len(towers)==6
        latest=dict(towers);first={};hurt=0
        for f in frames:
            for e in f['entities']:
                k=e['id']
                first.setdefault(k,(f['tick'],e))
                if k in towers:
                    if e['hp']<latest[k]['hp']:hurt+=1
                    latest[k]=e
        anchors=[]
        ids={'Knight':26000000,'Tesla':27000006}
        for c in json.loads(scene)['cmd']:
            if c['ct']!=153:continue
            c=c['c']
            for label,cid in ids.items():
                if c['sel']['os']!=cid:continue
                for tick,e in first.values():
                    if e.get('row')!=label or not c['t2']<=tick<=c['t2']+5:continue
                    tolerance=505 if name=='knight' else 4
                    if abs(e['x']-c['px'])>tolerance or abs(e['y']-c['py'])>tolerance:continue
                    anchors.append(dict(troop=label,client_issue=c['t'],scheduled=c['t2'],seen=tick,
                                        x=e['x'],y=e['y'],side=e['side'],asked_x=c['px'],asked_y=c['py']))
        report[name]=dict(ticks=len(frames),tower_hp_drop_events=hurt,
                          tower_hp_loss=[towers[k]['hp']-latest[k]['hp'] for k in sorted(towers)],
                          anchored_spawns=anchors)
    assert len(report['real_ladder']['anchored_spawns'])==2
    assert len(report['knight']['anchored_spawns'])==1
    k=report['knight']['anchored_spawns'][0]
    assert (k['asked_y'],k['y'])==(14000,14500)
    return report
if __name__=='__main__': print(json.dumps(inspect(Path(sys.argv[1])),indent=2))
