"""Experimental replay analysis, not an Android build or a game client."""
from dataclasses import dataclass
from fractions import Fraction as F

@dataclass(frozen=True)
class Range:
    low: F
    high: F

    def __post_init__(self):
        if not 0 <= self.low <= self.high <= 10:
            raise ValueError("Invalid elixir range")

    def gain(self, low, high):
        return Range(min(10, self.low + low), min(10, self.high + high))

    def spend(self, low, high):
        if self.high < low:
            return None  # Data insufficient, don't silently clamp and claim exactness.
        return Range(max(0, self.low - high), self.high - low)

@dataclass(frozen=True)
class Event:
    id: str
    ms: int
    kind: str  # confirmed play, ability, uncertain spend, gain or discontinuity
    low: int = 0
    high: int = 0
    card: str = ""
    order: int = 0  # Explicit order for events with the same timestamp.

class Replay:
    def __init__(self, initial: Range, phases: tuple[tuple[int, F], ...], cycle_length=4):
        if not phases or phases[0][0] != 0 or any(t < 0 or r < 0 for t,r in phases):
            raise ValueError("Missing a valid rule set")
        if any(b[0] <= a[0] for a,b in zip(phases,phases[1:])) or cycle_length < 1:
            raise ValueError("Unordered phase transitions or invalid cycle")
        self.initial = initial
        self.phases = phases
        self.cycle_length = cycle_length
        self.events = {}

    def add(self, event):
        if event.kind not in {'play','ability','spend','gain','gap','sync'} or not (
            event.id and event.ms >= 0 and event.order >= 0 and 0 <= event.low <= event.high <= 10
        ) or (event.kind == 'play' and not event.card):
            raise ValueError("Invalid replay event")
        if self.events.get(event.id, event) != event:
            raise ValueError("Conflicting event ID")
        if any(x.id != event.id and (x.ms,x.order)==(event.ms,event.order) for x in self.events.values()):
            raise ValueError("Same timestamp requires distinct observed order")
        self.events[event.id] = event

    def regen(self, start, stop):
        out = F(0)
        boundaries = [t for t,_ in self.phases] + [stop]
        for (_,r),a,b in zip(self.phases,boundaries,boundaries[1:]):
            out += F(max(0, min(stop,b)-max(start,a)),1000)*r
        return out

    def at(self, now):
        if now < 0:
            raise ValueError("Negative match time")
        state = self.initial
        clock = 0
        turn = 0
        last_play = {}
        issues = []
        for e in sorted((x for x in self.events.values() if x.ms <= now),key=lambda x: (x.ms,x.order)):
            generated = self.regen(clock,e.ms)
            clock = e.ms
            state = state.gain(generated,generated)
            if e.kind == 'gap':
                state = Range(F(0),F(10))
                last_play.clear()
                issues.append(e.id)
            elif e.kind == 'sync':
                state = Range(F(e.low),F(e.high))
            elif e.kind == 'gain':
                state = state.gain(e.low,e.high)
            else:
                next_state = state.spend(e.low,e.high)
                if next_state is None:
                    state = Range(F(0), F(10))
                    last_play.clear()
                    issues.append(e.id)
                else:
                    state = next_state
                if e.kind == 'play':
                    turn += 1
                    last_play[e.card] = turn
                elif e.kind == 'spend':
                    # Could have been a card or an ability; don't assert an exact cycle.
                    last_play.clear()
        delta=self.regen(clock,now)
        return state.gain(delta,delta), {
            card: max(0, self.cycle_length-(turn-index)) for card,index in last_play.items()
        }, tuple(issues)
