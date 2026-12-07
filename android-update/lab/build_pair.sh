#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/../.."
R="${ARENA_RUNTIME:-$PWD/../.arena-runtime}"
B="${ARENA_UPDATE_PAIR:-$R/update-https-lab-high}"
ECD="${ARENA_ECJ:-$R/ecj.jar}"
SK="${ARENA_UPDATER_QA_KEY:-$R/capture-build/qa-only.p12}"
SDK="${ARENA_SDK:-$R/sdk}"
JAR="$SDK/platforms/android-34/android.jar"
T="$SDK/build-tools/34.0.0"
mkdir -p "$B/www"
umask 077
if [[ ! -s "$B/qa-channel-key" ]]; then
 openssl rand -hex 32 | tr -d '\n' > "$B/qa-channel-key"
fi
if [[ ! -s "$B/qa-tls.crt" || ! -s "$B/qa-tls.key" ]]; then
 openssl req -x509 -newkey rsa:2048 -nodes -days 7 -sha256 -subj /CN=Arena-Update-Localhost-QA \
  -addext 'subjectAltName=IP:127.0.0.1' -addext 'basicConstraints=critical,CA:TRUE' \
  -keyout "$B/qa-tls.key" -out "$B/qa-tls.crt" >/dev/null 2>&1
fi
for v in 1 2; do
 d="$(mktemp -d "$B/build.XXXXXX")"
 mkdir -p "$d"/{classes,dex,res/xml,res/raw,res/values,test-source,assets}
 cp "$B/qa-channel-key" "$d/assets/arena-update-key.txt"
 cp "$B/qa-tls.crt" "$d/res/raw/update_qa_ca.crt"
 first=false; [[ "$v" != 1 ]] || first=true
 printf '<resources><bool name="first_version">%s</bool></resources>\n' "$first" > "$d/res/values/lab.xml"
 cat > "$d/res/xml/update_qa_tls.xml" <<'XML'
<network-security-config>
 <base-config cleartextTrafficPermitted="false"/>
 <domain-config cleartextTrafficPermitted="false">
  <domain includeSubdomains="false">127.0.0.1</domain>
  <trust-anchors><certificates src="@raw/update_qa_ca"/></trust-anchors>
 </domain-config>
</network-security-config>
XML
 cat > "$d/AndroidManifest.xml" <<XML
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="org.arena.update.qa" android:versionCode="$v" android:versionName="$v">
 <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="34"/>
 <uses-permission android:name="android.permission.INTERNET"/>
 <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES"/>
 <application android:label="Arena QA Update" android:debuggable="true" android:allowBackup="false" android:networkSecurityConfig="@xml/update_qa_tls" android:theme="@android:style/Theme.Material.Light.NoActionBar">
  <activity android:name=".LabActivity" android:exported="true"/>
  <activity android:name="org.arena.update.UpdateActivity" android:exported="false"/>
  <receiver android:name="org.arena.update.UpdateResult" android:exported="false"/>
 </application>
</manifest>
XML
 # The guest cannot bind privileged port 443. Only this separate QA build
 # allows high-port loopback; the shared production source still rejects it.
 python3 - "$d/test-source/UpdatePolicy.java" <<'PYQA'
import sys
from pathlib import Path
original=Path('android-update/src/org/arena/update/UpdatePolicy.java').read_text()
needle='(u.getPort()==-1||u.getPort()==443)'
assert original.count(needle)==1
Path(sys.argv[1]).write_text(original.replace(needle,
    '(u.getPort()==-1||u.getPort()==443||("127.0.0.1".equals(host)&&u.getPort()==18443))'))
PYQA
 java -jar "$ECD" -source 8 -target 8 -proc:none -bootclasspath "$JAR:$T/core-lambda-stubs.jar" -d "$d/classes" android-update/src/org/arena/update/{InAppUpdate,UpdateActivity,UpdateResult,UpdateStaging}.java "$d/test-source/UpdatePolicy.java" android-update/lab/{LabActivity,LabDrive}.java
 mapfile -t classes < <(find "$d/classes" -name '*.class')
 "$T/d8" --lib "$JAR" --min-api 26 --output "$d/dex" "${classes[@]}"
 "$T/aapt2" compile --dir "$d/res" -o "$d/res.zip"
 "$T/aapt2" link -I "$JAR" -A "$d/assets" --manifest "$d/AndroidManifest.xml" -o "$d/unsigned.apk" "$d/res.zip"
 (cd "$d/dex" && python3 - "$d/unsigned.apk" <<'PY'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1],'a',zipfile.ZIP_DEFLATED) as archive:
    archive.write('classes.dex')
PY
 )
 "$T/zipalign" -f 4 "$d/unsigned.apk" "$d/aligned.apk"
 "$T/apksigner" sign --ks "$SK" --ks-key-alias qa --ks-pass pass:arena-test-only --out "$B/v$v.apk" "$d/aligned.apk"
 "$T/apksigner" verify --verbose "$B/v$v.apk"
done
cp "$B/v2.apk" "$B/www/v2.apk"
pin=$("$T/apksigner" verify --print-certs "$B/v1.apk" | awk '/certificate SHA-256 digest:/ { print $NF;exit }')
python3 android-update/make_manifest.py "$B/v2.apk" --url https://127.0.0.1/v2.apk --host 127.0.0.1 --certificate-sha256 "$pin" --previous 1 --package org.arena.update.qa --aapt "$T/aapt2" --apksigner "$T/apksigner" | python3 -c 'import json,sys; j=json.load(sys.stdin); j["apk"]=j["apk"].replace("127.0.0.1/","127.0.0.1:18443/"); print(json.dumps(j,sort_keys=True))' > "$B/www/channel.json"
