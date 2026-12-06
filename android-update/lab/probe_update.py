"""On-device loopback update: validate content, launch Android confirmation and inspect data."""
import csv
import hashlib
import io
import os
from pathlib import Path
import re
import subprocess
import time
import unicodedata
from PIL import Image

root=Path(os.environ['ARENA_UPDATE_EVIDENCE'])
pair=Path(os.environ['ARENA_UPDATE_PAIR'])
command=[os.environ['ARENA_ADB'],'-s',os.environ['ARENA_SERIAL']]
assert os.environ['ARENA_SERIAL'].startswith('emulator-')
pkg='org.arena.update.qa'
known_installer=re.compile(r'(?:com\.(?:google|android)\.android\.packageinstaller|com\.android\.packageinstaller|com\.(?:google\.android|android)\.permissioncontroller)')

def adb(*args,binary=False,timeout=25):
    return subprocess.check_output(command+list(args),timeout=timeout,text=not binary)
def sh(*args):return adb('shell',*args).strip()
def version():
    package=sh('dumpsys','package',pkg)
    match=re.search(r'versionCode=(\d+)',package)
    return int(match.group(1)) if match else None
def focus():
    dump=sh('dumpsys','window','displays')
    return next((s for s in dump.splitlines() if 'mCurrentFocus=' in s),'')
def shot():
    return Image.open(io.BytesIO(adb('exec-out','screencap','-p',binary=True))).convert('RGB')
def lower(s):
    plain=unicodedata.normalize('NFKD',s).encode('ascii','ignore').decode()
    return ' '.join(re.findall(r'[a-z0-9]+',plain.casefold()))
def read(im,mode=11,tx=0,ty=0,scale=1):
    buf=io.BytesIO()
    im.save(buf,format='PNG')
    out=subprocess.check_output(['tesseract','stdin','stdout','--psm',str(mode),'tsv'],
                                input=buf.getvalue(),timeout=12,stderr=subprocess.DEVNULL)
    lines={}
    for row in csv.DictReader(io.StringIO(out.decode()),delimiter='\t'):
        if not row.get('text','').strip():continue
        index=tuple(row[k] for k in ('block_num','par_num','line_num'))
        x,y,w,h=(int(row[k]) for k in ('left','top','width','height'))
        lines.setdefault(index,[]).append((row['text'],tx+x//scale,ty+y//scale,tx+(x+w)//scale,ty+(y+h)//scale))
    return list(lines.values())
def find(lines,label,*,exact=False):
    expected=lower(label)
    for line in lines:
        for i in range(len(line)):
            for j in range(i+1,len(line)+1):
                z=line[i:j]
                if exact and (i!=0 or j!=len(line)):
                    # The installer sometimes places both controls in one OCR line.
                    if lower(' '.join(t[0] for t in line)) not in ('cancel update','cancel install','update cancel'):
                        continue
                if lower(' '.join(x[0] for x in z))==expected:
                    return ((z[0][1]+z[-1][3])//2,(min(x[2] for x in z)+max(x[4] for x in z))//2)
    if not exact:
        for a,b in zip(lines,lines[1:]):
            top=min(word[2] for word in a)
            bottom=max(word[4] for word in b)
            middle_gap=min(word[2] for word in b)-max(word[4] for word in a)
            if 0<=middle_gap<=16 and lower(' '.join(word[0] for word in a+b))==expected:
                return ((min(word[1] for word in a+b)+max(word[3] for word in a+b))//2,(top+bottom)//2)
    return None
def wait_text(label,name,*,click=False,system=False,seconds=60,retry_after_anr=None):
    alternatives=(label,) if isinstance(label,str) else label
    replay=False
    deadline=time.monotonic()+seconds
    while time.monotonic()<deadline:
        im=shot()
        stage=focus() if system else ''
        x,y=0,int(im.height*(.34 if system else .02)); w,h=im.size
        view=im.crop((x,y,w,int(h*(.83 if system else .62))))
        lines=read(view.resize((view.width*2,view.height*2)),11,x,y,2)
        flattened=lower(' '.join(word[0] for line in lines for word in line))
        if 'system ui' in flattened and 'responding' in flattened:
            back=find(lines,'Wait',exact=True)
            if back:
                im.save(root/'system-ui-stall.png')
                sh('input','tap',*(str(v) for v in back))
                replay=bool(retry_after_anr)
                continue
        if system and not (known_installer.search(stage) or 'arena qa update' in flattened):
            time.sleep(.4)
            continue
        match=next((hit for text in alternatives if (hit:=find(lines,text,exact=system))),None)
        if not match and not system:
            compact=read(im,6)
            match=next((hit for text in alternatives if (hit:=find(compact,text))),None)
            if not click and not match:
                phrases=[lower(' '.join(word[0] for line in block for word in line)) for block in (lines,compact)]
                if any(lower(text) in joined for text in alternatives for joined in phrases):
                    match=(0,0)
        if match:
            im.save(root/f'{name}.png')
            if click:
                sh('input','tap',*(str(v) for v in match))
            return
        if replay and retry_after_anr:
            point=find(lines,retry_after_anr)
            if point:
                im.save(root/f'{name}-retry-after-anr.png')
                sh('input','tap',*(str(v) for v in point))
                replay=False
        time.sleep(.4)
    shot().save(root/f'{name}-unconfirmed.png')
    raise AssertionError(f'not observed: {name}')

def install_button():
    wait_text('Descargar e instalar','download-button',click=True)
def offer():
    wait_text('Buscar actualización','check-button',click=True)
    wait_text('Hay una actualización disponible','offer',retry_after_anr='Buscar actualización')
def confirm(button):
    wait_text('Abrir confirmación de Android','pending-installer',click=True,retry_after_anr='Descargar e instalar')
    allowed=(button,'Install','Actualizar','Instalar') if button=='Update' else (button,'Cancelar')
    wait_text(allowed,'android-'+button.lower(),click=True,system=True)
def assert_version(want):
    found=version()
    assert found==want,(want,found)

try:
    assert_version(1)
    out=sh('am','start','-W','-n',pkg+'/.LabActivity')
    assert 'Status: ok' in out,out
    # First HTTP response has the expected size, but different bytes.
    real=(pair/'v2.apk').read_bytes()
    staged=pair/'www'/'v2.apk'
    if os.environ.get("ARENA_QA_INSTALL_ONLY")!="1":
        bad=bytearray(real)
        bad[len(bad)//2]^=1
        temp=staged.with_suffix('.tmp')
        temp.write_bytes(bad)
        temp.replace(staged)
        try:
            offer()
            install_button()
            wait_text('No se pudo verificar o preparar la actualización','rejected-bad-hash',retry_after_anr='Descargar e instalar')
            assert_version(1)
            expected=f"PAYLOAD_COMPLETE {len(bad)} {hashlib.sha256(bad).hexdigest()}"
            assert expected in (root/'https.log').read_text(),'server did not deliver the complete damaged payload'
            print('APK with mismatched SHA-256 rejected; v1 unchanged',flush=True)
        finally:
            temp.write_bytes(real)
            temp.replace(staged)
        offer()
        install_button()
        confirm('Cancel')
        wait_text('Actualización cancelada','cancelled')
        assert_version(1)
        print('Android confirmation cancelled; v1 unchanged',flush=True)
    offer()
    install_button()
    confirm('Update')
    end=time.monotonic()+90
    while time.monotonic()<end:
        if version()==2:break
        time.sleep(1)
    assert_version(2)
    expected=f"PAYLOAD_COMPLETE {len(real)} {hashlib.sha256(real).hexdigest()}"
    assert expected in (root/'https.log').read_text(),'server did not deliver the complete v2'
    prefs=sh('run-as',pkg,'cat','shared_prefs/update-qa.xml')
    assert 'only-written-in-v1-f8d2' in prefs,prefs
    (root/'verified.txt').write_text('PackageInstaller upgraded v1 to v2; original preference retained.\n')
    print('Android PackageInstaller applied v2 and preserved v1 data',flush=True)
finally:
    try:(root/'logcat.txt').write_text(adb('logcat','-d','-t','500'))
    except subprocess.SubprocessError as error:
        (root/'logcat-unavailable.txt').write_text(str(error))
