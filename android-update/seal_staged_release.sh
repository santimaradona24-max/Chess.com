#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ARENA_SDK:?}" "${ARENA_RELEASE_KEYSTORE:?}" "${ARENA_RELEASE_KEY_ALIAS:?}" "${ARENA_RELEASE_STORE_PASS:?}" "${ARENA_ACCESS_KEY_FILE:?}"
: "${ARENA_UPDATE_MANIFEST:?}" "${ARENA_RELEASE_APK_URL:?}" "${ARENA_RELEASE_FINGERPRINT:?}" "${ARENA_LAB_FINGERPRINT:?}" "${ARENA_PREVIOUS_VERSION:?}"
: "${ARENA_STAGE_APK_SHA256:?Pin the downloaded Actions APK digest first}"
[[ $# -eq 2 && "$1" = /* && "$2" = /* && -f "$1" && ! -e "$2" ]]
printf '%s  %s\n' "$ARENA_STAGE_APK_SHA256" "$1" | sha256sum -c >/dev/null
BT="$ARENA_SDK/build-tools/34.0.0"; umask 077
W="$(mktemp -d)"
trap 'rm -rf -- "$W"' EXIT
python3 - "$1" "$ARENA_ACCESS_KEY_FILE" "$W/with-key.apk" <<'PY'
import re,shutil,sys,zipfile
from pathlib import Path
source, keyfile, output=map(Path,sys.argv[1:])
key=keyfile.read_bytes()
if not re.fullmatch(rb'[0-9a-f]{64}',key):
    raise SystemExit('invalid beta update credential')
shutil.copyfile(source,output)
with zipfile.ZipFile(output,'a') as out:
    if 'assets/arena-update-key.txt' in out.namelist():
        raise SystemExit('staged package already contains a credential')
    out.writestr('assets/arena-update-key.txt',key)
PY
"$BT/zipalign" -f 4 "$W/with-key.apk" "$W/aligned.apk"
"$BT/apksigner" sign --ks "$ARENA_RELEASE_KEYSTORE" --ks-key-alias "$ARENA_RELEASE_KEY_ALIAS" --ks-pass env:ARENA_RELEASE_STORE_PASS --out "$W/signed.apk" "$W/aligned.apk"
host="$(python3 -c 'import os,urllib.parse; print(urllib.parse.urlsplit(os.environ["ARENA_UPDATE_MANIFEST"]).hostname)')"
python3 release_preflight.py "$W/signed.apk" --channel "$ARENA_UPDATE_MANIFEST" --url "$ARENA_RELEASE_APK_URL" --host "$host" --package app.arenacoach --certificate "$ARENA_RELEASE_FINGERPRINT" --lab-certificate "$ARENA_LAB_FINGERPRINT" --previous "$ARENA_PREVIOUS_VERSION" --aapt "$BT/aapt2" --apksigner "$BT/apksigner" > "$W/channel.json"
mv "$W/signed.apk" "$2"
mv "$W/channel.json" "$2.channel.json"
