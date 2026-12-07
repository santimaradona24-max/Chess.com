"""Full board sweep of spell timing, matched on the same opponent commands."""
import importlib,json,sys
from collections import Counter
m=importlib.import_module('sequence-audit')
which=('bait-after-first-visible','bait-wait-for-second')
e=m.make();count=Counter()
with open(sys.argv[1],'w') as f:
 for side in (0,1):
  for scene in (s for s in m.SCENES if s.name in which):
   wait=m.matchup(e,'arrows',side,scene)
   for y in range(32):
    for x in range(18):
     v=m.matchup(e,'arrows',side,scene,(x,y))
     assert v['foe']==wait['foe']
     count[scene.name]+=1
     if v['accepted']:count['simulated']+=1
     else:count['refused']+=1
     f.write(json.dumps(dict(side=side,scene=scene.name,cell=[x,y],run=v,wait=wait),sort_keys=True)+'\n')
assert sum(count[k] for k in which)==2304
print(json.dumps(count,sort_keys=True))
