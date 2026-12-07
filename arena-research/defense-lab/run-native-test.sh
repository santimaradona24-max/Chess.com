#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?}"
tool="$ANDROID_HOME/build-tools/34.0.0"
android="$ANDROID_HOME/platforms/android-34/android.jar"
job="${RUNNER_TEMP:?}/arena-starter-isolated"
mkdir -p "$job"/{classes,host,dex,avd,evidence}
export ANDROID_AVD_HOME="$job/avd"
javac --release 8 -d "$job/host" src/org/arena/defenselab/{StarterDefenseJoin,TrialSequence}.java test/StarterDefenseJoinTest.java
java -cp "$job/host" StarterDefenseJoinTest | tee "$job/evidence/host.txt"
javac --release 8 -cp "$android" -d "$job/classes" src/org/arena/defenselab/*.java
find "$job/classes" -name '*.class' -print | sort > "$job/classes.list"
"$tool/d8" --lib "$android" --min-api 26 --output "$job/dex" @"$job/classes.list"
"$tool/aapt2" link -I "$android" --manifest AndroidManifest.xml -o "$job/base.apk"
(cd "$job/dex";zip -q "$job/base.apk" classes.dex)
"$tool/zipalign" 4 "$job/base.apk" "$job/aligned.apk"
keytool -genkeypair -keystore "$job/ephemeral.p12" -storetype PKCS12 -storepass demo-unused     -alias ephemeral -keyalg RSA -keysize 2048 -dname "CN=Isolated Starter Test" -validity 2 >/dev/null
"$tool/apksigner" sign --ks "$job/ephemeral.p12" --ks-pass pass:demo-unused     --out "$job/lab.apk" "$job/aligned.apk"
"$tool/apksigner" verify "$job/lab.apk"
test -e /dev/kvm
sudo chmod a+rw /dev/kvm
image='system-images;android-34;default;x86_64'
sdkmanager emulator "$image"
printf 'no\n' | avdmanager create avd -f -n ArenaDefenseStandalone -k "$image"
export ARENA_LAB_SERIAL=emulator-5572 ARENA_LAB_DIR="$job/evidence" ARENA_LAB_ADB="$ANDROID_HOME/platform-tools/adb"
"$ARENA_LAB_ADB" start-server
"$ANDROID_HOME/emulator/emulator" -avd ArenaDefenseStandalone -port 5572 -no-window -no-audio -gpu swiftshader -memory 2048 -no-metrics -no-snapshot -no-boot-anim > "$job/evidence/emulator.log" 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
adbx() { "$ARENA_LAB_ADB" -s "$ARENA_LAB_SERIAL" "$@"; }
for n in $(seq 1 90); do
    if [[ "$(timeout 4 "$ARENA_LAB_ADB" -s "$ARENA_LAB_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then break; fi
    kill -0 "$pid" 2>/dev/null || { tail -45 "$job/evidence/emulator.log" >&2; exit 1; }
    sleep 2
done
[[ "$(adbx shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]
adbx wait-for-device
adbx shell wm size 480x1093
adbx shell wm density 240
adbx shell input keyevent KEYCODE_WAKEUP
adbx shell wm dismiss-keyguard
adbx install -r "$job/lab.apk"
adbx shell dumpsys package org.arena.defenselab > "$job/evidence/package.txt"
! grep -Fq 'android.permission.INTERNET' "$job/evidence/package.txt"
! grep -Fq 'android.permission.SYSTEM_ALERT_WINDOW' "$job/evidence/package.txt"
python test/native_canvas_probe.py
