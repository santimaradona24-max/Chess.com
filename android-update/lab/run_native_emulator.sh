#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
C="$PWD"; R="$(cd ../.arena-runtime && pwd)"
export ANDROID_HOME="$R/sdk" ANDROID_SDK_ROOT="$R/sdk" ANDROID_AVD_HOME="$R/avd" HOME="$R/home"
export ANDROID_I_WANT_MY_TCG=yes
export XDG_RUNTIME_DIR="$R/run-capture"
export ARENA_ADB="$R/sdk/platform-tools/adb" ARENA_SERIAL=emulator-5558
export ARENA_UPDATE_PAIR="${ARENA_UPDATE_PAIR:-$R/update-https-lab-native}"
export ARENA_UPDATE_EVIDENCE="${ARENA_UPDATE_EVIDENCE:-$C/audit/android12-update-native}"
mkdir -p "$XDG_RUNTIME_DIR" "$ARENA_UPDATE_EVIDENCE"
chmod 700 "$XDG_RUNTIME_DIR"
src="$R/avd/ArenaCapture.avd"
name="ArenaUpdateLab$(date +%s)"
dir="$R/avd/$name.avd"
mkdir "$dir"
for f in config.ini userdata-qemu.img userdata-qemu.img.qcow2 encryptionkey.img encryptionkey.img.qcow2; do
 cp --reflink=auto --sparse=always "$src/$f" "$dir/$f"
done
printf 'path=%s\npath.rel=avd/%s.avd\ntarget=android-31\n' "$dir" "$name" > "$R/avd/$name.ini"
"$R/sdk/emulator/emulator" -avd "$name" -no-window -no-audio -no-boot-anim -no-snapshot -accel off -gpu swiftshader -no-metrics -memory 3072 -port 5558 >"$ARENA_UPDATE_EVIDENCE/boot.log" 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
for i in $(seq 1 170); do
 [[ $(timeout 4 "$ARENA_ADB" -s "$ARENA_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r') == 1 ]] && break
 kill -0 "$pid"
 sleep 2
done
[[ $(timeout 10 "$ARENA_ADB" -s "$ARENA_SERIAL" shell getprop sys.boot_completed | tr -d '\r') == 1 ]]
echo ANDROID_READY
for i in $(seq 1 100); do [[ -s "$ARENA_UPDATE_PAIR/www/channel.json" ]] && break; sleep 2; done
# Run update followed by an optional root-owned smoke script in the same warmed guest.
rc=0
ARENA_QA_NATIVE=1 bash android-update/run_update_lab.sh || rc=$?
echo "UPDATE_RESULT=$rc"
[[ "${ARENA_KEEP_FOR_CAPTURE:-0}" == 1 ]] || exit "$rc"
for i in $(seq 1 90); do
 if [[ -s "$ARENA_UPDATE_EVIDENCE/capture-request.sh" ]]; then
   bash "$ARENA_UPDATE_EVIDENCE/capture-request.sh" || echo CAPTURE_SMOKE_FAILED
   break
 fi
 sleep 2
done
exit "$rc"
