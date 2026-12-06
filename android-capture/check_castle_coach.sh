#!/usr/bin/env bash
# Reproduce the recorded coaching path and prepare the banks from independent early frames.
set -euo pipefail
cd "$(dirname "$0")/.."
R="${ARENA_RUNTIME:-$(cd ../.arena-runtime && pwd)}"
: "${ARENA_CASTLE_CLIP:=$R/source/kzmtrkqn9m2f1.mp4}"
D="${ARENA_COACH_WORK:-$R/castle-coach}"
L="$D/classes"
mkdir -p "$L" "$D/evidence"
F="$(mktemp -d "$D/source-frames.XXXXXX")"
ffmpeg -hide_banner -loglevel error -y -threads 2 -i "$ARENA_CASTLE_CLIP" -vf 'fps=4,scale=384:806' -threads 1 "$F/%04d.png"
java -jar "$R/ecj.jar" -source 8 -target 8 -proc:none -d "$L" \
  android-vision/src/org/arena/vision/{LocalAnchor,ArenaAtlas,CastleGiant,MeasuredPlacement}.java \
  android-vision/src/org/arena/hand/CardArt.java \
  android-capture/src/org/arena/capture/{PlayerHud,HudEvidence,SpendEvidence,CastleCoach,CastleQuickHand,AdviceLatch,AdviceScreenPoint}.java \
  android-capture/test/{CastleCoachReplay,AdviceLatchTest,AdviceScreenPointTest,CastleHudCrops,HudCacheTest}.java
python android-vision/castle_input.py "$F" | java -cp "$L" org.arena.capture.CastleHudCrops | python android-vision/castle_save_hud.py "$D/hud"
python android-vision/castle_assets.py "$F" "$D"
python android-vision/castle_hud_banks.py "$R/hud-lab" "$D"
java -cp "$L" org.arena.capture.AdviceLatchTest
java -cp "$L" org.arena.capture.AdviceScreenPointTest
python android-vision/castle_input.py "$F" | java -cp "$L" org.arena.capture.CastleCoachReplay "$D" "$R/capture-assets" quick > "$D/evidence/replay.txt"
python android-vision/coach_controls_input.py "$R" | java -cp "$L" org.arena.capture.CastleCoachReplay "$D" "$R/capture-assets" quick foreign | tee "$D/evidence/foreign.txt"
python android-vision/castle_self_overlay_input.py "$F" | java -cp "$L" org.arena.capture.CastleCoachReplay "$D" "$R/capture-assets" quick > "$D/evidence/self-overlay.txt"
python - "$D/hud/0062.png" <<'PY' | java -cp "$L" org.arena.capture.HudCacheTest "$D/hud-three.bin.gz"
from PIL import Image
import sys
sys.stdout.buffer.write(Image.open(sys.argv[1]).convert('RGB').tobytes())
PY
grep '^ACTION\|^Holdout' "$D/evidence/replay.txt"
