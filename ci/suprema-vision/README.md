# Multi-object recognition and placement prototype

Private offline QA only. Sprite silhouettes, allegiance colors, time, legal tiles and counters in the initial corpus are controlled inputs. This is not a live-game recognizer, or a trained Clash Royale model. No Android integration or release artifacts.

The observer returns several independent candidates from RGB frames. It refuses to name merged/ambiguous objects. A bounded global association keeps stable IDs and estimates velocities. The planner requires positive current evidence, a validated tile and resource budget, and computes a first action plus optional future action without immediately showing two rings. The view only draws an actionable first step, while its validity window and geometry match. No predictions about unknown enemy cards. No release.

`bench_replay.py` scores location match and identity separately from externally annotated, pre-registered replays. It must not be tuned on the same frames used to judge it. To get genuine card/variant coverage, replace the fixture-only appearance and faction cues with trained witnesses for the game and independently label timestamps, overlapping threats, honest unknowns, placement legality and clocks. Use actual held-out replays per arena/background and Redmi physical validation.
