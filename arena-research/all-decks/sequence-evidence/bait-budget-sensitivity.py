"""Same rival script, multiple early aim points and elixir reserves."""
import importlib,json,sys
from audit import *
m=importlib.import_module('bait-budget')
# Preserve the published scenario but vary the exact early aiming tile.
rows=[]; e=make()
original=m.cmd
for side in (0,1):
 for el in (4,5,6,7):
  v=m.trial(e,side,el,False)
  for x,y in ((4,13),(4,17),(4,21),(4,24),(8,15),(13,15),(14,6)):
   def aim(slot,owner,xx,yy):
    if owner==side and (xx,yy)==(4,18): return original(slot,owner,x,y)
    return original(slot,owner,xx,yy)
   m.cmd=aim
   a=m.trial(e,side,el,True)
   rows.append(dict(side=side,reserve=el,tile=[x,y],hp_early=a['tower_hp_ours'],
                    hp_hold=v['tower_hp_ours'],
                    second_early=next(ev for ev in a['events'] if ev['card']=='musketeer'),
                    second_hold=next(ev for ev in v['events'] if ev['card']=='musketeer')))
   m.cmd=original
assert len(rows)==56
for a in rows:
 if a['reserve']==5 and a['side']==0:print(a['tile'],a['hp_early'],a['hp_hold'])
with open(sys.argv[1],'w') as f:json.dump(rows,f,indent=2)
