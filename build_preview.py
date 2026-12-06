from dataclasses import asdict
from pathlib import Path
import json
from match100 import geometry
from tactics_sim import *
from timing import plan
from tactical_audit import hypotheses
from marker import cue,screen_point

def frame(p,s,reliable=True):
    m=cue(p,s,geometry(),reliable)
    units=[]
    for index,u in enumerate(s.units):
        px,py=screen_point(geometry(),.25 if not u.lane else .75,1-(u.x+.5)/(N+1))
        units.append({**asdict(u),'px':px+(index%3-1)*7,'py':py})
    return {'tick':s.time,'mark':asdict(m) if m else None,'status':p.status(s,reliable),
            'units':units,'hp':s.hp,'elixir':s.elixir[0]/2}

def main():
    scenes=[]
    for name,s in scenarios().items():
        p=plan(s,0,hypothetical=hypotheses(s,0,[u.card for u in s.units if u.side==1]))
        timeline=[frame(p,x) for x in p.predicted]
        timeline.append(frame(p,step(p.predicted[-1],(WAIT,WAIT))))
        action=next((a for a in candidates(s,1) if a.card),WAIT)
        new=step(s,(WAIT,action))
        # Position/clock from the engine, then an explicitly simulated interrupted read.
        changed=frame(p,new,reliable=(action!=WAIT))
        scenes.append({'name':name,'timeline':timeline,'changed':changed,'hand':s.cycle[0][:4],
                       'card':p.action.card,'lane':p.action.lane,'reason':p.reason})
    template=Path('preview.html.in').read_text()
    Path('audit/Clash-aro-simulador.html').write_text(template.replace('__PAYLOAD__',json.dumps(scenes,ensure_ascii=False)))
if __name__=='__main__':main()
