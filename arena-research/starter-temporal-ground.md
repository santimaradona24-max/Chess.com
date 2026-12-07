# Starter: why an earlier highlight is not yet a defense

Scope: offline re-decoding of three original device recordings at 12 Hz, using
the release branch's Starter atlas and own HUD. The foreground probe is
independent of the app; it is omitted from distribution. No media or
player-identifying metadata is included.

## What was measured

The probe aligns by the actual field atlas and requires two matching scene
observations plus the registered own HUD. The obvious dark modal obscures the board/HUD and is rejected in the
annotated gap. This alone does not detect every type of system UI. The
foreground threshold is the larger of 55 summed RGB units or the observed
quiet-reference variation plus 24, per pixel. A declared blank interval
trains a median reference; the tested intervals never overlap training.
Regions with at least 25% changed pixels are skipped. The features are
connected components, not identities, legal deployment cells or instructions.

| Recorded control | Reference (ms) | Judged window (ms) | Result |
|---|---:|---:|---|
| A, opening | 46750–48000 | 48083–50100 | In 25 accepted frames, 11 contained components (7 in the right lane). A difference is not necessarily a hostile actor. |
| A, threat plus own actions | 46750–48000 | 57416–58250 | Left on only 2/11 frames, right on 1/11. Exact own card selection/pitch tint is active from 57.500 to 58.583 s; another suggested placement would conflict. |
| B, early isolated left appearance | 19167–19667 | 19750–20416 | Left on 8/8; no detectable local motion. In the full 19.750–21.000 window, all 15 consecutive registered frame pairs differed by at most 32 summed RGB units per pixel on the interior normalized board, while the visible game clock held the same second. Counts are not 8 independent observations of motion. |
| B, after Android prompt | 19167–19667 | 21583–22500 | Left on only 1/7 accepted samples. |
| B, red badge by bridge | 19167–19667 | 22750–23333 | Generic bridge witness was left on 5/8 accepted frames when stepping through four 333 ms phases; foreground showed none here. This witness neither names the troop nor tells where to place a card. |
| C, held-out empty board | 8000–9000 | 10000–19000 | 96/109 accepted frames produced at least one false component; 82/109 had a right-lane component. Visual checks show water and terrain animation, not troops. Exact card-selection and bridge gates both stayed negative in all 109. |
| C, visible spell | 8000–9000 | 19167–20167 | Both lanes flagged in 13/13; none produced a moving bridge badge. |

### Second pass: clean reference, without the opening banner

Independent visual inspection of the reference contact sheets exposed overlap
with the introductory banner in clips A and C. That is not a clean reference;
the table above preserves the failed run rather than hiding the confound.
A repeat limited training to frames visibly after the banner but before play:

- A: train 48.333–49.333 s; 9/12 quiet held-out samples had false components
  at 49.417–50.416 s, three in the left lane. The two left samples in the
  first threat window did not improve.
- C: train 10.000–11.000 s; 64/96 quiet held-out samples at 11.083–19.000 s
  had false components. Forty-one flagged the left and 26 the right.
  All 13 spell samples still flagged both lanes.
- B: baseline remains already banner-free. No timing or scope change.

The conclusion holds with the clean input: animation and effects are
false evidence of card/placement suitability, but the initial 96/109 rate
must not be presented as a clean-reference estimate.

Do not ship this foreground detector, accumulate frozen frames as fresh
evidence, or assign a card from the apparent size of one red region. Even a
manually confirmed quiet reference is insufficient to suppress normal game
animation or separate spell effects. This experiment measured registered
geometry, not the renderer or intervention timing on a physical device.

## Reproduction with locally authorized footage

Compile `ForegroundBoardProbe.java` as a host helper alongside the app
revision's ArenaAtlas, LocalAnchor, CastleGiant, CastleCoach, PlayerHud,
FieldSampler, BridgeContact, SpendEvidence, StarterTactics, CastleQuickHand,
StarterSelection, MetalTactics, FreePlay and DeckDecision. Keep the private
input and outputs outside the repository. Feed normalized frames with
ffmpeg `-vf fps=12,scale=480:1093 -c:v rawvideo -threads 1 -pix_fmt rgba -f rawvideo -`
into `org.arena.capture.ForegroundBoardProbe <fixture-bank-dir> <start-ms> 12 <local-board.rgb>`,
redirecting its CSV to a local path. Use the exact published QA asset hashes
from the inspected app branch's fixture manifest. Then run:

```text
python temporal_reference_audit.py local.csv local-board.rgb \
  --reference 8000 9000 --measure 10000 19000 quiet-holdout
```

The Python requires NumPy and SciPy. It rejects frame-count mismatches and
overlap between measurement and training. To inspect the motion claim, use `--differences FROM_MS TO_MS` to count pixels exceeding 32 summed RGB
difference between consecutive accepted samples; do not count accepted samples
as independent movement.
