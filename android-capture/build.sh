#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ARENA_SDK:?Ruta al SDK local de prueba}"
: "${ARENA_ECJ:?Ruta al compilador ECJ}"
: "${ARENA_OUT:?Ruta de salida privada para QA}"
version="${ARENA_QA_VERSION:-1}"
if [[ ! "$version" =~ ^[1-9][0-9]{0,8}$ ]]; then
  echo "Versión interna inválida" >&2; exit 1
fi
JAR="$ARENA_SDK/platforms/android-34/android.jar"
TOOLS="$ARENA_SDK/build-tools/34.0.0"
mkdir -p "$ARENA_OUT"
distribution="${ARENA_DISTRIBUTION:-0}"
unsigned="${ARENA_STAGE_UNSIGNED:-0}"
[[ "$unsigned" == 0 || ( "$unsigned" == 1 && "$distribution" == 1 ) ]]
if [[ "$distribution" == 1 ]]; then
  : "${ARENA_UPDATE_MANIFEST:?Falta configurar el canal HTTPS de distribución}"
  : "${ARENA_ATLAS_DIR:?Falta incorporar el mapa}"
  : "${ARENA_SPEND_BANK:?Falta incorporar el banco de elixir}"
  : "${ARENA_CASTLE_GIANT_BANK:?Falta incorporar el escenario validado}"
  : "${ARENA_CASTLE_QUICK_BANK:?Falta incorporar el lector rápido del escenario}"
  : "${ARENA_METAL_TACTICS_BANK:?Falta incorporar la lectura de ataque y defensa}"
  if [[ "$unsigned" == 0 ]]; then
    : "${ARENA_RELEASE_KEYSTORE:?Falta la clave durable de distribución}"
    : "${ARENA_RELEASE_KEY_ALIAS:?Falta el alias de firma de distribución}"
    : "${ARENA_RELEASE_STORE_PASS:?Falta desbloquear la clave de distribución}"
    : "${ARENA_RELEASE_FINGERPRINT:?Falta fijar la huella del certificado de distribución}"
    : "${ARENA_LAB_FINGERPRINT:?Falta fijar la huella a excluir de QA}"
    : "${ARENA_RELEASE_APK_URL:?Falta fijar la URL inmutable del APK de esta versión}"
    : "${ARENA_PREVIOUS_VERSION:?Falta fijar la versión anterior del canal}"
    : "${ARENA_ACCESS_KEY_FILE:?Falta el archivo privado del canal}"
    [[ -s "$ARENA_RELEASE_KEYSTORE" && -s "$ARENA_ACCESS_KEY_FILE" ]]
    if [[ "${ARENA_RELEASE_FINGERPRINT,,}" == "${ARENA_LAB_FINGERPRINT,,}" ]]; then
      echo "No se permite firmar una entrega con QA" >&2; exit 2
    fi
    keyargs=(--ks "$ARENA_RELEASE_KEYSTORE" --ks-key-alias "$ARENA_RELEASE_KEY_ALIAS" --ks-pass env:ARENA_RELEASE_STORE_PASS)
  fi
  modes=(capture)
else
  [[ "$distribution" == 0 ]]
  if [[ ! -f "$ARENA_OUT/qa-only.p12" ]]; then
    keytool -genkeypair -storetype PKCS12 -keystore "$ARENA_OUT/qa-only.p12" -storepass arena-test-only -keypass arena-test-only -alias qa -keyalg RSA -keysize 2048 -validity 30 -dname 'CN=Arena isolated QA' >/dev/null
  fi
  modes=(capture fixture)
  keyargs=(--ks "$ARENA_OUT/qa-only.p12" --ks-key-alias qa --ks-pass pass:arena-test-only)
fi
for mode in "${modes[@]}"; do
  app_id="org.arena.$mode"
  label="Arena diagnóstico $mode"
  rel_name="0.1-capture-test-$version"
  if [[ "$distribution" == 1 ]];then
    app_id=app.arenacoach
    label=Arena
    rel_name="0.1-beta.$version"
  fi
  if [[ "$distribution" == 0 && "$mode" == capture && -n "${ARENA_STARTER_DECK_HAND:-}" ]]; then
    label="Arena Prueba"
  fi
  d="$(mktemp -d "$ARENA_OUT/build-$mode.XXXXXX")"
  icon=""
  fixture_debug=""
  if [[ "$mode" == capture ]]; then
    icon='android:icon="@mipmap/ic_arena" android:roundIcon="@mipmap/ic_arena"'
    permission='<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW"/><uses-permission android:name="android.permission.FOREGROUND_SERVICE"/><uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION"/><uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE"/><uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>' 
    service='<service android:name="org.arena.capture.CaptureService" android:exported="false" android:foregroundServiceType="mediaProjection"/><service android:name="org.arena.capture.FloatingControlService" android:exported="false" android:foregroundServiceType="specialUse"><property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="User-enabled visible capture start/stop overlay, including when projection is off"/></service>'
  else
    permission=''
    service=''
    fixture_debug='android:debuggable="true"'
  fi
  if [[ "$mode" == capture && -n "${ARENA_UPDATE_MANIFEST:-}" ]]; then
    permission+='<uses-permission android:name="android.permission.INTERNET"/><uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES"/>'
    service+='<activity android:name="org.arena.update.UpdateActivity" android:exported="false"/><receiver android:name="org.arena.update.UpdateResult" android:exported="false"/>'
  fi
  cat > "$d/AndroidManifest.xml" <<MANIFEST
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$app_id" android:versionCode="$version" android:versionName="$rel_name">
 <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="34"/>
 $permission
 <application android:label="$label" $icon $fixture_debug android:allowBackup="false" android:usesCleartextTraffic="false" android:theme="@android:style/Theme.Material.Light.NoActionBar">
  <activity android:name="org.arena.$mode.MainActivity" android:exported="true">
    <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
  </activity>
  $service
 </application>
</manifest>
MANIFEST
  mkdir -p "$d/classes" "$d/dex" "$d/assets"
  if [[ "$distribution" == 1 && "$unsigned" == 0 ]]; then
    python3 - "$ARENA_ACCESS_KEY_FILE" "$d/assets/arena-update-key.txt" <<'PYKEY'
import re,sys
from pathlib import Path
source=Path(sys.argv[1]).read_bytes()
if not re.fullmatch(rb'[0-9a-f]{64}',source):
    raise SystemExit('Credencial de distribución inválida')
dest=Path(sys.argv[2]); dest.touch(mode=0o600);dest.write_bytes(source)
PYKEY
  fi
  if [[ "$mode" == capture && "$distribution" == 0 && -n "${ARENA_ANCHOR_BANK:-}" ]]; then
    cp "$ARENA_ANCHOR_BANK" "$d/assets/diagnostic-anchors.bin"
  fi
  if [[ "$mode" == capture && -n "${ARENA_ATLAS_DIR:-}" ]]; then
    for id in castle dungeon metal; do cp "$ARENA_ATLAS_DIR/$id.bin" "$d/assets/scene-$id.bin"; done
  fi
  if [[ "$mode" == capture && -n "${ARENA_HUD_BANK:-}" ]]; then
    cp "$ARENA_HUD_BANK" "$d/assets/diagnostic-hud.bin.gz"
  fi
  if [[ "$mode" == capture && -n "${ARENA_CASTLE_QUICK_BANK:-}" ]]; then
    cp "$ARENA_CASTLE_QUICK_BANK" "$d/assets/castle-quick-hand.bin"
  fi
  if [[ "$mode" == capture && -n "${ARENA_CASTLE_GIANT_BANK:-}" ]]; then
    cp "$ARENA_CASTLE_GIANT_BANK" "$d/assets/castle-giant.bin"
  fi
  if [[ "$mode" == capture && -n "${ARENA_METAL_TACTICS_BANK:-}" ]]; then
    cp "$ARENA_METAL_TACTICS_BANK" "$d/assets/metal-tactics.bin.gz"
  fi
  if [[ "$mode" == capture && -n "${ARENA_STARTER_BANK_DIR:-}" ]]; then
    cp "$ARENA_STARTER_BANK_DIR/starter.bin" "$d/assets/scene-starter.bin"
    cp "$ARENA_STARTER_BANK_DIR/starter-tactics.bin.gz" "$d/assets/starter-tactics.bin.gz"
    if [[ "$distribution" == 0 ]]; then
      test -s "$ARENA_STARTER_BANK_DIR/starter-giant-opening.bin.gz"
      cp "$ARENA_STARTER_BANK_DIR/starter-giant-opening.bin.gz" "$d/assets/starter-giant-opening.bin.gz"
    fi
    cp "$ARENA_STARTER_BANK_DIR/spend-with-starter.bin" "$d/assets/diagnostic-spend.bin"
  elif [[ "$mode" == capture && -n "${ARENA_SPEND_BANK:-}" ]]; then
    cp "$ARENA_SPEND_BANK" "$d/assets/diagnostic-spend.bin"
  fi
  if [[ "$mode" == fixture && -n "${ARENA_STARTER_GIANT_REPLAY_DIR:-}" ]]; then
    cp "$ARENA_STARTER_GIANT_REPLAY_DIR/giant-ready.webp" "$d/assets/giant-ready.webp"
    cp "$ARENA_STARTER_GIANT_REPLAY_DIR/giant-exit.webp" "$d/assets/giant-exit.webp"
  fi
  if [[ "$mode" == fixture && -n "${ARENA_REPLAY_FRAME:-}" ]]; then
    cp "$ARENA_REPLAY_FRAME" "$d/assets/diagnostic-replay.png"
  fi
  if [[ "$mode" == fixture && -n "${ARENA_HUD_FRAME:-}" ]]; then
    cp "$ARENA_HUD_FRAME" "$d/assets/diagnostic-hand.png"
  fi
  if [[ "$mode" == fixture && -n "${ARENA_COACH_REPLAY_DIR:-}" ]]; then
    cp "$ARENA_COACH_REPLAY_DIR/0062.png" "$d/assets/coach-ready.png"
    cp "$ARENA_COACH_REPLAY_DIR/0063.png" "$d/assets/coach-drag.png"
  fi
  if [[ "$mode" == fixture && -n "${ARENA_METAL_REPLAY_DIR:-}" ]]; then
    for frame in attack-30 attack-31 attack-32 attack-33 attack-34 attack-exit defense defense-exit; do
      cp "$ARENA_METAL_REPLAY_DIR/$frame.webp" "$d/assets/coach-metal-$frame.webp"
    done
  fi
  if [[ "$mode" == capture && -n "${ARENA_STARTER_DECK_HAND:-}" ]]; then
    cp "$ARENA_STARTER_DECK_HAND" "$d/assets/starter-deck-hand.bin.gz"
  fi
  if [[ "$mode" == fixture && -n "${ARENA_MOTION_FIXTURE:-}" ]]; then
    cp "$ARENA_MOTION_FIXTURE" "$d/assets/moving-starter.mp4"
  fi
  if [[ "$mode" == fixture && -n "${ARENA_STARTER_REDMI_REPLAY_DIR:-}" ]]; then
    cp "$ARENA_STARTER_REDMI_REPLAY_DIR/ready.webp" "$d/assets/redmi-ready.webp"
    cp "$ARENA_STARTER_REDMI_REPLAY_DIR/exit.webp" "$d/assets/redmi-exit.webp"
  fi
  if [[ "$mode" == fixture && -n "${ARENA_STARTER_REPLAY_DIR:-}" ]]; then
    cp "$ARENA_STARTER_REPLAY_DIR/ready.webp" "$d/assets/coach-starter-ready.webp"
    cp "$ARENA_STARTER_REPLAY_DIR/exit.webp" "$d/assets/coach-starter-exit.webp"
  fi
  extra=()
  if [[ "$mode" == capture ]]; then
    python3 ../android-update/channel_source.py "$d/ReleaseChannel.java" "$d/assets/arena-release.json"
    extra=(../android-vision/src/org/arena/vision/{FieldCheck,LocalAnchor,ArenaAtlas,CastleGiant,MeasuredPlacement}.java
      ../android-vision/src/org/arena/hand/{CardArt,DeckResolver}.java ../android-update/src/org/arena/update/*.java
      "$d/ReleaseChannel.java")
  fi
  java -jar "$ARENA_ECJ" -source 8 -target 8 -proc:none -bootclasspath "$JAR:$TOOLS/core-lambda-stubs.jar" -d "$d/classes" src/org/arena/"$mode"/*.java "${extra[@]}"
  mapfile -t classes < <(find "$d/classes" -name '*.class')
  if [[ "$distribution" == 1 ]]; then
    # No obfuscation or optimization in this pass: only remove unreachable
    # diagnostic classes/methods. The visual fixture remains a separate lab APK.
    java -cp "$TOOLS/lib/d8.jar" com.android.tools.r8.R8 --release --lib "$JAR" \
      --min-api 26 --pg-conf release-shrink.pro --output "$d/dex" "${classes[@]}"
    python3 - "$d/dex" <<'CHECK_RELEASE_DEX'
from pathlib import Path
import sys
files=list(Path(sys.argv[1]).glob("classes*.dex"))
assert files, "distribution build did not produce DEX"
blob=b"".join(p.read_bytes() for p in files)
for descriptor in ("org/arena/capture/MainActivity", "org/arena/capture/CaptureService",
                   "org/arena/capture/FloatingControlService", "org/arena/update/UpdateActivity",
                   "org/arena/update/UpdateResult"):
    assert ("L"+descriptor+";").encode() in blob, descriptor
for marker in ("showFixtureRing", "matchesFixture", "applyLatestPattern", "FIXTURE_RING_ON",
               "FIXTURE_RING_OFF", "known-starter-1v1-pilot", "STARTER_DECISION_GATE",
               "GUIDANCE_RENEWAL", "Lorg/arena/fixture/MainActivity;",
               "local_replay_scene", "local-replay.mp4",
               "starter-giant-opening.bin.gz", "Detrás de tu rey"):
    assert marker.encode() not in blob, "diagnostic residue in distribution: "+marker
CHECK_RELEASE_DEX
  else
    "$TOOLS/d8" --lib "$JAR" --min-api 26 --output "$d/dex" "${classes[@]}"
  fi
  icon_resources=()
  if [[ "$mode" == capture ]]; then
    if [[ "$distribution" == 1 ]]; then test ! -e "$d/assets/starter-giant-opening.bin.gz"; fi
    mkdir -p "$d/icon-res"
    for res in res/drawable/arena_icon_*.xml res/mipmap-anydpi-v26/ic_arena.xml; do
      "$TOOLS/aapt2" compile "$res" -o "$d/icon-res"
    done
    for flat in "$d/icon-res"/*.flat; do icon_resources+=(-R "$flat"); done
  fi
  "$TOOLS/aapt2" link -0 mp4 -I "$JAR" -A "$d/assets" --manifest "$d/AndroidManifest.xml" "${icon_resources[@]}" -o "$d/unsigned.apk"
  (cd "$d/dex" && python3 - "$d/unsigned.apk" <<'PY'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1],'a',zipfile.ZIP_DEFLATED) as archive:
 archive.write('classes.dex')
PY
  )
  "$TOOLS/zipalign" -f 4 "$d/unsigned.apk" "$d/aligned.apk"
  if [[ "$unsigned" == 1 ]]; then
    mv "$d/aligned.apk" "$ARENA_OUT/Arena-$version-UNSIGNED-DO-NOT-INSTALL.apk"
    continue
  fi
  "$TOOLS/apksigner" sign "${keyargs[@]}" --out "$d/signed.apk" "$d/aligned.apk"
  "$TOOLS/apksigner" verify --verbose "$d/signed.apk"
  if [[ "$distribution" == 1 ]]; then
    host="$(python3 -c 'import os,urllib.parse; print(urllib.parse.urlsplit(os.environ["ARENA_UPDATE_MANIFEST"]).hostname)')"
    python3 ../android-update/release_preflight.py "$d/signed.apk" --channel "$ARENA_UPDATE_MANIFEST"       --url "$ARENA_RELEASE_APK_URL" --host "$host" --package "$app_id" --certificate "$ARENA_RELEASE_FINGERPRINT"       --lab-certificate "$ARENA_LAB_FINGERPRINT" --previous "$ARENA_PREVIOUS_VERSION"       --aapt "$TOOLS/aapt2" --apksigner "$TOOLS/apksigner" > "$d/channel.json"
    mv "$d/signed.apk" "$ARENA_OUT/Arena-beta-$version.apk"
    mv "$d/channel.json" "$ARENA_OUT/channel.json"
  else
    mv "$d/signed.apk" "$ARENA_OUT/$mode.apk"
  fi
done



