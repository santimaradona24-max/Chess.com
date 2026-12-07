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

from PIL import Image, ImageOps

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

def package_installer_visible(focus):
    if any(installer.search(x) for x in focus.splitlines() if 'mCurrentFocus=' in x):
        return True
    activities=sh('dumpsys','activity','activities')
    return any(installer.search(x) for x in activities.splitlines()
               if 'mResumedActivity' in x or 'topResumedActivity' in x)

def buttons_in_prompt(im, lines):
    # Sparse whole-screen OCR misses the teal labels on Android 12. Locate the
    # dialog body first so OCR cannot select an unrelated app or control.
    header=' '.join(row[0] for row in lines if row[2]<im.height*.61)
    if 'arena qa update' not in header or (
        'do you want to update this app' not in header and 'quieres actualizar' not in header
        and 'do you want to install this app' not in header):
        return None
    ys=[row[2] for row in lines if row[0] in ('want','quieres') and im.height*.3<row[2]<im.height*.7]
    if not ys:return None
    y0=int(ys[-1]+im.height*.066)
    y1=min(im.height,int(ys[-1]+im.height*.16))
    x0=im.width//3
    crop=ImageOps.autocontrast(ImageOps.grayscale(im.crop((x0,y0,im.width-14,y1))))
    buf=io.BytesIO()
    crop.resize((crop.width*3,crop.height*3)).save(buf,format='PNG')
    result=subprocess.check_output(['tesseract','stdin','stdout','--psm','7','tsv'],
        input=buf.getvalue(),stderr=subprocess.DEVNULL,timeout=12).decode()
    choices={}
    for r in csv.DictReader(io.StringIO(result),delimiter='\t'):
        k=norm(r['text'])
        if k:
            choices[k]=(x0+(int(r['left'])+int(r['width'])//2)//3,
                        y0+(int(r['top'])+int(r['height'])//2)//3)
    cancel=choices.get('cancel') or choices.get('cancelar')
    accept=next((choices[k] for k in ('update','install','actualizar','instalar') if k in choices),None)
    if not (cancel and accept and abs(accept[1]-cancel[1])<=10 and accept[0]-cancel[0]>=25):
        return None
    return cancel,accept

def allowed_source():
    state=sh('cmd','appops','get',pkg,'REQUEST_INSTALL_PACKAGES')
    return bool(re.search(r'REQUEST_INSTALL_PACKAGES:\s+allow\b',state)),state

def settings_switch(lines,width):
    content=' '.join(row[0] for row in lines)
    if 'arena qa update' not in content or 'install unknown apps' not in content:
        return None
    for i in range(len(lines)-3):
        remaining=lines[i:i+4]
        if ' '.join(row[0] for row in remaining)=='allow from this source':
            ys=[r[2] for r in remaining]
            if max(ys)-min(ys)<=12 and max(r[1] for r in remaining)<width*.8:
                return round(width*.87),round(sum(ys)/len(ys))
    return None

def retry_on_actual_update_page():
    deadline=time.monotonic()+27
    while time.monotonic()<deadline:
        f=sh('dumpsys','window','displays')
        if any(pkg+'/' in l and 'UpdateActivity' in l for l in f.splitlines() if 'mCurrentFocus=' in l):
            im=screen()
            rows=words(im)
            for i in range(len(rows)-2):
                q=rows[i:i+3]
                if ' '.join(r[0] for r in q)=='descargar e instalar' and max(r[2] for r in q)-min(r[2] for r in q)<=12:
                    im.save(root/'android-source-permission-return.png')
                    sh('input','tap',str(round(sum(r[1] for r in q)/3)),str(round(sum(r[2] for r in q)/3)))
                    return
        time.sleep(.45)
    raise AssertionError('Did not return to the visible Descargar e instalar button')

def press_confirm(cancel_first=False):
    deadline=time.monotonic()+160
    last_click=0
    click_count=0
    requested_source=False
    while time.monotonic()<deadline:
        if click_count and version()==2 and not cancel_first:return
        if cancel_first and version()!=1:raise AssertionError('The cancel test must stay on version 1')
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
        if cancel_first and not requested_source:
            setting=any('com.android.settings/' in row and 'ManageExternalSources' in row
                        for row in focus.splitlines() if 'mCurrentFocus=' in row)
            if not setting:
                act=sh('dumpsys','activity','activities')
                setting=any('com.android.settings/' in row and 'ManageExternalSources' in row
                           for row in act.splitlines() if 'mResumedActivity' in row or 'topResumedActivity' in row)
            switch=settings_switch(lines,im.width) if setting else None
            if switch:
                allowed,before_mode=allowed_source()
                assert not allowed,before_mode
                im.save(root/'android-source-permission-denied.png')
                sh('input','tap',str(switch[0]),str(switch[1]))
                for _ in range(10):
                    time.sleep(.3)
                    allowed,after_mode=allowed_source()
                    if allowed:break
                assert allowed,after_mode
                screen().save(root/'android-source-permission-allowed.png')
                (root/'android-source-permission.txt').write_text(before_mode+'\n'+after_mode+'\n')
                requested_source=True
                sh('input','keyevent','KEYCODE_BACK')
                retry_on_actual_update_page()
                continue
        focused_installer=package_installer_visible(focus)
        # Do not tap a similarly named control on any other screen. PackageInstaller
        # must have focus, and the actual dialog must identify the QA application.
        content=' '.join(row[0] for row in lines)
        cancel=next((row for row in lines if row[0] in ('cancel','cancelar')),None)
        if focused_installer and 'arena qa update' in content:
            candidates=[row for row in lines if row[0] in ('update','install','actualizar','instalar')
                        and cancel and abs(row[2]-cancel[2])<=18 and row[1]-cancel[1]>=25]
            points=(cancel[1:],max(candidates,key=lambda row:row[2])[1:]) if candidates else buttons_in_prompt(im,lines)
            if points is not None:
                cancel_point,accept_point=points
                assert accept_point[0]-cancel_point[0]>=25,'Ambiguous Android installer buttons'
                point=cancel_point if cancel_first else accept_point
                if cancel_first:
                    im.save(root/'android-cancellation.png')
                    (root/'cancellation-window.txt').write_text(focus)
                    sh('input','tap',str(point[0]),str(point[1]))
                    time.sleep(2)
                    assert version()==1,'Cancel replaced v1'
                    print('Cancelled the first visible Android PackageInstaller dialog',flush=True)
                    return
                im.save(root/'android-confirmation.png')
                (root/'confirmation-window.txt').write_text(focus)
                sh('input','tap',str(point[0]),str(point[1]))
                print('Confirmed the visible Android PackageInstaller dialog',flush=True)
                last_click=time.monotonic()
                click_count+=1
        time.sleep(.8)
    screen().save(root/'confirmation-unverified.png')
    raise AssertionError('The native PackageInstaller cancel button was not verified' if cancel_first else
                         'The native PackageInstaller confirmation did not result in version 2')

try:
    assert version()==1, 'Clean starting package must be v1'
    # ADB seeds v1 only; the driver in that APK activates the real UpdateActivity
    # controls once views are enabled. UpdateActivity still requires Android consent.
    launch=sh('am','start','-W','-n',pkg+'/.LabActivity','--ez','native_auto','true',timeout=90)
    assert 'Status: ok' in launch,launch
    before=prefs()
    assert 'only-written-in-v1-f8d2' in before,before
    (root/'v1-preference.xml').write_text(before)
    press_confirm(cancel_first=True)
    press_confirm()
    assert 'Verified cancellation in the real updater UI' in adb('logcat','-d','-s','ArenaUpdateQA:I','*:S')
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
        'native_confirmation_observed':True,'native_cancel_retry_observed':True,'transport':'isolated HTTPS'
    },indent=2)+'\n')
    print('Verified version 2 through production InAppUpdate, exact APK digest, and unchanged v1 preference.',flush=True)
finally:
    try:(root/'logcat.txt').write_text(adb('logcat','-d','-t','1000'))
    except subprocess.SubprocessError:pass
    try:(root/'updater-events.txt').write_text(adb('logcat','-d','-s','ArenaUpdateQA:I','PackageInstaller:V','PackageInstallerSession:V','*:S'))
    except subprocess.SubprocessError:pass


