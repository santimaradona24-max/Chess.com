import pathlib,re,subprocess,sys,time,xml.etree.ElementTree as ET
pkg='org.chessvision.human.practice'
dst=pathlib.Path(sys.argv[2])
def adb(*args,timeout=45,check=True):
    return subprocess.run(['adb',*args],capture_output=True,check=check,timeout=timeout).stdout
def tree():
    adb('shell','uiautomator','dump','/sdcard/human.xml')
    return ET.fromstring(adb('shell','cat','/sdcard/human.xml'))
def wait(regex,timeout=75):
    end=time.monotonic()+timeout
    while time.monotonic()<end:
        try:
            for n in tree().iter('node'):
                t=n.get('text','')
                if t.startswith('No pude preparar') or t.startswith('No pude calcular'):raise AssertionError(t)
                if re.search(regex,t):return n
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
try:
    adb('install','--no-incremental',sys.argv[1],timeout=120)
    assert adb('shell','pm','path',pkg).startswith(b'package:')
    adb('shell','cmd','connectivity','airplane-mode','enable')
    assert adb('shell','settings','get','global','airplane_mode_on').strip()==b'1'
    adb('shell','svc','wifi','disable',check=False)
    adb('shell','svc','data','disable',check=False)
    adb('shell','am','start','-W','-n',pkg+'/com.chessvision.lab.HumanPracticeActivity')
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
    # Native AlertDialog can draw the positive label in caps.
    n=wait(r'(?i)^rendirse$')
    for candidate in tree().iter('node'):
        if candidate.get('resource-id','').endswith(':id/button1'):
            n=candidate;break
    tap(n)
    wait('^Partida terminada por rendición')
    outcome=wait('Partida terminada sin conexión|iniciá sesión|No se pudo conectar')
    (dst/'qa-android.txt').write_text('Motor local: '+uci+'\nRendición sin conexión: '+outcome.get('text','')+'\n')
finally:
    logs=adb('logcat','-d','-b','all',timeout=30,check=False)
    (dst/'android-logcat.txt').write_bytes(logs)
if re.search(rb'(?:Process:|ANR in)\s+org\.chessvision\.human\.practice',logs):
    raise RuntimeError('Fallo de Android')
