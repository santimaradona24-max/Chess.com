"""Localized launch policy. Evidence is frame-stamped by the caller; no input control."""
from dataclasses import dataclass
from enum import Enum
from math import isfinite


class Intent(Enum):
    DEFENSE = "defensa"
    ATTACK = "ataque"


@dataclass(frozen=True)
class ObservedCard:
    name: str
    slot: int
    price: int
    frame: int
    price_confirmed: bool


@dataclass(frozen=True)
class Place:
    x: float
    y: float
    lane: str
    ownership: str
    frame: int
    measured_and_clear: bool


@dataclass(frozen=True)
class Observation:
    frame: int
    elixir: int | None
    card: ObservedCard
    place: Place
    in_battle: bool
    dragging: bool
    # Unknown and a verified calm lane are intentionally different.
    own_left_clear: bool | None
    own_right_clear: bool | None
    opponent_target_standing: bool | None = None
    own_target_standing: bool | None = None
    friendly_pressure_lane: str | None = None
    approaching: str | None = None
    approach_lane: str | None = None
    defense_line_has_splash: bool | None = None


@dataclass(frozen=True)
class Cue:
    intent: Intent
    card: str
    slot: int
    point: tuple[float, float]
    reason: str


def choose(o: Observation) -> Cue | None:
    c, p = o.card, o.place
    if (not o.in_battle or o.dragging or o.frame < 0
            or c.frame != o.frame or p.frame != o.frame
            or not p.measured_and_clear or p.lane not in ("left", "right")
            or not (isfinite(p.x) and isfinite(p.y) and 0 < p.x < 384 and 0 < p.y < 806)
            or not c.price_confirmed or not 0 <= c.slot <= 3
            or o.elixir is None or not 1 <= c.price <= o.elixir <= 10):
        return None

    # Validated card matchups only. Unknown counter coverage is not a reason to fire.
    if (c.name == "bats" and c.price == 2 and p.ownership == "own"
            and o.approaching == "skeleton_barrel" and o.approach_lane == p.lane
            and o.own_target_standing is True and o.defense_line_has_splash is False):
        return Cue(Intent.DEFENSE, c.name, c.slot, (p.x, p.y),
                   "Intercepta el Barril de esqueletos antes de la torre.")
    if (c.name == "miner" and c.price == 3 and p.ownership == "opponent"
            and o.opponent_target_standing is True and o.elixir - c.price >= 4
            and o.friendly_pressure_lane in ("left", "right") and o.friendly_pressure_lane != p.lane
            and o.own_left_clear is True and o.own_right_clear is True
            and o.approaching is None):
        return Cue(Intent.ATTACK, c.name, c.slot, (p.x, p.y),
                   "Presioná la otra torre y conservá cuatro de elixir.")
    return None
