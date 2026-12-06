#!/usr/bin/env bash
set -euo pipefail
: "${RING_API:?API}" "${RUNNER_TEMP:?CI workspace}" "${ANDROID_HOME:?Android SDK}"
[[ "$RING_API" == 31 || "$RING_API" == 34 ]]
export RING_OUT="$RUNNER_TEMP/ring-apks"
export ANDROID_AVD_HOME="$RUNNER_TEMP/ring-avds"
export RING_ADB="$ANDROID_HOME/platform-tools/adb" RING_SERIAL=emulator-5558
mkdir -p ring-evidence "$ANDROID_AVD_HOME"
bash ring-lab/build.sh
sha256sum "$RING_OUT"/{lab,target}.apk > ring-evidence/apk-digests.txt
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
"$RING_ADB" start-server
"$ANDROID_HOME/emulator/emulator" -avd SeparateRing -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics -gpu swiftshader -partition-size 2100 -memory 2048 -port 5558 > ring-evidence/boot.log 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
for i in $(seq 1 100); do
 if [[ $(timeout 5 "$RING_ADB" -s "$RING_SERIAL" shell getprop sys.boot_completed 2>/dev/null|tr -d '\r') == 1 ]]; then break; fi
 kill -0 "$pid" 2>/dev/null || { tail -40 ring-evidence/boot.log; exit 1; }
 sleep 2
done
[[ $(timeout 8 "$RING_ADB" -s "$RING_SERIAL" shell getprop sys.boot_completed | tr -d '\r') == 1 ]]
for a in lab target; do "$RING_ADB" -s "$RING_SERIAL" install -r --no-incremental "$RING_OUT/$a.apk"; done
python3 ring-lab/probe.py
