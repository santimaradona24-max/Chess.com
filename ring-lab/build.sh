#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Android SDK}" "${RING_OUT:?Output directory}"
jar="$ANDROID_HOME/platforms/android-34/android.jar"
b="$ANDROID_HOME/build-tools/34.0.0"
mkdir -p "$RING_OUT"
key="$RING_OUT/ephemeral.jks"
if [[ ! -e "$key" ]]; then
  keytool -genkeypair -keystore "$key" -storepass lab-only-123 -keypass lab-only-123 -alias lab -keyalg RSA -keysize 2048 -validity 30 -dname 'CN=Separate Ring Lab' >/dev/null 2>&1
fi
for unit in lab target; do
  temp="$(mktemp -d "$RING_OUT/$unit.XXXXX")"
  mkdir "$temp/classes" "$temp/dex"
  javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar:$b/core-lambda-stubs.jar" -d "$temp/classes" "$unit"/*.java
  mapfile -t classes < <(find "$temp/classes" -name '*.class')
  "$b/d8" --lib "$jar" --min-api 26 --output "$temp/dex" "${classes[@]}"
  "$b/aapt2" link -I "$jar" --manifest "$unit/AndroidManifest.xml" -o "$temp/unsigned.apk"
  (cd "$temp/dex"; python3 -c 'import sys,zipfile; zipfile.ZipFile(sys.argv[1],"a",zipfile.ZIP_DEFLATED).write("classes.dex")' "$temp/unsigned.apk")
  "$b/zipalign" -f 4 "$temp/unsigned.apk" "$temp/aligned.apk"
  "$b/apksigner" sign --ks "$key" --ks-key-alias lab --ks-pass pass:lab-only-123 --out "$RING_OUT/$unit.apk" "$temp/aligned.apk"
  "$b/apksigner" verify "$RING_OUT/$unit.apk"
done
permissions="$("$b/aapt" dump permissions "$RING_OUT/lab.apk")"
grep -q "^package: org.arena.ringlab$" <<<"$permissions"
grep -q 'SYSTEM_ALERT_WINDOW' <<<"$permissions"
if grep -Eq 'INTERNET|MEDIA_PROJECTION|REQUEST_INSTALL_PACKAGES' <<<"$permissions"; then exit 4; fi
