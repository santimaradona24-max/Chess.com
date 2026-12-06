"""Verify a v2 applied by Android, even if the UI capture itself timed out."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys

src = Path(sys.argv[1])
evidence = Path(os.environ['ARENA_UPDATE_EVIDENCE'])
pair = Path(os.environ['ARENA_UPDATE_PAIR'])
serial = os.environ['ARENA_SERIAL']
assert re.fullmatch(r'emulator-[0-9]+', serial)
A = [os.environ['ARENA_ADB'], '-s', serial, 'shell']
pkg = 'org.arena.update.qa'

def sh(*args):
    return subprocess.check_output(A + list(args), text=True, timeout=30).strip()

package = sh('dumpsys', 'package', pkg)
source = sh('pm', 'list', 'packages', '-i', pkg)
(evidence/'package.txt').write_text(source+'\n'+package+'\n')
assert re.search(r'versionCode=2\b',package), 'PackageManager has no installed v2'
assert ('installer='+pkg in source or 'initiatingPackageName='+pkg in package or 'installerPackageName='+pkg in package),source
preference = sh('run-as',pkg,'cat','shared_prefs/update-qa.xml')
assert preference == (src/'v1-preference.xml').read_text(), 'Original v1 preference did not survive'
apk=sh('pm','path',pkg).splitlines()[0].removeprefix('package:')
assert apk.startswith('/data/app/')
try: actual=sh('sha256sum',apk).split()[0]
except subprocess.CalledProcessError: actual=sh('run-as',pkg,'sha256sum',apk).split()[0]
expected=hashlib.sha256((pair/'v2.apk').read_bytes()).hexdigest()
assert actual==expected and expected in (src/'https.log').read_text(), 'Installed bytes do not match the served v2'
(evidence/'verified.json').write_text(json.dumps({
     'from_version':1,'to_version':2,'sha256':actual,'preference_retained':True,
     'installer_package':pkg,'native_confirmation_observed':(src/'android-confirmation.png').is_file(),
     'transport':'isolated HTTPS','verified_after_ui_wait':True,
},indent=2)+'\n')
print('Verified Android applied v2 from the app: package source, exact APK hash, and preserved v1 preference.')
