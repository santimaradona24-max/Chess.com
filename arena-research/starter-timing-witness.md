# Starter replay timing witness, not live advice validation

Tested five genuine historical Arena 1 TV replays using four capture cadences (200, 300, 380 and 500 ms of game time), four phase offsets per cadence, and scene-level visual review. The 80 trials share five source encounters and are not 80 independent matches. References are pinned in `real-replay-witnesses.json`. The footage stays outside the repository and APK.

- Mixed right-lane Giant and Minions: appearance plus two movement observations arrived 2.06–2.39 game seconds before the first visually observed Mini P.E.K.K.A. deployment in all 16 cadence/phase trials. A generic bridge-zone comparator arrived later than the deployment or had no observation.
- Isolated early left-lane Giant: the defending player used Goblin Cage. There was no observed Mini placement to use as a comparison point.
- The 13.50–13.83 second interval in the late left-lane case is time before a deliberately late human deployment, not a measured improvement.
- All 80 tested sequences obtained a typed observation on the designated lane. This is not evidence that the app generated an actionable defense, that the Mini was playable earlier, or that a given tile was legal. Replay clock conversion and visual anchor scaling are approximate. The generic comparator is not a precise emulation of the Android implementation.

With the pinned videos in `public-replays/`, run `python public-replays/extract_actor_frames.py`, then `python public-replays/measure_starter_lead.py` from this folder to recreate the compact JSON. Requires FFmpeg, Pillow and NumPy.
