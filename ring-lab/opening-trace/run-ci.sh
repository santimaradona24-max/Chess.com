#!/usr/bin/env bash
set -euo pipefail
: "${RING_API:?}" "${RUNNER_TEMP:?}" "${ANDROID_HOME:?}" "${ARENA_ECJ:?}"
[[ "$RING_API" == 31 || "$RING_API" == 34 ]]
root="$PWD"
C="$RUNNER_TEMP/arena-opening-source"
mkdir -p "$C" "$root/opening-evidence"
cp -r android-capture android-update android-vision ci "$C/"
cd "$C"
patch --batch --forward --fuzz=0 -p1 < "$root/ring-lab/opening-trace/arena8.patch"
install -m 0644 "$root/ring-lab/opening-trace/OpeningTrace.java" android-capture/src/org/arena/capture/OpeningTrace.java
python3 "$root/ring-lab/opening-trace/prepare-simple.py" "$root/ring-lab/opening-trace"
export ARENA_SDK="$ANDROID_HOME" ARENA_OUT="$RUNNER_TEMP/opening-apks"
export ARENA_ADB="$ANDROID_HOME/platform-tools/adb" ARENA_SERIAL=emulator-5558
export ANDROID_AVD_HOME="$RUNNER_TEMP/opening-avds"
export ARENA_EVIDENCE="$root/opening-evidence"
mkdir -p "$ANDROID_AVD_HOME"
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
unset ARENA_UPDATE_MANIFEST ARENA_DISTRIBUTION ARENA_STAGE_UNSIGNED
ARENA_QA_VERSION=2 bash android-capture/build.sh
b="$ANDROID_HOME/build-tools/34.0.0"
p="$("$b/aapt" dump permissions "$ARENA_OUT/capture.apk")"
grep -qx 'package: org.arena.readlab' <<<"$p"
if grep -Eq 'INTERNET|REQUEST_INSTALL_PACKAGES' <<<"$p"; then exit 9; fi
if unzip -Z1 "$ARENA_OUT/capture.apk" | grep -Eq 'arena-update-key|moving-starter\.mp4'; then exit 9; fi
sha256sum "$ARENA_OUT"/{capture,fixture}.apk > "$ARENA_EVIDENCE/apk-sha256.txt"
# The default emulator enforces a minimum free-space floor independent of this AVD size.
# On GitHub's disposable runner, reclaim only the unused preinstalled .NET toolchain.
if [[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]; then
  sudo rm -rf -- /usr/share/dotnet
fi
sdkmanager emulator "system-images;android-$RING_API;default;x86_64"
echo no | avdmanager create avd -f -n SeparateRing -k "system-images;android-$RING_API;default;x86_64"
sed -i -E '/^(hw\.(lcd\.(width|height|density)|cpu\.ncore)|disk\.dataPartition\.size)\s*=/d' "$ANDROID_AVD_HOME/SeparateRing.avd/config.ini"
cat >> "$ANDROID_AVD_HOME/SeparateRing.avd/config.ini" <<'AVD'
hw.lcd.width = 480
hw.lcd.height = 1093
hw.lcd.density = 240
hw.cpu.ncore = 2
disk.dataPartition.size = 2100M
AVD
test -e /dev/kvm
sudo chmod a+rw /dev/kvm
df -h "$ANDROID_AVD_HOME"
"$ARENA_ADB" start-server
"$ANDROID_HOME/emulator/emulator" -avd SeparateRing -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics -gpu swiftshader -partition-size 2100 -memory 2048 -port 5558 > "$ARENA_EVIDENCE/boot.log" 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
for i in $(seq 1 100); do
 if [[ $(timeout 5 "$ARENA_ADB" -s "$ARENA_SERIAL" shell getprop sys.boot_completed 2>/dev/null|tr -d '\r') == 1 ]]; then break; fi
 kill -0 "$pid" 2>/dev/null || { tail -40 "$ARENA_EVIDENCE/boot.log"; exit 1; }
 sleep 2
done
[[ $(timeout 8 "$ARENA_ADB" -s "$ARENA_SERIAL" shell getprop sys.boot_completed | tr -d '\r') == 1 ]]

for a in capture fixture; do "$ARENA_ADB" -s "$ARENA_SERIAL" install -r --no-incremental "$ARENA_OUT/$a.apk"; done
ARENA_WIRED_MOTION=1 ARENA_MOTION_SMOKE=1 python3 android-capture/probe_capture.py
test -s "$ARENA_EVIDENCE/trace-verified.txt"
install -m 0644 "$ARENA_OUT/capture.apk" "$RUNNER_TEMP/Diagnostico-apertura.apk"
