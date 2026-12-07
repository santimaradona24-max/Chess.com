"""Actual Android permission dialog, captured frames, and overlay lifecycle; emulator only."""
import io
import csv
import os
from pathlib import Path
import re
import time
import subprocess
import xml.etree.ElementTree as ET
from PIL import Image

root=Path(os.environ['ARENA_EVIDENCE'])
serial=os.environ['ARENA_SERIAL']
assert serial.startswith('emulator-')
command=[os.environ['ARENA_ADB'],'-s',serial]
def adb(*args,binary=False,timeout=40):
    return subprocess.check_output(command+list(args),timeout=timeout,text=not binary)
def sh(*args):
    return adb('shell',*args).strip()
def poll(fn, seconds=40):
    end=time.monotonic()+seconds
    while time.monotonic()<end:
        if result:=fn():return result
        time.sleep(.4)
    raise AssertionError(f'Unconfirmed: {fn.__name__}')
def logs():
    return adb('logcat','-d','-s','ArenaCapture:I','ArenaFixture:I','AndroidRuntime:E')
def shot(name):
    raw=adb('exec-out','screencap','-p',binary=True)
    (root/(name+'.png')).write_bytes(raw)
    return Image.open(io.BytesIO(raw)).convert('RGB')
def green(image):
    w,h=image.size
    return sum(1 for x in range(w//2-55,w//2+55) for y in range(h//2-75,h//2+75)
               if (lambda rgb:rgb[1]-rgb[0]>60 and rgb[1]-rgb[2]>45)(image.getpixel((x,y))))
def focus():
    window=sh('dumpsys','window','displays')
    focus=next((x.strip() for x in window.splitlines() if 'mCurrentFocus=' in x),'')
    (root/'focus-latest.txt').write_text(focus)
    return focus
def ui():
    try:
        sh('uiautomator','dump','/data/local/tmp/arena-capture.xml')
        data=sh('cat','/data/local/tmp/arena-capture.xml')
        return list(ET.fromstring(data).iter('node'))
    except (subprocess.SubprocessError,ET.ParseError):
        return []
def tap(label,package=None):
    def find():
        for element in ui():
            if (element.get('text','').casefold()==label.casefold()
                and (package is None or element.get('package')==package)):
                return element.get('bounds')
        return None
    def visual():
        current=focus()
        if package and package not in current and package!="org.arena.capture":
            return None
        raw=adb('exec-out','screencap','-p',binary=True)
        # The software compositor can report zero focus and reflow the buttons
        # when status grows to two lines. Confirm the actual title and button.
        if package=="org.arena.capture" and label in ("Compartir pantalla","Detener captura"):
            im=Image.open(io.BytesIO(raw)).convert("RGB")
            if im.size==(480,960):
                def ocr(b,psm="7"):
                    buf=io.BytesIO()
                    im.crop(b).save(buf,format="PNG")
                    return subprocess.check_output(["tesseract","stdin","stdout","--psm",psm],
                                                     input=buf.getvalue(),timeout=8).decode().strip().casefold()
                if package not in current and "arena" not in ocr((30,200,448,350),"6"):
                    return None
                positions=[]
                for y in range(535,773):
                    pixels=[im.getpixel((x,y)) for x in range(42,438,6)]
                    if sum(1 for c in pixels if min(c)>120 and max(c)-min(c)<20)>.6*len(pixels):
                        positions.append(y)
                groups=[]
                for y in positions:
                    if groups and y-groups[-1][-1]<=2:groups[-1].append(y)
                    else:groups.append([y])
                for group in groups:
                    if len(group)<30:continue
                    section=(42,group[0],438,group[-1]+1)
                    if ocr(section)==label.casefold():
                        l,t,r,b=section
                        return f"[{l},{t}][{r},{b}]"
        def searchable():
            yield raw,0,0,1,11
            if package=="com.android.systemui":
                im=Image.open(io.BytesIO(raw)).convert("RGB")
                x,y=0,im.height*2//5
                region=im.crop((x,y,im.width,im.height*4//5))
                buf=io.BytesIO()
                region.resize((region.width*2,region.height*2)).save(buf,format="PNG")
                yield buf.getvalue(),x,y,2,6
        for image,ox,oy,scale,mode in searchable():
            data=subprocess.check_output(['tesseract','stdin','stdout','--psm',str(mode),'tsv'],
                                         input=image,timeout=8).decode()
            match=find_words(data,label)
            if match:
                l,t,r,b=match
                return f'[{ox+l//scale},{oy+t//scale}][{ox+r//scale},{oy+b//scale}]'
        return None
    coords=poll(lambda:visual() or find())
    x1,y1,x2,y2=map(int,re.findall(r'\d+',coords))
    sh('input','tap',str((x1+x2)//2),str((y1+y2)//2))
def find_words(data,label):
        lines={}
        for word in csv.DictReader(io.StringIO(data),delimiter='\t'):
            if not word.get('text','').strip():continue
            key=tuple(word[k] for k in ('block_num','par_num','line_num'))
            lines.setdefault(key,[]).append(word)
        target=label.casefold().split()
        for words in lines.values():
            for i in range(len(words)-len(target)+1):
                part=words[i:i+len(target)]
                if [w['text'].casefold() for w in part]!=target:continue
                l=min(int(w['left']) for w in part)
                t=min(int(w['top']) for w in part)
                r=max(int(w['left'])+int(w['width']) for w in part)
                b=max(int(w['top'])+int(w['height']) for w in part)
                return l,t,r,b
        return None
def clear_systemui_anr(screen):
    # System UI in the TCG lab can stall after switching immersive windows.
    # Screenshot confirmation is independent of the unreliable focus field.
    w,h=screen.size
    region=screen.crop((int(w*.07),int(h*.37),int(w*.93),int(h*.55)))
    data=io.BytesIO()
    region.save(data,format="PNG")
    title=subprocess.check_output(["tesseract","stdin","stdout","--psm","6"],
                                  input=data.getvalue(),timeout=10).decode().casefold()
    if "system ui" in title and "responding" in title:
        tap("Wait")
        print("Emulator System UI stalled; acknowledged Wait",flush=True)
        return True
    return False

def start(pkg):
    output=sh('am','start','-W','-n',f'org.arena.{pkg}/.MainActivity')
    assert 'Status: ok' in output,output
def pixels_near(image,x,y):
    return sum(1 for ix in range(max(0,x-22),min(x+23,image.width))
                  for iy in range(max(0,y-22),min(y+23,image.height))
                  if (lambda p:p[1]-p[0]>48 and p[1]-p[2]>32)(image.getpixel((ix,iy))))
def dismiss_immersive_tutorial(stem):
    # On a fresh API 36 emulator, Android can dim the entire fixture with its
    # first-use fullscreen tutorial. A dimmed board is not game input.
    def tutorial_button(screen):
        region=screen.crop((0,0,screen.width,screen.height//2))
        data=io.BytesIO()
        region.save(data,format='PNG')
        tsv=subprocess.check_output(['tesseract','stdin','stdout','--psm','11','tsv'],
                                    input=data.getvalue(),timeout=10).decode()
        if not find_words(tsv,'Viewing full screen'):
            return None
        # White text on the dark Material button is often missed by normal
        # page OCR. Isolate the blue button, then OCR its inverted center.
        screen=screen.convert('RGB')
        pixels=screen.load()
        blue=[]
        for y in range(screen.height//4,screen.height*2//5):
            for x in range(screen.width*3//5,screen.width):
                r,g,b=pixels[x,y]
                if 35<r<110 and 45<g<135 and b-r>45 and b-g>30:
                    blue.append((x,y))
        if not blue:
            return None
        x0=min(x for x,y in blue);x1=max(x for x,y in blue)+1
        y0=min(y for x,y in blue);y1=max(y for x,y in blue)+1
        w,h=x1-x0,y1-y0
        if not (.12*screen.width<=w<=.30*screen.width and .045*screen.height<=h<=.10*screen.height):
            return None
        inset=screen.crop((x0+w//6,y0+h//5,x1-w//6,y1-h//5))
        ink=Image.new('L',inset.size)
        ink.putdata([0 if min(rgb)>180 else 255 for rgb in inset.getdata()])
        buf=io.BytesIO()
        ink.resize((ink.width*4,ink.height*4)).save(buf,format='PNG')
        label=subprocess.check_output(['tesseract','stdin','stdout','--psm','7'],
                                      input=buf.getvalue(),timeout=10).decode().strip().casefold()
        return (x0,y0,x1,y1) if label=='got it' else None
    screen=shot(stem+'-player-reel')
    clear_systemui_anr(screen)
    bounds=tutorial_button(screen)
    if bounds is None and os.environ.get('ARENA_CI_API')=='36':
        # The initial screenshot can still be the fixture launch transition.
        try:
            bounds=poll(lambda:tutorial_button(shot(stem+'-fullscreen-check')),seconds=7)
        except AssertionError:
            return
    if not bounds:
        return
    x0,y0,x1,y1=bounds
    sh('input','tap',str((x0+x1)//2),str((y0+y1)//2))
    poll(lambda:tutorial_button(shot(stem+'-after-fullscreen-tutorial')) is None,seconds=12)
    print('Dismissed Android fullscreen tutorial over test fixture',flush=True)

def coach_smoke(mode='castle'):
    if mode=='castle':
        args=('--ez','coach_scene','true')
        target=(283.5,418.5,'Mago eléctrico')
    elif mode=='starter':
        args=('--ez','starter_scene','true')
        target=(162,452,'Caballero')
    elif mode=='starter-giant':
        args=('--ez','starter_giant_scene','true')
        target=(245,549,'Gigante')
        sh('am','force-stop','org.arena.fixture')
        adb('logcat','-c')
    else:
        args=('--es','metal_scene',mode)
        target=(77,244,'Minero') if mode=='attack' else (57,383,'Murciélagos')
        sh('am','force-stop','org.arena.fixture')
        adb('logcat','-c')
    stem='coach' if mode=='castle' else mode if mode in ('starter','starter-giant') else 'metal-'+mode
    result=sh('am','start','-W','-n','org.arena.fixture/.MainActivity',*args)
    assert 'Status: ok' in result,result
    dismiss_immersive_tutorial(stem)
    def visible_ring():
        info=logs()
        seen=re.findall(r'COACH_RING_DRAW (\d+),(\d+) ([^\n]+)',info)
        if not seen:
            return None
        a,b,label=seen[-1]; x,y=int(a),int(b)
        if label.strip()!=target[2]:
            raise AssertionError(('wrong card',label,target[2]))
        screenshot=shot(stem+'-marker-pending')
        expected_x=target[0]/384*screenshot.width
        expected_y=target[1]/806*screenshot.height
        # addView returns before a pixel is drawn. Require Android's actual draw
        # location and a subsequent composited screenshot, both at the tile.
        if abs(x-expected_x)>6 or abs(y-expected_y)>7:
            raise AssertionError(('actual marker is displaced',x,y,expected_x,expected_y))
        if pixels_near(screenshot,x,y)>20:
            screenshot.save(root/(stem+'-marker.png'))
            return x,y
        return None
    try:
        x,y=poll(visible_ring,seconds=70)
    except AssertionError:
        shot(stem+'-marker-failed')
        (root/(stem+'-window.txt')).write_text(sh('dumpsys','window','windows'))
        (root/(stem+'-surfaces.txt')).write_text(sh('dumpsys','SurfaceFlinger','--list'))
        raise
    sh('input','tap',str(x+12),str(y))
    # A previous advisory can expire and be painted again before this touch.
    # A historical OFF must not make the screenshot run before the current fade.
    poll(lambda:'TOUCH ' in logs(),seconds=5)
    def composited_clear():
        blocked=shot(stem+'-missing-card')
        return pixels_near(blocked,x,y)<20
    try:
        poll(composited_clear,seconds=1.5)
    except AssertionError:
        (root/(stem+'-clear-failed-logcat.txt')).write_text(logs())
        raise
    tail=logs().rsplit('TOUCH ',1)[-1]
    assert 'COACH_RING_ON ' not in tail,'unexpected advisory after the incompatible frame'
    (root/(stem+'-logcat.txt')).write_text(logs())
    print(f'Verified Android screen → live capture → {target[2]} marker at measured tile → touch passes and marker clears',flush=True)
    if mode=='defense' and os.environ.get('ARENA_CI_API')=='36':
        measure_defense_cycles(x,y,stem)
def measure_defense_cycles(x,y,stem):
    # Switch between two captured states with known ground truth, not a fake
    # recommendation injected into Arena. Fixture touch is the clock origin.
    def events():
        data=adb('logcat','-d','-v','epoch','-s','ArenaCapture:I','ArenaFixture:I')
        rows=[]
        for line in data.splitlines():
            m=re.match(r'^\s*(\d+\.\d+)\s+\d+\s+\d+\s+\w\s+(ArenaFixture|ArenaCapture)\s*:\s*(.*)$',line)
            if m:
                rows.append((float(m[1]),m[3]))
        return rows
    cases=[]
    for i in range(3):
        adb('logcat','-c')
        sh('input','tap',str(x+12),str(y)) # Threat enters.
        expires=time.monotonic()+3.8
        seen=0
        while time.monotonic()<expires:
            screen=shot(f'{stem}-timing-{i}-sample-{seen}')
            seen+=1
            time.sleep(.25)
        sh('input','tap',str(x+12),str(y)) # Threat leaves.
        time.sleep(1.0)
        end=shot(f'{stem}-timing-{i}-cleared')
        trail=events()
        touches=[t for t,s in trail if s.startswith('TOUCH ')]
        assert len(touches)==2,('fixture did not capture two transitions',touches)
        entered,left=touches
        starts=[]; intervals=[]; active=None; wrong=[]
        for at,msg in trail:
            if at<entered:continue
            if msg.startswith('COACH_RING_DRAW '):
                if not re.fullmatch(r'COACH_RING_DRAW \d+,\d+ Murciélagos',msg):
                    wrong.append(msg)
                if at<left:
                    starts.append(at)
                active=at
            if msg=='COACH_RING_OFF' and active is not None:
                if active<left:
                    intervals.append((active,at))
                active=None
        ms=lambda t:round(t*1000)
        reaction=ms(starts[0]-entered) if starts else None
        continuous=max((ms(min(b,left)-a) for a,b in intervals),default=0)
        cleared=(active is None and pixels_near(end,x,y)<20 and
                 not any(t>=left+.75 and m.startswith('COACH_RING_DRAW ') for t,m in trail))
        cases.append(dict(cycle=i+1,reaction_ms=reaction,continuous_ms=continuous,
                          cleared=cleared,wrong=wrong))
        (root/f'{stem}-timing-{i}-events.txt').write_text('\n'.join(f'{t} {m}' for t,m in trail))
        (root/(stem+'-timings.json')).write_text(__import__('json').dumps(cases,indent=2)+'\n')
        assert not wrong and cleared,('false or stale advice',cases[-1])
    # Flag duration separately; a green positioning smoke does not make this
    # timing gate green. Preserve all records even if duration fails.
    assert all(c['reaction_ms'] is not None and c['reaction_ms']<=1400 and c['continuous_ms']>=1200
               for c in cases),('defense timing gate',cases)
def consent_ui():
    current=focus()
    resumed=[line for line in sh('dumpsys','activity','activities').splitlines()
             if 'topResumedActivity' in line or 'mResumedActivity' in line]
    if 'MediaProjection' in current or any('MediaProjection' in line for line in resumed):
        return True
    if 'com.android.systemui' not in current:
        return False
    nodes=[e for e in ui() if e.get('package')=='com.android.systemui']
    phrases=' '.join(e.get('text','') for e in nodes).casefold()
    return ('share' in phrases or 'record' in phrases or 'cast' in phrases) and any(
        e.get('text','').casefold() in ('start now','start','share','share screen')
        for e in nodes)

def confirm_consent():
    def positive():
        for e in ui():
            if e.get('package')=='com.android.systemui' and (
                e.get('resource-id')=='android:id/button1' or e.get('text','').casefold() in
                    ('start now','start','share','share screen')):
                return e.get('bounds')
        return None
    bounds=positive()
    if bounds:
        x0,y0,x1,y1=map(int,re.findall(r'\d+',bounds))
        sh('input','tap',str((x0+x1)//2),str((y0+y1)//2))
    else:
        tap('Start now','com.android.systemui')

def float_smoke():
    def button(label, color):
        def looks_like():
            frame=shot('float-'+label)
            expected=(133,234,183) if color=='idle' else (255,150,110)
            from collections import Counter
            rows=Counter()
            matches=[]
            for y in range(56,min(270, frame.height//3)):
                for x in range(frame.width*3//5,frame.width):
                    rgb=frame.getpixel((x,y))
                    if max(abs(a-b) for a,b in zip(rgb,expected))<=11:
                        rows[y]+=1
                        matches.append((x,y))
            ys=sorted(y for y,n in rows.items() if n>=36)
            if len(ys)<2 or not (36<=ys[-1]-ys[0]<=120):
                return None
            mid=(ys[-1]+ys[0])//2
            left=min(x for x,y in matches if y in ys)
            right=max(x for x,y in matches if y in ys)
            return (left+right)//2, mid
        return poll(looks_like,seconds=45)
    def press(point):
        sh('input','tap',*[str(n) for n in point])
    def foreground():
        result=sh('dumpsys','activity','activities')
        return any('org.arena.fixture/' in line for line in result.splitlines()
                   if 'topResumedActivity' in line or 'mResumedActivity' in line)
    redmi=os.environ.get('ARENA_FLOAT_REDMI')=='1'
    if redmi:
        sh('wm','size','480x1093')
    tap('Activar botón flotante',capture)
    try:
        poll(consent_ui,seconds=65)
    except AssertionError:
        shot('float-consent-unconfirmed')
        (root/'float-activity.txt').write_text(sh('dumpsys','activity','activities'))
        raise
    shot('float-consent-before-fixture')
    sh('input','keyevent','KEYCODE_BACK')
    poll(lambda:capture in focus() and not consent_ui())
    assert 'PREPARED ' not in logs() and 'FLOAT_READY' not in logs(), 'cancel still armed capture'
    tap('Activar botón flotante',capture)
    try:
        poll(consent_ui,seconds=65)
    except AssertionError:
        shot('float-consent-unconfirmed')
        (root/'float-activity.txt').write_text(sh('dumpsys','activity','activities'))
        raise
    confirm_consent()
    poll(lambda:'FLOAT_READY' in logs() and 'PREPARED ' in logs())
    sh('am','start','-W','-n','org.arena.fixture/.MainActivity','--ez','redmi_scene' if redmi else 'coach_scene','true')
    poll(foreground)
    off=button('idle-in-fixture','idle')
    assert 'FIRST_FRAME' not in logs(), 'capture started while prepared and paused'
    press(off)
    poll(lambda:'FIRST_FRAME' in logs(),seconds=70)
    assert foreground(), 'the game-equivalent app lost foreground on start'
    on=button('active-in-fixture','active')
    if redmi:
        def visible_knight():
            seen=re.findall(r'COACH_RING_DRAW (\d+),(\d+) Caballero',logs())
            if not seen:return False
            x,y=map(int,seen[-1])
            frame=shot('float-redmi-opening')
            return (abs(x-frame.width*162/384)<=6 and abs(y-frame.height*452/806)<=7
                    and pixels_near(frame,x,y)>20)
        poll(visible_knight,seconds=55)
        poll(lambda:re.search(r'FLOAT_HINT (?:Ataque|Defensa): tirá Caballero',logs()),seconds=30)
        poll(lambda:'FLOAT_PLACE Río ↓ 6 filas · Eje de tu rey ← 2 casillas' in logs(),seconds=30)
        # Independent stability check: if the marker affects its own capture,
        # a stationary verified field would cause OFF and DRAW to alternate.
        time.sleep(2.3)
        assert 'COACH_RING_OFF' not in logs().split('COACH_RING_DRAW ',1)[-1], 'marker invalidated its own view'
        assert visible_knight(), 'marker disappeared from stationary starter replay'
        steady=shot('float-redmi-steady')
        expected=(round(steady.width*162/384),round(steady.height*452/806))
        press((expected[0]+8,expected[1]))
        poll(lambda:'TOUCH ' in logs() and 'COACH_RING_OFF' in logs(),seconds=25)
        invalid=shot('float-redmi-cleared')
        assert pixels_near(invalid,*expected)<20, 'placement persisted on incompatible live board'
        draws=logs().count('COACH_RING_DRAW ')
        press((expected[0]+8,expected[1]))
        poll(lambda:logs().count('COACH_RING_DRAW ')>draws and visible_knight(),seconds=35)
    else:
        poll(lambda:'COACH_RING_DRAW ' in logs(),seconds=55)
    assert foreground()
    press(on)
    poll(lambda:'FLOAT_STOP_TAP' in logs() and 'PAUSED without surface' in logs(),seconds=35)
    assert foreground()
    snap=logs()
    assert snap.count('FIRST_FRAME')==1
    press(button('stopped-in-fixture','idle'))
    poll(lambda:logs().count('FIRST_FRAME')>=2,seconds=70)
    assert foreground()
    assert logs().count('PREPARED ')==1, 'restart must reuse original consent and display'
    x,y=button('restarted-in-fixture','active')
    sh('input','swipe',str(x),str(y),str(x),str(y),'900')
    def float_released():
        log=logs()
        if 'FLOAT_HIDDEN' not in log:return False
        # Android can notify projection revocation while stopService is
        # being processed. Require it after the actual overlay removal.
        after=log.rsplit('FLOAT_HIDDEN',1)[1]
        return 'STOP destroy ' in after or 'STOP revoked ' in after
    poll(float_released)
    assert foreground()
    shot('float-closed-in-fixture')
    (root/'float-verified.txt').write_text(logs())
    print('Verified consent before gameplay, then no activity switch on start, pause, resume or hide.',flush=True)
def moving_smoke():
    sh('wm','size','480x1093')
    if os.environ.get('ARENA_WIRED_MOTION')=='1':
        switch='Probar apertura 1 contra 1'
        tap(switch,capture)
        poll(lambda:any(node.get('text')==switch and node.get('checked')=='true' for node in ui()))
    tap('Activar botón flotante',capture)
    poll(consent_ui,seconds=65)
    confirm_consent()
    poll(lambda:'FLOAT_READY' in logs() and 'PREPARED ' in logs())
    sh('am','start','-W','-n','org.arena.fixture/.MainActivity','--ez','moving_starter_scene','true')
    poll(lambda:'MOTION_READY' in logs(),seconds=35)
    # Locate the actual idle control using the verified border color.
    frame=shot('motion-before')
    hits=[(x,y) for y in range(58,270) for x in range(frame.width*3//5,frame.width)
          if max(abs(a-b) for a,b in zip(frame.getpixel((x,y)),(133,234,183)))<=11]
    assert len(hits)>100,'capture control was not drawn over the playback view'
    x=(min(p[0] for p in hits)+max(p[0] for p in hits))//2
    y=(min(p[1] for p in hits)+max(p[1] for p in hits))//2
    sh('input','tap',str(x),str(y))
    poll(lambda:'FIRST_FRAME' in logs(),seconds=40)
    sh('input','tap',str(frame.width//2),str(frame.height//2))
    poll(lambda:'MOTION_START' in logs(),seconds=20)
    px,py=round(frame.width*162/384),round(frame.height*452/806)
    probe_at=time.monotonic()
    samples=[1.7,4.5,8.5]
    def composed_motion():
        if samples and time.monotonic()-probe_at>=samples[0]:
            offset=samples.pop(0)
            shot('motion-sample-'+str(offset))
        log=logs()
        if 'COACH_RING_DRAW ' not in log or 'FLOAT_PLACE Río ↓ 6 filas · Eje de tu rey ← 2 casillas' not in log:
            return False
        image=shot('motion-suggestion')
        return pixels_near(image,px,py)>20
    try:
        poll(composed_motion,seconds=17)
    except AssertionError:
        shot('motion-unconfirmed')
        raise
    poll(lambda:'MOTION_END' in logs(),seconds=23)
    poll(lambda:'COACH_RING_OFF' in logs(),seconds=7)
    end=shot('motion-after-fireball')
    assert pixels_near(end,px,py)<20,'the opening mark outlived the change in play'
    result=logs()
    active_holds=[int(ms) for ms in re.findall(r'ADVICE_DRAW_DURATION (\d+)',result.split('MOTION_START',1)[1])]
    assert max(active_holds,default=0)>=1200,('no usable continuous marker duration in moving playback',active_holds)
    budgets=[int(ms) for ms in re.findall(r'ADVICE_DRAW_BUDGET (\d+)',result.split('MOTION_START',1)[1])]
    assert budgets and min(budgets)>0,('expired frame reached Android drawing',budgets)
    if os.environ.get('ARENA_WIRED_MOTION')=='1':
        assert 'WIRED_STARTER wait-quiet' in result and 'WIRED_STARTER knight-cap' in result, (
            'expected policy to wait below cap and suggest from the verified live-frame hand at cap')
    (root/'motion-verified.txt').write_text(result)
    print('Verified captured moving starter clip: marker and text, continuous duration, and removal after the projectile.',flush=True)
capture='org.arena.capture'
fixture='org.arena.fixture'
coach=os.environ.get('ARENA_COACH_SMOKE')=='1'
try:
    sh('input','keyevent','KEYCODE_WAKEUP');sh('wm','dismiss-keyguard')
    sh('am','force-stop',capture);sh('am','force-stop',fixture)
    sh('setprop','log.tag.ArenaCapture','INFO');sh('setprop','log.tag.ArenaFixture','INFO')
    adb('logcat','-c')
    sh('cmd','appops','set',capture,'SYSTEM_ALERT_WINDOW','allow')
    start('capture')
    # Stock System UI has shown a boot ANR on this TCG machine. Only click Wait
    # if the UI explicitly labels that button in an actual application ANR.
    current=focus()
    if 'Application Not Responding: com.android.systemui' in current:
        tap('Wait')
        poll(lambda:capture in focus())
    clear_systemui_anr(shot('capture-home'))
    if os.environ.get('ARENA_MOTION_SMOKE')=='1':
        moving_smoke()
        raise SystemExit(0)
    if os.environ.get('ARENA_FLOAT_SMOKE')=='1':
        float_smoke()
        raise SystemExit(0)
    if not coach:
        tap('Compartir pantalla',capture)
        poll(consent_ui,seconds=65)
        shot('permission-prompt')
        sh('input','keyevent','KEYCODE_BACK')
        poll(lambda:capture in focus())
        assert 'FIRST_FRAME' not in logs()
        print('Consent cancelled: no frame acquired',flush=True)
    tap('Compartir pantalla',capture)
    try:
        poll(consent_ui,seconds=65)
    except (AssertionError, subprocess.SubprocessError):
        shot('permission-unrecognized')
        (root/'permission-focus.txt').write_text(focus())
        (root/'permission-activity.txt').write_text(sh('dumpsys','activity','activities'))
        raise
    shot('permission-prompt-allow')
    confirm_consent()
    poll(lambda:'FIRST_FRAME' in logs(),seconds=65)
    print('Real MediaProjection frame acquired',flush=True)
    if coach:
        starter=os.environ.get('ARENA_STARTER_SMOKE')=='1'
        coach_smoke('starter' if starter else 'castle')
        if starter and os.environ.get('ARENA_STARTER_GIANT_SMOKE')=='1':
            coach_smoke('starter-giant')
        if os.environ.get('ARENA_METAL_SMOKE')=='1':
            # On Android 16 the dedicated durability check can fail after
            # collecting evidence; run the separate attack check first.
            order=('attack','defense') if os.environ.get('ARENA_CI_API')=='36' else ('defense','attack')
            for mode in order:coach_smoke(mode)
        # The capture service is private. Exercise the caller's real button
        # instead of asking the shell to call a non-exported component.
        start('capture')
        clear_systemui_anr(shot('capture-before-stop'))
        tap('Detener captura',capture)
        poll(lambda:'USER_STOP' in logs() and 'STOP stop' in logs(),seconds=35)
        shot('capture-stopped')
        raise SystemExit(0)
    errors=[]
    try:
        if os.environ.get('ARENA_EXPECT_HUD')=='1':
            sh('am','force-stop',fixture)
            result=sh('am','start','-W','-n','org.arena.fixture/.MainActivity','--ez','recorded_hand','true')
            assert 'Status: ok' in result,result
            clear_systemui_anr(shot('recorded-hud-start'))
            poll(lambda:'RECORDED_HUD_COMPLETE' in logs(),seconds=70)
            shot('recorded-hud')
            print('Recognized a complete hand in a recorded frame shown in Android',flush=True)
            if os.environ.get('ARENA_EXPECT_SPEND','1')=='1':
                poll(lambda:'RECORDED_SPEND_PROOF ' in logs(),seconds=40)
                shot('recorded-spend')
                print('Capture service verified spendable cards from the recorded screen',flush=True)
    except (AssertionError,subprocess.SubprocessError) as e:
        errors.append("recorded HUD: "+str(e))
        (root/"recorded-HUD-log.txt").write_text(logs())
        print(errors[-1],flush=True)
    try:
        if os.environ.get('ARENA_EXPECT_REPLAY','1')=='1':
            sh('am','force-stop',fixture)
            result=sh('am','start','-W','-n','org.arena.fixture/.MainActivity','--ez','recorded_field','true')
            assert 'Status: ok' in result,result
            clear_systemui_anr(shot('recorded-field-start'))
            poll(lambda:'RECORDED_FIELD' in logs(),seconds=70)
            shot('recorded-field-no-ring')
            assert 'FIXTURE_RING_ON' not in logs()
            print('Real screen capture identified recorded arena; partial geometry did not show a ring',flush=True)
    except (AssertionError,subprocess.SubprocessError) as e:
        errors.append("recorded field: "+str(e))
        (root/"recorded-field-log.txt").write_text(logs())
        print(errors[-1],flush=True)
    try:
        sh('am','force-stop',fixture)
        start('fixture')
        clear_systemui_anr(shot('fixture-start'))
        # Focus can momentarily report null in the software emulator. The
        # independently rendered pattern, not the focus field, is the witness.
        poll(lambda:'FIXTURE_RING_ON' in logs(),seconds=65)
        current=shot('fixture-ring')
        assert green(current)>20
        x,y=current.width//2,current.height//2
        sh('input','tap',str(x+18),str(y))
        poll(lambda:'TOUCH ' in logs() and 'FIXTURE_RING_OFF' in logs())
        assert green(shot('fixture-no-pattern'))==0
        print('Fixture receives touch through overlay; altered pattern removes ring',flush=True)
        sh('input','tap',str(x+18),str(y))
        poll(lambda:logs().count('FIXTURE_RING_ON')>=2)
    except (AssertionError,subprocess.SubprocessError) as e:
        errors.append("touch overlay: "+str(e))
        (root/"touch-overlay-log.txt").write_text(logs())
        print(errors[-1],flush=True)
    # Return to control screen to stop through the actual app UI.
    start('capture')
    clear_systemui_anr(shot('capture-before-stop'))
    tap('Detener captura',capture)
    poll(lambda:'USER_STOP' in logs() and 'STOP stop' in logs())
    assert 'FIRST_FRAME' in logs()
    shot('capture-stopped')
    print('Screen capture and overlay removed on stop',flush=True)
    assert not errors,errors
finally:
    (root/'logcat.txt').write_text(logs())


