from collections import Counter
from itertools import product
from predicts import *
from tactics_sim import State,DECK,unit,step

def run_branch(incoming, own_unit, friendly_x):
    # This is an analogue for a predictive spell. It is not Pedro's exact battle:
    # the toy model has neither Snowball displacement nor the real stat tables.
    own=('Flechas',)+tuple(c for c in DECK if c!='Flechas')
    opp=('Esqueletos',)+tuple(c for c in DECK if c!='Esqueletos')
    before=State(units=(unit(0,0,friendly_x,own_unit),),elixir=(12,10),cycle=(own,opp))
    cast=Action('Flechas',0,7)
    advance=step(before,(cast,incoming))
    react_early=step(before,(WAIT,incoming))
    target=next((u for u in react_early.units if u.side==1 and u.lane==0 and u.card=='Esqueletos'),None)
    react=Action('Flechas',0,target.x) if target else WAIT
    after=step(react_early,(react,WAIT))
    advance=step(advance,(WAIT,WAIT))
    for t in range(6):
        advance=step(advance,(WAIT,WAIT));after=step(after,(WAIT,WAIT))
    return score(before,advance,0)-score(before,after,0)

def main():
    ds=[('respuesta',Action('Esqueletos',0,7)),('otro carril',Action('Esqueletos',1,7)),('espera',WAIT)]
    setup=[(m,x) for m,x in product(('Gigante','Caballero','Esbirros'),(4,5,6))]
    for title,response in ds:
        scores=[run_branch(response,m,x) for m,x in setup]
        print(title,Counter('mejor' if s>0 else 'peor' if s<0 else 'igual' for s in scores),
              'margen mínimo y máximo',round(min(scores),2),round(max(scores),2))
    # Two fully determined contextual examples, one converting a predict and one declining.
    costs={r:run_branch(a,'Gigante',6) for r,a in ds}
    seen=[Response('demo',i,i+1,'push',0,'Esqueletos',0) for i in range(5)]
    r=decision(seen,'demo',20,'push',0,'Esqueletos',0,(0,1),costs['respuesta'],
               min(costs['otro carril'],costs['espera']),3,3)
    print('Ventana con patrón repetido en el ejemplo Gigante:',r)
    hit=run_branch(ds[0][1],'Caballero',6)
    miss=min(run_branch(response,'Caballero',6) for _,response in ds[1:])
    for label,trace in [('patrón estable',seen),('defensa que alterna',seen[:3]+[
         Response('demo',6,7,'push',0,'',0),Response('demo',7,8,'push',0,'Caballero',0)])]:
        trial=decision(trace,'demo',20,'push',0,'Esqueletos',0,(0,1),hit,miss,3,3)
        print(label,trial)
    yes=opposite_pressure(State(units=(unit(1,0,10,'Gigante'),),elixir=(20,3)),0,0,'Gigante')
    no=opposite_pressure(State(units=(unit(1,0,3,'Gigante'),),elixir=(20,3)),0,0,'Gigante')
    print('Tanque rival lejos:',yes.display() if yes else 'sin contraataque','| Tanque encima:',no)
if __name__=='__main__':main()
