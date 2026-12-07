#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
C="$PWD"
: "${ANDROID_HOME:?Android SDK}" "${ARENA_ECJ:?Eclipse Java compiler}" "${RUNNER_TEMP:?Temporary CI workspace}"
export ARENA_SDK="$ANDROID_HOME" ARENA_OUT="$RUNNER_TEMP/arena-capture"
export ARENA_ADB="$ANDROID_HOME/platform-tools/adb" ARENA_SERIAL=emulator-5558
export ARENA_UPDATE_PAIR="$RUNNER_TEMP/arena-update"
export ARENA_UPDATER_QA_KEY="$ARENA_OUT/qa-only.p12"
export ANDROID_AVD_HOME="$RUNNER_TEMP/arena-avds"
mkdir -p ci-out "$ANDROID_AVD_HOME"
assets="$C/ci/fixtures"
(cd "$assets"; sha256sum -c SHA256SUMS)
export ARENA_ATLAS_DIR="$assets/atlas" ARENA_CASTLE_GIANT_BANK="$assets/castle-giant.bin"
export ARENA_CASTLE_QUICK_BANK="$assets/castle-quick-hand.bin" ARENA_COACH_REPLAY_DIR="$assets/frames"
export ARENA_METAL_TACTICS_BANK="$assets/metal-tactics.bin.gz" ARENA_METAL_REPLAY_DIR="$assets/metal-frames"
export ARENA_STARTER_BANK_DIR="$assets/starter/bank" ARENA_STARTER_REPLAY_DIR="$assets/starter/frames"
export ARENA_STARTER_REDMI_REPLAY_DIR="$assets/starter/redmi-frames"
export ARENA_STARTER_DECK_HAND="$assets/starter/bank/starter-deck-hand.bin.gz"
export ARENA_MOTION_FIXTURE="$assets/starter/motion/moving-starter.mp4"
export ARENA_STARTER_GIANT_REPLAY_DIR="$assets/starter/giant-frames"
export ARENA_SPEND_BANK="$assets/spend-three.bin"
export ARENA_UPDATE_MANIFEST=https://arena-coach-beta.vercel.app/channel.json
ARENA_QA_VERSION=11 bash android-capture/build.sh
"$ANDROID_HOME/build-tools/34.0.0/aapt2" dump resources "$ARENA_OUT/capture.apk" > ci-out/capture-icons.txt
grep -Fq 'mipmap/ic_arena' ci-out/capture-icons.txt
"$ANDROID_HOME/build-tools/34.0.0/aapt2" dump xmltree "$ARENA_OUT/capture.apk" --file AndroidManifest.xml > ci-out/capture-manifest.txt
grep -Fq 'android:icon' ci-out/capture-manifest.txt
if unzip -Z1 "$ARENA_OUT/fixture.apk" | grep -q 'ic_arena'; then echo 'App launcher icon included in fixture'; exit 1; fi
unzip -p "$ARENA_OUT/capture.apk" assets/diagnostic-spend.bin | cmp - "$ARENA_STARTER_BANK_DIR/spend-with-starter.bin"
unzip -p "$ARENA_OUT/capture.apk" assets/starter-giant-opening.bin.gz | cmp - "$ARENA_STARTER_BANK_DIR/starter-giant-opening.bin.gz"
classes=$(find "$ARENA_OUT" -maxdepth 2 -type d -path '*/build-capture.*/classes' -print -quit)
mkdir -p "$RUNNER_TEMP/arena-unit"
javac -cp "$classes" -d "$RUNNER_TEMP/arena-unit" android-capture/test/{ReadinessTest,AdviceLatchTest,OwnMarkTest,StarterRechargeTest,SpendPackedTest,NavigationOcclusionTest,ArenaAcceptance100,DeckDecisionTest,FreePlayTest,GuidanceFrameTest,PermutationAudit,HandEvidenceTest,BridgeContactTest,CaptureBoundaryTest,CaptureCadenceTest,TileGeometryTest,StarterSelectionTest,MarkerAlignmentTest}.java
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.ReadinessTest
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.AdviceLatchTest
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.OwnMarkTest
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.SpendPackedTest > ci-out/spend-packed-tests.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.NavigationOcclusionTest > ci-out/navigation-cover-tests.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.ArenaAcceptance100 > ci-out/acceptance-100.csv
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.DeckDecisionTest > ci-out/deck-decision-tests.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.FreePlayTest > ci-out/free-play-tests.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.GuidanceFrameTest > ci-out/guidance-tests.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.PermutationAudit > ci-out/permutation-audit.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.HandEvidenceTest > ci-out/hand-evidence-tests.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.BridgeContactTest > ci-out/bridge-contact-tests.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.CaptureBoundaryTest > ci-out/capture-boundary-tests.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.CaptureCadenceTest > ci-out/capture-cadence-tests.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.TileGeometryTest > ci-out/tile-geometry-tests.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.StarterSelectionTest > ci-out/starter-selection-tests.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.MarkerAlignmentTest > ci-out/marker-alignment-tests.txt
python android-capture/overlay_trace.py > ci-out/overlay-trace-tests.txt
java -cp "$classes:$RUNNER_TEMP/arena-unit" org.arena.capture.StarterRechargeTest   "$ARENA_STARTER_BANK_DIR/spend-with-starter.bin" "$assets/starter/elixir/redmi-recharge.rgb.gz"
javac -d "$RUNNER_TEMP/arena-unit" android-update/{src/org/arena/update/UpdatePolicy.java,test/UpdatePolicyTest.java}
java -cp "$RUNNER_TEMP/arena-unit" org.arena.update.UpdatePolicyTest > ci-out/update-policy-tests.txt
javac -d "$RUNNER_TEMP/arena-unit" android-update/{src/org/arena/update/UpdateStaging.java,test/UpdateStagingTest.java}
java -cp "$RUNNER_TEMP/arena-unit" org.arena.update.UpdateStagingTest > ci-out/update-staging-tests.txt
javac -cp "$ANDROID_HOME/platforms/android-34/android.jar" -d "$RUNNER_TEMP/arena-unit" android-update/{src/org/arena/update/UpdateResult.java,test/UpdateRecoveryTest.java}
java -cp "$RUNNER_TEMP/arena-unit:$ANDROID_HOME/platforms/android-34/android.jar" org.arena.update.UpdateRecoveryTest > ci-out/update-recovery-tests.txt
python -m unittest discover -s android-update/test -q
python - <<'PY'
import unittest
# The checkout deliberately excludes the externally sourced store screenshots.
loader=unittest.TestLoader()
suite=unittest.TestSuite(loader.loadTestsFromName(p.stem)
                         for p in sorted(__import__('pathlib').Path('.').glob('test_*.py'))
                         if p.name!='test_river.py')
raise SystemExit(not unittest.TextTestRunner(verbosity=1).run(suite).wasSuccessful())
PY
sha256sum "$ARENA_OUT"/{capture,fixture}.apk > ci-out/compiled-apk-sha256.txt

bash android-update/lab/build_pair.sh
[[ "${ARENA_QA_BUILD_ONLY:-0}" != 1 ]] || exit 0
api="${ARENA_CI_API:-31}"
[[ "$api" == 31 || "$api" == 34 || "$api" == 35 ]]
image="system-images;android-$api;default;x86_64"
sdkmanager emulator "$image"
echo no | avdmanager create avd -f -n ArenaCi -k "$image"
sed -i -E '/^(hw\.(lcd\.(width|height|density)|cpu\.ncore)|disk\.dataPartition\.size)\s*=/d' "$ANDROID_AVD_HOME/ArenaCi.avd/config.ini"
cat >>"$ANDROID_AVD_HOME/ArenaCi.avd/config.ini" <<'AVD'
hw.lcd.width = 480
hw.lcd.height = 960
hw.lcd.density = 240
hw.cpu.ncore = 2
disk.dataPartition.size = 2400M
AVD
test -e /dev/kvm
sudo chmod a+rw /dev/kvm
if [[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]; then
  # These are unused, preinstalled language toolchains on the disposable runner,
  # not files from the checkout. Leave the SDK and user inputs alone.
  sudo rm -rf /usr/share/dotnet /opt/ghc /usr/local/.ghcup
fi
df -h "$ANDROID_AVD_HOME"
"$ARENA_ADB" start-server
"$ANDROID_HOME/emulator/emulator" -avd ArenaCi -no-window -no-audio -no-boot-anim -no-metrics -no-snapshot -partition-size 3000 -gpu swiftshader -memory 2048 -port 5558 > ci-out/boot.log 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
for i in $(seq 1 100); do
  [[ $(timeout 4 "$ARENA_ADB" -s "$ARENA_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r') == 1 ]] && break
  kill -0 "$pid" 2>/dev/null || { tail -45 ci-out/boot.log >&2; exit 1; }
  sleep 2
done
[[ $(timeout 10 "$ARENA_ADB" -s "$ARENA_SERIAL" shell getprop sys.boot_completed | tr -d '\r') == 1 ]]
if [[ "$api" == 34 || "$api" == 35 ]]; then
  install_update=0
  ARENA_QA_NATIVE=1 ARENA_UPDATE_EVIDENCE="$C/ci-out/updates" bash android-update/run_update_lab.sh || install_update=$?
  # Preserve the failure result, but don't let a stranded installer dialog
  # derail the unrelated capture/UI assertions on the same emulator.
  if [[ "$install_update" != 0 ]]; then
    "$ARENA_ADB" -s "$ARENA_SERIAL" shell am force-stop org.arena.update.qa
    "$ARENA_ADB" -s "$ARENA_SERIAL" shell input keyevent KEYCODE_HOME
  fi
  for mode in capture fixture; do
    "$ARENA_ADB" -s "$ARENA_SERIAL" install --no-incremental -r "$ARENA_OUT/$mode.apk"
  done
  float=0 motion=0
  mkdir -p ci-out/float ci-out/motion
  ARENA_FLOAT_SMOKE=1 ARENA_FLOAT_REDMI=1 ARENA_EVIDENCE="$C/ci-out/float" python android-capture/probe_capture.py || float=$?
  ARENA_MOTION_SMOKE=1 ARENA_EVIDENCE="$C/ci-out/motion" python android-capture/probe_capture.py || motion=$?
  wired=0
  mkdir -p ci-out/wired
  ARENA_WIRED_MOTION=1 ARENA_MOTION_SMOKE=1 ARENA_EVIDENCE="$C/ci-out/wired" python android-capture/probe_capture.py || wired=$?
  physical=0
  mkdir -p ci-out/float-720
  ARENA_FLOAT_SMOKE=1 ARENA_FLOAT_REDMI=1 ARENA_FLOAT_SIZE=720x1640 ARENA_EVIDENCE="$C/ci-out/float-720" python android-capture/probe_capture.py || physical=$?
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell wm size 480x1093
  castle=0
  mkdir -p ci-out/castle-selection
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell wm size 480x960
  ARENA_COACH_SMOKE=1 ARENA_EVIDENCE="$C/ci-out/castle-selection" python android-capture/probe_capture.py || castle=$?
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell wm size 480x1093
  home=0
  mkdir -p ci-out/rework-home
  ARENA_REWORK_HOME=1 ARENA_EVIDENCE="$C/ci-out/rework-home" python android-capture/probe_capture.py || home=$?
  compact=0
  mkdir -p ci-out/compact-home
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell wm size 480x960
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell wm density 265
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell settings put system font_scale 2.0
  ARENA_COMPACT_HOME=1 ARENA_EVIDENCE="$C/ci-out/compact-home" python android-capture/probe_capture.py || compact=$?
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell settings put system font_scale 1.0
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell wm density reset
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell wm size reset
  [[ "$float" == 0 && "$motion" == 0 && "$wired" == 0 && "$home" == 0 && "$install_update" == 0 && "$physical" == 0 && "$castle" == 0 && "$compact" == 0 ]]
  test -s ci-out/compact-home/compact-home-verified.txt
  # Exercise the same minimized distribution variant, not the D8 fixture build.
  # This signature is deliberately disposable and is never saved as an artifact.
  prod="$RUNNER_TEMP/arena-production-test"
  mkdir -p "$prod" ci-out/production
  ARENA_DISTRIBUTION=1 ARENA_STAGE_UNSIGNED=1 ARENA_QA_VERSION=11 ARENA_OUT="$prod" \
    bash android-capture/build.sh
  signed="$prod/emulator-only.apk"
  apksigner="$ANDROID_HOME/build-tools/34.0.0/apksigner"
  "$apksigner" sign --ks "$ARENA_OUT/qa-only.p12" --ks-key-alias qa \
    --ks-pass pass:arena-test-only --out "$signed" "$prod/Arena-11-UNSIGNED-DO-NOT-INSTALL.apk"
  "$apksigner" verify "$signed"
  python - "$prod/Arena-11-UNSIGNED-DO-NOT-INSTALL.apk" "$signed" > ci-out/production-same-dex.txt <<'PYPROD'
from hashlib import sha256
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as aa, zipfile.ZipFile(sys.argv[2]) as bb:
    names = sorted(n for n in aa.namelist() if n.startswith("classes") and n.endswith(".dex"))
    assert names
    for name in names + ["AndroidManifest.xml", "resources.arsc"]:
        a, b = aa.read(name), bb.read(name)
        assert a == b, name
        print(sha256(a).hexdigest(), name)
    for name in aa.namelist():
        assert not name.endswith((".webp", ".mp4", ".txt")) or not name.startswith("assets/"), name
PYPROD
  "$ARENA_ADB" -s "$ARENA_SERIAL" install --no-incremental -r "$signed"
  rm -f "$signed" "$signed.idsig"
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell wm size 480x1093
  ARENA_PROD_HOME=1 ARENA_EVIDENCE="$C/ci-out/production" python android-capture/probe_capture.py
  large_float=0
  mkdir -p ci-out/large-control
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell wm density 265
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell settings put system font_scale 1.0
  ARENA_LARGE_FLOAT=1 ARENA_EVIDENCE="$C/ci-out/large-control" python android-capture/probe_capture.py || large_float=$?
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell settings put system font_scale 1.0
  "$ARENA_ADB" -s "$ARENA_SERIAL" shell wm density reset
  "$ARENA_ADB" -s "$ARENA_SERIAL" uninstall app.arenacoach
  [[ "$large_float" == 0 ]]
  test -s ci-out/large-control/large-control-verified.txt
  test -s ci-out/production/production-home-verified.txt

  test -s ci-out/castle-selection/coach-selection-verified.txt
  test -s ci-out/updates/verified.json
  test -s ci-out/float-720/float-verified.txt
  test -s ci-out/wired/motion-verified.txt
  test -s ci-out/float/float-verified.txt
  test -s ci-out/motion/motion-verified.txt
  python ci/check-painted-guidance.py ci-out/wired/logcat.txt > ci-out/painted-guidance.txt
  python ci/check-caption-continuity.py ci-out/float/logcat.txt ci-out/float-720/logcat.txt > ci-out/caption-continuity.txt
  python ci/check-marker-contrast.py ci-out/float ci-out/float-720 ci-out/production > ci-out/marker-contrast.txt
  python ci/check-panel-receipt.py ci-out/float/logcat.txt ci-out/float-720/logcat.txt > ci-out/panel-receipt.txt
  exit 0
fi
# Run all older-Android gates even if one fails. Do not attach diagnostics as a beta.
update=0 capture=0
ARENA_QA_NATIVE=1 ARENA_UPDATE_EVIDENCE="$C/ci-out/updates" bash android-update/run_update_lab.sh || update=$?
for mode in capture fixture; do
  "$ARENA_ADB" -s "$ARENA_SERIAL" install --no-incremental -r "$ARENA_OUT/$mode.apk"
done
# A disposable fixture used exclusively for replaying local evidence. The
# private clip is never baked into an APK or a CI artifact. Probe the loader
# with the already approved lab reel, then remove its temporary in-app copy.
cp "$ARENA_OUT/fixture.apk" ci-out/disposable-replay-fixture.apk
"$ARENA_ADB" -s "$ARENA_SERIAL" logcat -c
"$ARENA_ADB" -s "$ARENA_SERIAL" exec-in 'run-as org.arena.fixture sh -c "mkdir -p files; cat > files/local-replay.mp4"' < "$ARENA_MOTION_FIXTURE"
"$ARENA_ADB" -s "$ARENA_SERIAL" shell am start -W -n org.arena.fixture/.MainActivity --ez local_replay_scene true
ready=0
for i in $(seq 1 30); do
  "$ARENA_ADB" -s "$ARENA_SERIAL" logcat -d -s ArenaFixture:I > ci-out/local-replay-loader.txt
  if grep -q 'MOTION_READY' ci-out/local-replay-loader.txt; then ready=1;break;fi
  sleep 1
done
"$ARENA_ADB" -s "$ARENA_SERIAL" shell am force-stop org.arena.fixture
"$ARENA_ADB" -s "$ARENA_SERIAL" shell run-as org.arena.fixture rm -f files/local-replay.mp4
test "$ready" = 1
mkdir -p ci-out/capture
ARENA_COACH_SMOKE=1 ARENA_METAL_SMOKE=1 ARENA_EVIDENCE="$C/ci-out/capture" python android-capture/probe_capture.py || capture=$?
starter=0
"$ARENA_ADB" -s "$ARENA_SERIAL" shell wm size 480x1093
mkdir -p ci-out/starter
ARENA_COACH_SMOKE=1 ARENA_STARTER_SMOKE=1 ARENA_STARTER_GIANT_SMOKE=1 ARENA_EVIDENCE="$C/ci-out/starter" python android-capture/probe_capture.py || starter=$?
"$ARENA_ADB" -s "$ARENA_SERIAL" shell wm size reset
float=0
mkdir -p ci-out/float
ARENA_FLOAT_SMOKE=1 ARENA_FLOAT_REDMI=1 ARENA_EVIDENCE="$C/ci-out/float" python android-capture/probe_capture.py || float=$?
motion=0
mkdir -p ci-out/motion
ARENA_MOTION_SMOKE=1 ARENA_EVIDENCE="$C/ci-out/motion" python android-capture/probe_capture.py || motion=$?
wired=0
mkdir -p ci-out/wired
ARENA_WIRED_MOTION=1 ARENA_MOTION_SMOKE=1 ARENA_EVIDENCE="$C/ci-out/wired" python android-capture/probe_capture.py || wired=$?
[[ "$update" == 0 && "$capture" == 0 && "$starter" == 0 && "$float" == 0 && "$motion" == 0 && "$wired" == 0 ]]
test -s ci-out/wired/motion-verified.txt
test -s ci-out/motion/motion-verified.txt
test -s ci-out/float/float-verified.txt
test -s ci-out/updates/verified.json
test -s ci-out/capture/coach-selection-verified.txt
test -s ci-out/capture/metal-attack-marker.png
test -s ci-out/capture/metal-defense-marker.png
test -s ci-out/starter/starter-marker.png
test -s ci-out/starter/starter-giant-marker.png
python ci/check-painted-guidance.py ci-out/wired/logcat.txt ci-out/capture/metal-attack-logcat.txt ci-out/capture/metal-defense-logcat.txt > ci-out/painted-guidance.txt
python ci/check-caption-continuity.py ci-out/float/logcat.txt > ci-out/caption-continuity.txt
python ci/check-marker-contrast.py ci-out/float > ci-out/marker-contrast.txt
python ci/check-panel-receipt.py ci-out/float/logcat.txt > ci-out/panel-receipt.txt


