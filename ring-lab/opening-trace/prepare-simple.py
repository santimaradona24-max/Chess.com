#!/usr/bin/env python3
from pathlib import Path
import shutil
import sys

lab=Path(sys.argv[1])
root=Path.cwd()
c=root/'android-capture/src/org/arena/capture'
shutil.copyfile(lab/'SimpleOpeningActivity.java',c/'MainActivity.java')

def change(path, old, new):
    text=path.read_text()
    if text.count(old)!=1:
        raise SystemExit(f'Unexpected standalone baseline in {path}: {old[:65]}')
    path.write_text(text.replace(old,new,1))

change(c/'CaptureService.java',
    '''        labStandardPilot=ReleaseChannel.ENABLE_OPENING_PILOT&&request!=null
            &&request.getBooleanExtra("known-starter-1v1-pilot",false);''',
    '''        // This APK contains only the explicit opening test. No opt-in switch.
        labStandardPilot=ReleaseChannel.ENABLE_OPENING_PILOT;
        if(!labStandardPilot){finish("opening-bank-unavailable");return START_NOT_STICKY;}''')

p=root/'android-capture/probe_capture.py'
change(p,'''    if os.environ.get('ARENA_WIRED_MOTION')=='1':
        switch='Probar apertura 1 contra 1'
        tap(switch,capture)
        poll(lambda:any(node.get('text')==switch and node.get('checked')=='true' for node in ui()))
    tap('Activar botón flotante',capture)
    poll(consent_ui,seconds=65)
    confirm_consent()
''','''    start_label='Iniciar prueba 1v1'
    def simple_menu():
        return sorted(node.get('text') for node in ui() if node.get('package')==capture
                      and node.get('class')=='android.widget.Button')
    poll(lambda:simple_menu()==['Copiar diagnóstico',start_label])
    shot('two-buttons')
    tap(start_label,capture)
    poll(consent_ui,seconds=65)
    sh('input','keyevent','KEYCODE_BACK')
    poll(lambda:capture in focus() and not consent_ui())
    assert 'FIRST_FRAME' not in logs() and 'FLOAT_READY' not in logs(), 'cancel armed capture'
    tap(start_label,capture)
    poll(consent_ui,seconds=65)
    confirm_consent()
''')
change(p,"    poll(lambda:'MOTION_START' in logs(),seconds=20)",
         "    poll(lambda:'MOTION_START' in logs(),seconds=20)\n"
         "    assert 'CAPTURA inicio modoApertura=1' in logs(), 'opening did not arm without an extra switch'")
