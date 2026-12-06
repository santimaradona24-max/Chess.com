#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
[[ "${ARENA_SERIAL:-}" == emulator-5558 ]]
: "${ARENA_UPDATE_PAIR:?}" "${ARENA_ADB:?}"
before="$PWD/audit/android12-update-native"
export ARENA_UPDATE_EVIDENCE="$PWD/audit/android12-update-native-retry"
mkdir -p "$ARENA_UPDATE_EVIDENCE"
[[ ! -s "$before/verified.json" ]] || exit 0
AD=("$ARENA_ADB" -s "$ARENA_SERIAL")
timeout 15 "${AD[@]}" logcat -d -s 'ArenaUpdateQA:I' '*:S' >"$ARENA_UPDATE_EVIDENCE/first-driver.txt" || true
timeout 15 "${AD[@]}" shell dumpsys package installs >"$ARENA_UPDATE_EVIDENCE/first-sessions.txt" || true
rc=0
if grep -q 'versionCode=2 ' <(timeout 20 "${AD[@]}" shell dumpsys package org.arena.update.qa); then
    python3 android-update/lab/verify_installed_v2.py "$before" || rc=$?
else
    timeout 15 "${AD[@]}" shell am force-stop org.arena.update.qa
    ARENA_QA_NATIVE=1 ARENA_QA_REUSE_V1=1 bash android-update/run_update_lab.sh || rc=$?
fi
echo "WARM_OTA_RESULT=$rc"
for i in $(seq 1 60); do
    if [[ -s "$before/capture-retest.sh" ]]; then
        cap=0
        bash "$before/capture-retest.sh" || cap=$?
        echo "CAPTURE_RETEST_RESULT=$cap"
        break
    fi
    sleep 2
done
exit "$rc"
