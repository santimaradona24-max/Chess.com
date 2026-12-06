"""Synthetic defensive geometry, separate from the 1-D tactics benchmark."""
from dataclasses import dataclass,replace
from itertools import product

LANES=(-3,3)
COST=3
@dataclass(frozen=True)
class Attacker:
    uid:int
    x:int
    y:int
    lane:int
    hp:int
    damage:int
    family:str='tower_targeter' # tower_targeter, ground, flying, flying_tower_targeter, spell
    range:int=1

@dataclass(frozen=True)
class Post:
    x:int
    y:int
    hp:int=180
    lifetime:int=8

@dataclass(frozen=True)
class Lure:
    x:int
    y:int
    hp:int
    strikes:int
    reach:int=1
    flight:bool=False

LURES={'señuelo':(2,115,0,1,False),
       'tanque':(5,290,0,1,False),
       'cuerpo a cuerpo':(3,165,37,1,False),
       'apoyo aéreo':(3,135,32,2,True)}

@dataclass(frozen=True)
class ArenaState:
    attackers:tuple[Attacker,...]
    hp:tuple[int,int]=(350,350)
    stock:int=5
    post:Post|None=None
    step:int=0
    lure:Lure|None=None

def legal(s,x,y):
    return (type(x) is int and type(y) is int and -4<=x<=4 and 1<=y<=5
            and s.stock>=COST and s.post is None and s.lure is None and all((u.x,u.y)!=(x,y) for u in s.attackers)
            and (x,y) not in ((-3,5),(3,5)) and min(s.hp)>=0 and any(s.hp))

def place(s,x,y):
    if not legal(s,x,y):raise ValueError('casilla o elixir no válidos')
    return replace(s,stock=s.stock-COST,post=Post(x,y))

def send_lure(s,x,y,kind):
    if kind not in LURES:raise ValueError('perfil desconocido')
    cost,hp,dmg,reach,flight=LURES[kind]
    if s.stock<cost or not legal(replace(s,stock=max(COST,s.stock)),x,y):
        raise ValueError('casilla o elixir no válidos')
    return replace(s,stock=s.stock-cost,lure=Lure(x,y,hp,dmg,reach,flight))

def distance(a,b):
    return abs(a[0]-b[0])+abs(a[1]-b[1])

def post_target(u,post,tower):
    if post is None or u.family not in ('tower_targeter','ground','flying_tower_targeter') or u.y<0:
        return False
    point=(u.x,u.y);target=(post.x,post.y)
    # Model chooses a nearer reachable structure; ties preserve existing lane.
    return (distance(point,target)<=5 and distance(point,target)<distance(point,tower))

def lure_target(u,lure,tower):
    if lure is None or lure.hp<=0 or u.y<0:return False
    if u.family not in ('ground','ranged','flying'):return False
    if lure.flight and u.family=='ground':return False
    d=distance((u.x,u.y),(lure.x,lure.y))
    return d<=5 and d<distance((u.x,u.y),tower)

def move_lure(lure,active):
    if lure is None:return None,{}
    strikeable=[u for u in active if u.family!='spell'
                and (lure.flight or u.family not in ('flying','flying_tower_targeter'))]
    if lure.strikes>0 and strikeable:
        target=min(strikeable,key=lambda u:(distance((lure.x,lure.y),(u.x,u.y)),u.uid))
        dest=(target.x,target.y)
        d=distance((lure.x,lure.y),dest)
        if d<=lure.reach:return lure,{target.uid:lure.strikes}
        if target.y>=0 and d<=5:return toward(lure,*dest),{}
    # A tank without an eligible target keeps walking; it is not a fixed structure.
    if 0<lure.y and abs(lure.x)<3:
        return replace(lure,x=lure.x+(1 if lure.x>=0 else -1)),{}
    return replace(lure,y=lure.y-1),{}

def toward(u,x,y):
    dx=x-u.x;dy=y-u.y
    if u.y<0:x=u.x;dx=0
    # Set back to the bridge corridor before crossing into the defender's half.
    if dx and abs(dx)>=abs(dy):return replace(u,x=u.x+(1 if dx>0 else -1))
    if dy:return replace(u,y=u.y+(1 if dy>0 else -1))
    return u

def advance(s):
    hp=list(s.hp);post=s.post;lure=s.lure
    alive=[u for u in s.attackers if u.hp>0]
    # Tower attacks use the same pre-tick state. Distinct towers may focus one target.
    hits={u.uid:0 for u in alive}
    for i,lane in enumerate(LANES):
        near=[u for u in alive if u.family!='spell' and distance((u.x,u.y),(lane,5))<=3]
        if hp[i]>0 and near:
            victim=min(near,key=lambda u:(distance((u.x,u.y),(lane,5)),u.uid))
            hits[victim.uid]+=38
    active=[replace(u,hp=u.hp-hits[u.uid]) for u in alive if u.hp>hits[u.uid]]
    next_lure,extra=move_lure(lure,active)
    remaining=[];structure_damage=0;lure_damage=0
    for u in active:
        i=LANES.index(u.lane)
        if u.family=='spell':
            hp[i]-=u.damage
            continue
        dest=(u.lane,5)
        pull=post_target(u,post,dest)
        pulled_by_lure=lure_target(u,lure,dest)
        if pull:dest=(post.x,post.y)
        if pulled_by_lure:dest=(lure.x,lure.y)
        if distance((u.x,u.y),dest)<=u.range:
            if pulled_by_lure:lure_damage+=u.damage
            elif pull:structure_damage+=u.damage
            else:hp[i]-=u.damage
            remaining.append(u)
        else:
            remaining.append(toward(u,*dest))
    if post:
        post=replace(post,hp=post.hp-structure_damage,lifetime=post.lifetime-1)
        if post.hp<=0 or post.lifetime<=0:post=None
    remaining=tuple(replace(u,hp=u.hp-extra.get(u.uid,0)) for u in remaining if u.hp>extra.get(u.uid,0))
    if next_lure:
        next_lure=replace(next_lure,hp=next_lure.hp-lure_damage)
        if next_lure.hp<=0 or next_lure.y<0:next_lure=None
    return replace(s,hp=tuple(max(0,x) for x in hp),attackers=remaining,post=post,lure=next_lure,step=s.step+1)

def run(s,ticks=10):
    for _ in range(ticks):
        s=advance(s)
        if not any(s.hp):break
    return s

def grade(s):
    return (sum(v>0 for v in s.hp),sum(s.hp),s.stock)

def pick(s,central):
    opts=[None]+[(x,y) for x,y in product((-3,-1,0,1,3) if central else LANES,(1,2,3,4)) if legal(s,x,y)]
    result=max(((grade(run(place(s,*a) if a else s)),a) for a in opts),
               key=lambda pair:pair[0])
    return result

def from_screen(side,x,y):
    """Normalize absolute synthetic court coordinates to the defender's view."""
    if side not in (0,1):raise ValueError('invalid side')
    return (x,y) if side==0 else (-x,-y)

def pick_troops(s,include_lures,center_lures=True):
    options=[None]
    for x,y in product((-3,-1,0,1,3),(1,2,3,4)):
        if legal(s,x,y):
            options.append(('edificio',x,y,place(s,x,y)))
        if include_lures and (center_lures or x in LANES):
            for kind in LURES:
                try:q=send_lure(s,x,y,kind)
                except ValueError:continue
                options.append((kind,x,y,q))
    def evaluate(action):
        return grade(run(action[3] if action else s))
    action=max(options,key=evaluate)
    return evaluate(action),action[:3] if action else None
