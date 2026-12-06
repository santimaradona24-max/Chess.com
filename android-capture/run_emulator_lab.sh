#!/bin/bash
set -e
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"; R="$ROOT/.arena-runtime"; C="$ROOT/clash-assistant"
export ANDROID_HOME="$R/sdk" ANDROID_SDK_ROOT="$R/sdk" ANDROID_AVD_HOME="$R/avd" HOME="$R/home" ANDROID_I_WANT_MY_TCG=yes
export XDG_RUNTIME_DIR="$R/run-capture"; mkdir -p "$XDG_RUNTIME_DIR"; chmod 700 "$XDG_RUNTIME_DIR"
ADB="$R/sdk/platform-tools/adb"; export ARENA_ADB="$ADB" ARENA_SERIAL=emulator-5558
BUILD="${ARENA_LAB_BUILD:-$R/capture-build}"
source_avd="$R/avd/ArenaCapture.avd"
name="ArenaCaptureLab$(date +%s)"
lab="$R/avd/$name.avd"
mkdir -p "$lab"
for f in config.ini userdata-qemu.img userdata-qemu.img.qcow2 encryptionkey.img encryptionkey.img.qcow2; do
  cp --reflink=auto --sparse=always "$source_avd/$f" "$lab/$f"
done
printf 'path=%s\npath.rel=avd/%s.avd\ntarget=android-31\n' "$lab" "$name" > "$R/avd/$name.ini"
"$R/sdk/emulator/emulator" -avd "$name" -no-window -no-audio -no-boot-anim -no-snapshot -accel off -gpu swiftshader -no-metrics -memory 3072 -port 5558 -show-kernel >"$R/capture-boot.log" 2>&1 &
pid=$!; trap 'kill "$pid" 2>/dev/null || true' EXIT
for i in $(seq 1 170); do
  [[ $(timeout 4 "$ADB" -s "$ARENA_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r') == 1 ]] && break
  kill -0 "$pid" || { tail -60 "$R/capture-boot.log"; exit 1; }
  sleep 2
done
[[ $(timeout 5 "$ADB" -s "$ARENA_SERIAL" shell getprop sys.boot_completed | tr -d '\r') == 1 ]]
echo ANDROID_READY
if [[ "${ARENA_ONLY_UPDATE:-0}" == 1 ]]; then
  cd "$C"
  bash android-update/run_update_lab.sh
  exit $?
fi
for i in $(seq 1 170); do [[ -f "$BUILD/capture.apk" && -f "$BUILD/fixture.apk" && -f "$C/android-capture/probe_capture.py" ]] && break; sleep 2; done
for mode in capture fixture; do
  pkg=$(timeout 20 "$ADB" -s "$ARENA_SERIAL" shell pm path "org.arena.$mode" | tr -d '\r' | head -1)
  file="$BUILD/$mode.apk"
  remote=""
  if [[ "$pkg" == package:* ]]; then
    remote=$(timeout 20 "$ADB" -s "$ARENA_SERIAL" shell sha256sum "${pkg#package:}" 2>/dev/null | cut -d' ' -f1 || true)
  fi
  if [[ "$remote" != "$(sha256sum "$file" | cut -d' ' -f1)" ]]; then
    timeout 120 "$ADB" -s "$ARENA_SERIAL" install --no-incremental -r "$file"
  else echo "INSTALLED_HASH_MATCH $mode"; fi
done
cd "$C"
mkdir -p audit/android12-capture
export ARENA_EVIDENCE="${ARENA_EVIDENCE:-$C/audit/android12-capture}"
mkdir -p "$ARENA_EVIDENCE"
PASSES="${ARENA_PROBE_PASSES:-1}"
[[ "$PASSES" == 1 || "$PASSES" == 2 ]]
capture_status=1
for pass in $(seq 1 "$PASSES"); do
  if python android-capture/probe_capture.py; then capture_status=0; break; fi
  echo "CAPTURE_PROBE_FAILED pass=$pass"
  if [[ "$pass" -lt "$PASSES" ]]; then
    # Preserve the first evidence and allow the slow system UI to recover.
    mkdir -p "$ARENA_EVIDENCE/first"
    find "$ARENA_EVIDENCE" -maxdepth 1 -type f -exec cp {} "$ARENA_EVIDENCE/first/" \;
    sleep 10
  fi
done
if [[ "${ARENA_UPDATE_LAB:-0}" == 1 ]]; then
  echo BEGIN_UPDATE_QA
  update_status=0
  bash android-update/run_update_lab.sh || update_status=$?
  echo "CAPTURE_STATUS=$capture_status UPDATE_STATUS=$update_status"
  [[ "$capture_status" == 0 && "$update_status" == 0 ]]
else
  exit "$capture_status"
fi
