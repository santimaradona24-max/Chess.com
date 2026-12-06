from itertools import product
import sys
from collections import Counter
from match100 import PACKS,target_policy,DECK
from tactics_sim import *
from tactical_audit import propose
from two_phase import search

def arenas():
    stress='stress' in sys.argv
    for side,mirror,mana,hp,kind in product((0,1),(0,1),(6,12,18),((55,155) if stress else (180,400)),('aire','tierra')):
        deck=tuple(DECK)
        c=tuple((deck,PACKS['Doble presión']) if side==0 else (PACKS['Doble presión'],deck))
        local=[700,700];local[mirror]=hp
        towers=tuple(local+[700,700] if side==0 else [700,700]+local)
        x,y=(1,3) if stress else (3,5)
        if side:x,y=N-x,N-y
        troops=(unit(1-side,mirror,x,'Caballero'),unit(1-side,1-mirror,y,'Esbirros' if kind=='aire' else 'Duendes'))
        yield side,kind,State(towers,troops,((mana,6) if side==0 else (6,mana)),c)

def experiment(st,side,version):
    s=st
    seen=[]
    for t in range(8):
        a=propose(s,side,seen)[0] if version=='guard' else search(s,side,seen,version).first
        b=target_policy(s,1-side,'Doble presión')
        if b.card:seen.append(b.card)
        s=step(s,(a,b) if side==0 else (b,a))
        if any(s.hp[i]==s.hp[i+1]==0 for i in (0,2)):break
    surv=s.hp[2*side:2*side+2]
    return sum(h>0 for h in surv),sum(surv),sum(st.hp[side*2:side*2+2])-sum(surv)
def main():
    outcomes=Counter()
    for side,kind,s in arenas():
        base=experiment(s,side,'guard')
        new=experiment(s,side,'rescue' if 'rescue' in sys.argv else 'defense')
        tag='mejor' if new[:2]>base[:2] else 'peor' if new[:2]<base[:2] else 'igual'
        outcomes[kind,tag]+=1
        outcomes['Global',tag]+=1
        outcomes['Global','torres base']+=base[0]
        outcomes['Global','torres nuevas']+=new[0]
    print(dict(outcomes))
if __name__=='__main__':main()
