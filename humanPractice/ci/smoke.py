import pathlib,re,subprocess,sys,time,xml.etree.ElementTree as ET
pkg='org.chessvision.human.indigo'
dst=pathlib.Path(sys.argv[2])
def adb(*args,timeout=45,check=True):
    return subprocess.run(['adb',*args],capture_output=True,check=check,timeout=timeout).stdout
def tree():
    adb('shell','uiautomator','dump','/sdcard/human.xml')
    return ET.fromstring(adb('shell','cat','/sdcard/human.xml'))
def wait(regex,timeout=75,field='text'):
    end=time.monotonic()+timeout
    while time.monotonic()<end:
        try:
            for n in tree().iter('node'):
                t=n.get('text','')
                if t.startswith('No pude preparar') or t.startswith('No pude calcular'):raise AssertionError(t)
                if re.search(regex,n.get(field,'')):return n
        except(subprocess.SubprocessError,ET.ParseError):pass
        time.sleep(1)
    raise RuntimeError(f'No apareció {regex}')
def tap(n):
    l,t,r,b=map(int,re.findall(r'\d+',n.attrib['bounds']))
    adb('shell','input','tap',str((l+r)//2),str((t+b)//2))
def img(name):
    p=adb('exec-out','screencap','-p')
    assert p[:8]==b'\x89PNG\r\n\x1a\n' and len(p)>3000
    (dst/name).write_bytes(p)

def window(state, timeout=30):
    title = 'HumanMiniBoard-' + state
    end=time.monotonic()+timeout
    while time.monotonic()<end:
        dump=adb('shell','dumpsys','window','windows').decode(errors='replace')
        chunks=re.split(r'(?m)^\s*Window #\d+ ',dump)
        for c in chunks[1:]:
            if title not in c.splitlines()[0]:continue
            match=re.search(r'(?i)\b(?:mFrame|frame)=\[\s*(\d+),\s*(\d+)\]\[\s*(\d+),\s*(\d+)\]',c)
            if match:
                rect=tuple(map(int,match.groups()))
                if rect[2]>rect[0] and rect[3]>rect[1]:return rect
        (dst/'windows.txt').write_text(dump)
        time.sleep(.5)
    raise AssertionError('No overlay bounds: '+title)
def press(x,y):
    adb('shell','input','tap',str(x),str(y))
def prefs():
    return ET.fromstring(adb('shell','run-as',pkg,'cat','shared_prefs/manual_board.xml'))
def first_uci():
    end=time.monotonic()+50
    while time.monotonic()<end:
        try:
            return next(p.text for p in prefs() if p.get('name')=='moves' and p.text)
        except (StopIteration,subprocess.SubprocessError,ET.ParseError):time.sleep(.5)
    raise AssertionError('The floating board never recorded its engine move')
def overlay_test(legal):
    adb('shell','cmd','appops','set',pkg,'SYSTEM_ALERT_WINDOW','allow')
    adb('shell','am','force-stop',pkg)
    adb('shell','am','start','-W','-n',pkg+'/com.chessvision.lab.ManualActivity')
    button=wait('^Blancas$',timeout=30,field='content-desc')
    img('indigo-portada.png')
    tap(button)
    first=first_uci()
    assert first in legal,first
    l,t,r,b=window('open')
    img('indigo-minitablero.png')
    press(r-104,t+35)
    x,y,rr,bb=window('closed')
    assert rr-x==88 and bb-y<b-t
    img('indigo-minimizado.png')
    adb('shell','input','swipe',str(x+43),str(y+35),str(x+143),str(y+185),'450')
    xx,yy,_,_=window('closed')
    assert xx>x and yy>y,((x,y),(xx,yy))
    press(xx+43,yy+35)
    window('open')
    assert first==first_uci()
    img('indigo-restaurado.png')
    # Close via the visible top-right control.
    l,t,r,b=window('open')
    press(r-40,t+35)
    end=time.monotonic()+15
    while time.monotonic()<end:
        if 'HumanMiniBoard-open' not in adb('shell','dumpsys','window','windows').decode(errors='replace'):
            return first
        time.sleep(.5)
    raise AssertionError('Overlay did not close')

try:
    adb('install','--no-incremental',sys.argv[1],timeout=120)
    assert adb('shell','pm','path',pkg).startswith(b'package:')
    adb('shell','cmd','connectivity','airplane-mode','enable')
    assert adb('shell','settings','get','global','airplane_mode_on').strip()==b'1'
    adb('shell','svc','wifi','disable',check=False)
    adb('shell','svc','data','disable',check=False)
    adb('shell','am','start','-W','-n',pkg+'/com.chessvision.lab.ManualActivity')
    tap(wait('Práctica Human'))
    wait('^Elegí blancas o negras')
    img('indigo-inicio.png')
    black=wait('^Jugar con negras$')
    assert black.get('enabled')=='true'
    tap(black)
    msg=wait(r'^Tu turno · [a-h][12][a-h][1-4]$',100).get('text')
    uci=msg.split()[-1]
    legal={f'{f}2{f}{r}' for f in 'abcdefgh' for r in '34'}|{'b1a3','b1c3','g1f3','g1h3'}
    assert uci in legal,uci
    img('indigo-partida.png')
    # Swipe toward the bottom so the account and resignation controls are visible.
    adb('shell','input','swipe','130','600','130','250','390',check=False)
    tap(wait('^Rendirse$'))
    wait('¿Dar por terminada la partida')
    confirmation=next(n for n in tree().iter('node') if n.get('resource-id','').endswith(':id/button1'))
    assert confirmation.get('text','').casefold()=='rendirse'
    tap(confirmation)
    wait('^Partida terminada por rendición')
    outcome=wait('Partida terminada sin conexión|iniciá sesión|No se pudo conectar')
    first=overlay_test(legal)
    (dst/'qa-android.txt').write_text('Minitablero: '+first+' · minimizado, movido, restaurado y cerrado\n'+'Motor local: '+uci+'\nRendición sin conexión: '+outcome.get('text','')+'\n')
finally:
    logs=adb('logcat','-d','-b','all',timeout=30,check=False)
    (dst/'android-logcat.txt').write_bytes(logs)
if re.search(rb'(?:Process:|ANR in)\s+org\.chessvision\.human\.indigo',logs):
    raise RuntimeError('Fallo de Android')
