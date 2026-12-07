# Arena inicial: registrar la geometría sin copiar una jugada de TV

A map coordinate, an animation's origin, and the place where a player tapped
are not the same measurement. This offline check only compares fixed art.
It does not make any path or trigger executable in Arena.

## Independent horizontal check

- Three recorded Starter player frames, normalized to 384×806 with the exact
  Arena atlas/viewport path, all had visible plank edges x=[61,98,284,322].
  Frames used were banner-free (video times 49.000, 19.500, and 10.000 s).
- Six hash-verified July 2026 Arena 1 replay files, sampled at video t=2,3,4,5,6
  and resized to 384×854. The bridge-color check rejected all twelve
  t=2 and t=3 intro samples; it accepted all eighteen t=4–6 samples.
  Their median edges were x=[60,97,284,323].
- Fitting the four edge medians gives xTV=1.00689756×xPlayer−1.569158.
  Cross-view edge mean absolute error was 0.426 px. The largest deviation
  was 5.652 px on an early partly occluded bridge; one detected extent
  is not enough for a safe frame-level registration.
- Independently withheld Princess Tower roof patches (no bridge pixels):
  all 108 comparisons (3×18×2) matched above 0.90; lowest correlation 0.909,
  best displacement x in [−1,0] and y=0 around the prior sampled y transform.
  The cross-view x-fit error against the roof displacement was 0.373 px
  mean, 1.010 px max. These are correlated observations from six replays and
  three player scenes, not 108 different games.

The previously measured vertical fit in these normalized views was
yTV≈1.085526×yPlayer+82.638, approximately 0.79 px mean on the held lower
seam. The tested stable region is the central boards of these recordings,
including the two fixed Princess roofs while standing. This does not validate
changes of angle, different arena skins, other devices, tower-loss rules,
animations or dragging.

## Why not copy a placement

For example, the July right-bridge Mini P.E.K.K.A. **stopwatch center**
(306,492) would project to about (305.46,377.11) in the player reference.
That narrows the visible area. The watch is drawn above a troop, its offset can
vary with animation and perspective, and the watched slot plus tower ownership
must match. It does not tell us the original touch center or whether the same
tile is accepted today. Another witness in a different defensive sequence
was already after a tower took damage. Never assign a recommendation or infer
optimality from this conversion.

Reproduce with `public-replays/starter_view_transfer.py`, the local-only
board dumps produced by `ForegroundBoardProbe.java` and the six replay
paths/SHAs in `real-replay-witnesses.json`. Give one `--player <csv> <rgb>
<ms>` per local frame and `--tv <384x854-png> ...`. Keep the protected source
replays, names and frame dumps out of source control.
