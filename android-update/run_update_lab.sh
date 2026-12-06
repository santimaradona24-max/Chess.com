#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ARENA_ADB:?}" "${ARENA_SERIAL:?}"
[[ "$ARENA_SERIAL" == emulator-* ]]
R="${ARENA_RUNTIME:-$PWD/../.arena-runtime}"
export ARENA_UPDATE_PAIR="${ARENA_UPDATE_PAIR:-$R/update-https-lab-high}"
export ARENA_UPDATE_EVIDENCE="${ARENA_UPDATE_EVIDENCE:-$PWD/audit/android12-update}"
mkdir -p "$ARENA_UPDATE_EVIDENCE"
A=("$ARENA_ADB" -s "$ARENA_SERIAL")
"${A[@]}" version >/dev/null
# Free the preceding QA projection and its rendering load in this same emulator.
"${A[@]}" shell am force-stop org.arena.capture
"${A[@]}" shell am force-stop org.arena.fixture
if [[ "${ARENA_QA_NATIVE:-0}" == 1 ]]; then
    # Reduce animation load on the disposable software-rendered guest only.
    for key in window_animation_scale transition_animation_scale animator_duration_scale; do
        "${A[@]}" shell settings put global "$key" 0
    done
fi
[[ -s "$ARENA_UPDATE_PAIR/www/channel.json" && -s "$ARENA_UPDATE_PAIR/v1.apk" ]]
python3 android-update/lab/https_server.py "$ARENA_UPDATE_PAIR" > "$ARENA_UPDATE_EVIDENCE/https.log" 2>&1 &
server=$!
trap 'kill "$server" 2>/dev/null || true; "${A[@]}" reverse --remove tcp:18443 >/dev/null 2>&1 || true' EXIT
channel=https://127.0.0.1:18443/channel.json
curl_args=(--cacert "$ARENA_UPDATE_PAIR/qa-tls.crt" --fail --silent --retry 5 --retry-connrefused)
if [[ -s "$ARENA_UPDATE_PAIR/qa-channel-key" ]]; then
  curl "${curl_args[@]}" --header "Authorization: Bearer $(cat "$ARENA_UPDATE_PAIR/qa-channel-key")" "$channel" > "$ARENA_UPDATE_EVIDENCE/channel.json"
  status=$(curl --cacert "$ARENA_UPDATE_PAIR/qa-tls.crt" --silent --output /dev/null --write-out '%{http_code}' "$channel")
  [[ "$status" == 404 ]]
else
  curl "${curl_args[@]}" "$channel" > "$ARENA_UPDATE_EVIDENCE/channel.json"
fi
# Reverse is restricted to the isolated emulator above; no service exposed.
"${A[@]}" reverse tcp:18443 tcp:18443
if [[ "${ARENA_QA_REUSE_V1:-0}" != 1 ]]; then
    timeout 120 "${A[@]}" install --no-incremental -r "$ARENA_UPDATE_PAIR/v1.apk"
fi
"${A[@]}" shell cmd appops set org.arena.update.qa REQUEST_INSTALL_PACKAGES allow
if [[ "${ARENA_QA_NATIVE:-0}" == 1 ]]; then
  python3 android-update/lab/probe_native_update.py
else
  python3 android-update/lab/probe_update.py
fi
