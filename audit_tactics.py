from tactics_sim import *
def greedy(s,side):
    return max(candidates(s,side),key=lambda a:score(s,roll(s,side,a,horizon=7),side))

def run():
    r=Random(20261205)
    for mode in ('aleatorio','greedy'):
        wins=draws=losses=0
        for _ in range(6):
            decks=[list(DECK),list(DECK)]
            for deck in decks:r.shuffle(deck)
            for side in (0,1):
                cycle=[None,None]
                cycle[side],cycle[1-side]=map(tuple,decks)
                s=State(cycle=tuple(cycle),elixir=(10,10))
                for _ in range(32):
                    ours=choose(s,side)[0]
                    rival=greedy(s,1-side) if mode=='greedy' else r.choice(list(candidates(s,1-side)))
                    s=step(s,(ours,rival) if side==0 else (rival,ours))
                    if min(s.hp)==0:break
                ours=sum(s.hp[side*2:side*2+2])
                theirs=sum(s.hp[(1-side)*2:(1-side)*2+2])
                wins+=ours>theirs;draws+=ours==theirs;losses+=ours<theirs
        print(f'{mode}: {wins}G {draws}E {losses}P de 12')
if __name__=='__main__':run()
