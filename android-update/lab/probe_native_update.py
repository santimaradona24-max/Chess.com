"""Confirm the actual system installation started by the production updater UI."""
import csv
import hashlib
import io
import json
import os
from pathlib import Path
import re
import subprocess
import time
import unicodedata

from PIL import Image

root = Path(os.environ['ARENA_UPDATE_EVIDENCE'])
pair = Path(os.environ['ARENA_UPDATE_PAIR'])
serial = os.environ['ARENA_SERIAL']
assert re.fullmatch(r'emulator-[0-9]+', serial)
command = [os.environ['ARENA_ADB'], '-s', serial]
pkg = 'org.arena.update.qa'

installer = re.compile(r'\b(?:com\.google\.android\.packageinstaller|com\.android\.packageinstaller|com\.(?:google\.android|android)\.permissioncontroller)/')

def adb(*args, binary=False, timeout=45):
    return subprocess.check_output(command + list(args), timeout=timeout, text=not binary)

def sh(*args, timeout=45):
    return adb('shell', *args, timeout=timeout).strip()

def version():
    match = re.search(r'versionCode=(\d+)', sh('dumpsys', 'package', pkg))
    return int(match.group(1)) if match else None

def prefs():
    return sh('run-as', pkg, 'cat', 'shared_prefs/update-qa.xml')

def norm(s):
    return ' '.join(re.findall(r'[a-z0-9]+', unicodedata.normalize('NFKD', s).encode('ascii', 'ignore').decode().lower()))

def screen():
    return Image.open(io.BytesIO(adb('exec-out', 'screencap', '-p', binary=True))).convert('RGB')

def words(im):
    buf=io.BytesIO()
    im.resize((im.width*2, im.height*2)).save(buf, format='PNG')
    result=subprocess.check_output(['tesseract','stdin','stdout','--psm','11','tsv'],
                                   input=buf.getvalue(),stderr=subprocess.DEVNULL,timeout=15).decode()
    rows=[]
    for r in csv.DictReader(io.StringIO(result),delimiter='\t'):
        if r['text'].strip():
            rows.append((norm(r['text']), (int(r['left'])+int(r['width'])//2)//2, (int(r['top'])+int(r['height'])//2)//2))
    return rows

def frozen_dialog(lines):
    txt=' '.join(v[0] for v in lines)
    return ('system ui' in txt or 'arena qa update' in txt) and 'responding' in txt

def press_confirm():
    deadline=time.monotonic()+160
    last_click=0
    click_count=0
    while time.monotonic()<deadline:
        if click_count and version()==2: return
        im=screen()
        lines=words(im)
        if frozen_dialog(lines):
            wait=next((row for row in lines if row[0]=='wait'),None)
            if wait:
                im.save(root/'android-stall.png')
                sh('input','tap',str(wait[1]),str(wait[2]))
                time.sleep(1)
                continue
        if time.monotonic()-last_click<4:
            time.sleep(.7)
            continue
        focus=sh('dumpsys','window','displays')
        focused_installer=any(installer.search(x) for x in focus.splitlines() if 'mCurrentFocus=' in x)
        # Do not tap a similarly named control on any other screen. PackageInstaller
        # must have focus, and the actual dialog must identify the QA application.
        content=' '.join(row[0] for row in lines)
        cancel=next((row for row in lines if row[0] in ('cancel','cancelar')),None)
        if focused_installer and 'arena qa update' in content and cancel:
            candidates=[row for row in lines if row[0] in ('update','install','actualizar','instalar')
                        and abs(row[2]-cancel[2])<=18 and abs(row[1]-cancel[1])>=25]
            if candidates:
                button=max(candidates,key=lambda row:row[2])
                im.save(root/'android-confirmation.png')
                (root/'confirmation-window.txt').write_text(focus)
                sh('input','tap',str(button[1]),str(button[2]))
                print('Confirmed the visible Android PackageInstaller dialog',flush=True)
                last_click=time.monotonic()
                click_count+=1
        time.sleep(.8)
    screen().save(root/'confirmation-unverified.png')
    raise AssertionError('The native PackageInstaller confirmation did not result in version 2')

try:
    assert version()==1, 'Clean starting package must be v1'
    # ADB seeds v1 only; the driver in that APK activates the real UpdateActivity
    # controls once views are enabled. UpdateActivity still requires Android consent.
    launch=sh('am','start','-W','-n',pkg+'/.LabActivity','--ez','native_auto','true',timeout=90)
    assert 'Status: ok' in launch,launch
    before=prefs()
    assert 'only-written-in-v1-f8d2' in before,before
    (root/'v1-preference.xml').write_text(before)
    press_confirm()
    after=prefs()
    assert before==after,(before,after)
    (root/'v2-preference.xml').write_text(after)
    expected=hashlib.sha256((pair/'v2.apk').read_bytes()).hexdigest()
    log=(root/'https.log').read_text()
    assert expected in log,'HTTPS server did not deliver the full exact v2'
    location=sh('pm','path',pkg).splitlines()[0].removeprefix('package:')
    assert location.startswith('/data/app/'), location
    try: confirm_hash=sh('sha256sum',location).split()[0]
    except subprocess.CalledProcessError:
        confirm_hash=sh('run-as',pkg,'sha256sum',location).split()[0]
    assert confirm_hash==expected,(confirm_hash,expected)
    installer_info=sh('pm','list','packages','-i',pkg)
    package_dump=sh('dumpsys','package',pkg)
    assert ('installer='+pkg in installer_info or 'initiatingPackageName='+pkg in package_dump
            or 'installerPackageName='+pkg in package_dump),installer_info
    (root/'v2-package-source.txt').write_text(installer_info+'\n'+package_dump+'\n')
    (root/'verified.json').write_text(json.dumps({
        'from_version':1,'to_version':version(),'sha256':confirm_hash,
        'preference_retained':True,'installer_package':pkg,
        'native_confirmation_observed':True,'transport':'isolated HTTPS'
    },indent=2)+'\n')
    print('Verified version 2 through production InAppUpdate, exact APK digest, and unchanged v1 preference.',flush=True)
finally:
    try:(root/'logcat.txt').write_text(adb('logcat','-d','-t','1000'))
    except subprocess.SubprocessError:pass
    try:(root/'updater-events.txt').write_text(adb('logcat','-d','-s','ArenaUpdateQA:I','PackageInstaller:V','PackageInstallerSession:V','*:S'))
    except subprocess.SubprocessError:pass
