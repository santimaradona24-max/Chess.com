from collections import Counter
from itertools import product
from match100 import target_policy,PACKS
from tactical_audit import propose
from predicts import opposite_pressure
from tactics_sim import *
def play(s,side,lane,force):
    start=s
    old=propose(s,side,('Gigante',))[0]
    candidate=opposite_pressure(s,side,lane,'Gigante') if force else None
    for i in range(12):
        a=(candidate or old) if i==0 else propose(s,side,('Gigante',))[0]
        b=target_policy(s,1-side,'Tanque pesado')
        s=step(s,(a,b) if not side else (b,a))
    health=sum(s.hp[2*side:2*side+2])-sum(s.hp[2*(1-side):2*(1-side)+2])
    return health,candidate is not None and candidate!=old
records=Counter()
for side,lane,reserve,threat in product((0,1),(0,1),(12,16,20),('fondo','encima')):
    x=(10 if threat=='fondo' else 3)
    if side:x=N-x
    cycles=(DECK,PACKS['Tanque pesado']) if not side else (PACKS['Tanque pesado'],DECK)
    stock=(reserve,5) if not side else (5,reserve)
    s=State(units=(unit(1-side,lane,x,'Gigante'),),elixir=stock,cycle=cycles)
    base,_=play(s,side,lane,False);new,change=play(s,side,lane,True)
    records[threat,'cambia']+=change
    records[threat,'mejora' if new>base else 'empeora' if new<base else 'igual']+=1
print(dict(records))
