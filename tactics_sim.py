"""Toy 1v1 testbed; all combat rates and sky/ground physics are synthetic."""
from dataclasses import dataclass,replace
from random import Random

@dataclass(frozen=True)
class Card:
    cost:int
    hp:int
    damage:int
    reach:int=1
    speed:int=1
    air:bool=False
    targets_air:bool=False
    tower_only:bool=False

CARDS={
 'Caballero':Card(3,250,46), 'Arqueras':Card(3,145,35,3,1,False,True),
 'Gigante':Card(5,390,70,tower_only=True), 'Esbirros':Card(3,140,55,1,2,True,True),
 'Flechas':Card(3,0,100,2,1,False,True), 'Duendes':Card(2,110,55,1,2),
 'Esqueletos':Card(1,56,30,1,2), 'Mosquetera':Card(4,170,62,4,1,False,True),
}
DECK=('Caballero','Arqueras','Gigante','Esbirros','Flechas','Duendes','Esqueletos','Mosquetera')
N=12
@dataclass(frozen=True)
class Unit:
    side:int
    lane:int
    x:int
    card:str
    hp:int

@dataclass(frozen=True)
class State:
    hp:tuple=(700,700,700,700)
    units:tuple=()
    elixir:tuple=(8,8)  # expressed in half elixir
    cycle:tuple=(DECK,DECK)
    time:int=0

@dataclass(frozen=True)
class Action:
    card:str
    lane:int
    x:int
    def display(self):
        if not self.card:return 'Esperar'
        return f'{self.card} · '+('izquierda' if self.lane==0 else 'derecha')+f' · posición {self.x}/{N}'

WAIT=Action('',0,0)
def unit(side,lane,x,name):
    return Unit(side,lane,x,name,CARDS[name].hp)

def candidates(s,side):
    yield WAIT
    for name in s.cycle[side][:4]:
        c=CARDS[name]
        if c.cost*2>s.elixir[side]:continue
        for lane in (0,1):
            if c.hp:
                for x in ((2,5) if side==0 else (N-2,N-5)):
                    yield Action(name,lane,x)
            else:
                xs={N if not side else 0}
                xs.update(u.x for u in s.units if u.side!=side and u.lane==lane)
                for x in sorted(xs):yield Action(name,lane,x)

def legal_action(s,side,a):
    if a in candidates(s,side):return True
    # A predicted spell may target a valid ground coordinate before a unit is there.
    c=CARDS.get(a.card)
    return bool(c and not c.hp and a.card in s.cycle[side][:4] and 2*c.cost<=s.elixir[side]
                and a.lane in (0,1) and isinstance(a.x,int) and 0<=a.x<=N)

def step(s, moves):
    if len(moves)!=2:raise ValueError('Two sides required')
    hp=list(s.hp);units=list(s.units);stock=list(s.elixir);cycle=list(s.cycle)
    spawned=[];spells=[]
    for side,a in enumerate(moves):
        if not legal_action(s,side,a):raise ValueError('Illegal move')
        if not a.card:continue
        c=CARDS[a.card]
        stock[side]-=2*c.cost
        cycle[side]=tuple(x for x in cycle[side] if x!=a.card)+(a.card,)
        if c.hp:spawned.append(unit(side,a.lane,a.x,a.card))
        else:spells.append((side,a,c))
    units.extend(spawned);damage=[0]*len(units);next_x=[u.x for u in units]
    for side,a,c in spells:
        for i,u in enumerate(units):
            if u.side!=side and u.lane==a.lane and abs(u.x-a.x)<=c.reach:
                damage[i]+=c.damage
        tower=N if side==0 else 0
        if abs(a.x-tower)<=c.reach:hp[(1-side)*2+a.lane]-=c.damage//3
    # Spell damage resolves before troop attacks; no ghost attacks after a lethal spell.
    live=[i for i,u in enumerate(units) if u.hp>damage[i]]
    troop_damage=[0]*len(units)
    tower_hp=tuple(hp)  # same post-spell state for decisions from both sides
    for side in (0,1):
        goal=N if side==0 else 0
        own=0 if side==0 else N
        for lane in (0,1):
            inbound=[i for i in live if units[i].side!=side and units[i].lane==lane and abs(units[i].x-own)<=4]
            if tower_hp[2*side+lane]>0 and inbound:
                i=min(inbound,key=lambda j:(abs(units[j].x-own),j))
                troop_damage[i]+=44
        for i in live:
            u=units[i]
            if u.side!=side:continue
            c=CARDS[u.card]
            targets=[j for j in live if units[j].side!=side and units[j].lane==u.lane and abs(units[j].x-u.x)<=c.reach
                     and (not CARDS[units[j].card].air or c.targets_air)]
            if targets and not c.tower_only:
                j=min(targets,key=lambda j:(abs(units[j].x-u.x),j))
                troop_damage[j]+=c.damage
            elif tower_hp[(1-side)*2+u.lane]>0 and abs(goal-u.x)<=c.reach:
                hp[(1-side)*2+u.lane]-=c.damage
            elif tower_hp[(1-side)*2+u.lane]>0:
                next_x[i]=u.x+(1 if side==0 else -1)*min(c.speed,abs(goal-u.x))
    for i,v in enumerate(troop_damage):damage[i]+=v
    units=[replace(u,x=next_x[i],hp=u.hp-damage[i]) for i,u in enumerate(units) if u.hp>damage[i]]
    return State(tuple(max(0,x) for x in hp),tuple(units),tuple(min(20,v+1) for v in stock),tuple(cycle),s.time+1)

def score(before,after,side):
    ours=tuple(range(2*side,2*side+2));theirs=tuple(range(2*(1-side),2*(1-side)+2))
    dealt=sum(before.hp[i]-after.hp[i] for i in theirs)
    lost=sum(before.hp[i]-after.hp[i] for i in ours)
    crowns=sum(before.hp[i]>0 and after.hp[i]==0 for i in theirs)
    conceded=sum(before.hp[i]>0 and after.hp[i]==0 for i in ours)
    own=0 if side==0 else N
    exposed=sum(u.hp/(24+6*abs(u.x-own)) for u in after.units if u.side!=side)
    return 1.7*dealt-2.4*lost+850*crowns-1250*conceded-exposed+3*(after.elixir[side]-after.elixir[1-side])

def roll(s,side,action,reply=WAIT,horizon=10):
    for i in range(horizon):
        moves=[WAIT,WAIT]
        if i==0:moves[side]=action;moves[1-side]=reply
        s=step(s,moves)
    return s

def choose(s,side,conservative=True):
    # Compare each candidate to every legal single reply in the assumed enemy hand.
    options=list(candidates(s,side));enemy=1-side
    counter=list(candidates(s,enemy))
    threats=counter
    result=[]
    own=range(2*side,2*side+2)
    enemy_towers=range(2*enemy,2*enemy+2)
    if any(u.side==enemy for u in s.units):
        empty=roll(s,side,WAIT)
        present_pressure=any(s.hp[i]>empty.hp[i] for i in own)
    else:
        present_pressure=False
    for a in options:
        outcomes=[roll(s,side,a,r) for r in threats]
        scores=[score(s,o,side) for o in outcomes]
        mean=sum(scores)/len(scores)
        secure_crown=all(any(s.hp[i]>0==o.hp[i] for i in enemy_towers) for o in outcomes)
        worst_lost=max(sum(s.hp[i]-o.hp[i] for i in own) for o in outcomes)
        penalty=worst_lost*2.5 if conservative and present_pressure and not secure_crown else 0
        result.append((.6*min(scores)+.4*mean-penalty,a))
    value,a=max(result,key=lambda x:(x[0], x[1]==WAIT))
    return a,value

def scenarios():
    return {
        'captura':State((1400,1400,280,280),(
            unit(1,0,9,'Duendes'),unit(1,0,8,'Esqueletos')),
            (16,8)),
        'aéreo derecha':State(units=(unit(1,1,5,'Esbirros'),),elixir=(6,8)),
        'tierra izquierda':State(units=(unit(1,0,4,'Caballero'),unit(1,0,6,'Duendes')),elixir=(6,8)),
        'sin elixir':State(units=(unit(1,0,6,'Duendes'),),elixir=(2,8)),
        'elixir lleno':State(elixir=(20,8)),
        'presión doble':State((180,700,700,700),(unit(1,0,3,'Caballero'),unit(1,1,6,'Esbirros')),(6,8)),
    }

def main():
    for name,s in scenarios().items():
        a,score_=choose(s,0);played=roll(s,0,a);paused=roll(s,0,WAIT)
        print(f'{name:18s} {a.display():44s} {score_:7.2f}  torres propias {played.hp[:2]} vs esperar {paused.hp[:2]}')
    shot=scenarios()['captura']
    print('Antes de penalizar riesgo bajo presión:',choose(shot,0,conservative=False)[0].display())
    r=Random(20261205)
    wins=draws=losses=0
    for _ in range(12):
        d=list(DECK);r.shuffle(d);e=list(DECK);r.shuffle(e)
        s=State(cycle=(tuple(d),tuple(e)),elixir=(10,10))
        for i in range(32):
            a,_=choose(s,0)
            b=r.choice(list(candidates(s,1)))
            s=step(s,(a,b))
            if min(s.hp)==0:break
        diff=sum(s.hp[:2])-sum(s.hp[2:])
        wins+=diff>0;draws+=diff==0;losses+=diff<0
    print(f'12 partidas reducidas vs rival que elige al azar; por vida de torres: {wins} ganadas, {draws} empatadas, {losses} perdidas.')
if __name__=='__main__': main()
