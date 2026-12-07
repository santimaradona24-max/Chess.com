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
from overlay_trace import after_touch_removed, drops as overlay_drops

root=Path(os.environ['ARENA_EVIDENCE'])
serial=os.environ['ARENA_SERIAL']
assert serial.startswith('emulator-')
command=[os.environ['ARENA_ADB'],'-s',serial]
def adb(*args,binary=False,timeout=40):
    return subprocess.check_output(command+list(args),timeout=timeout,text=not binary)
def sh(*args):
    return adb('shell',*args).strip()
def poll(fn, seconds=40, interval=.4):
    end=time.monotonic()+seconds
    while time.monotonic()<end:
        if result:=fn():return result
        time.sleep(interval)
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
def immersive_confirmation_button(screen):
    # API 35 can place a first-run full-screen tutorial above a resumed
    # fixture. Recognize the dialog and the button in the actual pixels;
    # a generic popup or an unrelated "Got it" is never accepted.
    w,h=screen.size
    region=screen.crop((0,0,w,round(h*.43)))
    data=io.BytesIO()
    region.save(data,format='PNG')
    ocr=subprocess.check_output(['tesseract','stdin','stdout','--psm','11','tsv'],
        input=data.getvalue(),timeout=10).decode(errors='replace')
    title_box=find_words(ocr,'Viewing full screen')
    if not title_box:return None
    bounds=find_words(ocr,'Got it')
    if bounds:
        l,t,r,b=bounds
        if 0<l<r<w and title_box[3]<t<b<round(h*.43):return (l+r)//2,(t+b)//2
    # OCR's sparse layout sometimes sees the pill but misses white-on-blue
    # letters. Check the actual pill extent and OCR the contrast restored text.
    targets=[]
    for y in range(title_box[3],round(h*.43)):
        for x in range(round(.5*w),w):
            px=screen.getpixel((x,y))
            if max(abs(a-b) for a,b in zip(px,(73,93,146)))<=10:targets.append((x,y))
    if not targets:return None
    l,r=min(x for x,_ in targets),max(x for x,_ in targets)+1
    t,b=min(y for _,y in targets),max(y for _,y in targets)+1
    if not (.13*w<=r-l<=.32*w and .10*w<=b-t<=.20*w):return None
    block=screen.crop((l+(r-l)//6,t+(b-t)//4,r-(r-l)//6,b-(b-t)//4))
    letters=Image.new('L',block.size)
    letters.putdata([0 if min(rgb)>=194 else 255 for rgb in block.getdata()])
    payload=io.BytesIO()
    letters.resize((letters.width*3,letters.height*3)).save(payload,format='PNG')
    label=subprocess.check_output(['tesseract','stdin','stdout','--psm','7'],
        input=payload.getvalue(),timeout=8).decode(errors='replace').strip().casefold()
    return ((l+r)//2,(t+b)//2) if " ".join(label.split())=='got it' else None

def dismiss_immersive_confirmation(screen):
    button=immersive_confirmation_button(screen)
    if not button:return False
    screen.save(root/'android-fullscreen-tutorial.png')
    sh('input','tap',str(button[0]),str(button[1]))
    time.sleep(.26)
    print("Acknowledged Android's visible Viewing full screen tutorial",flush=True)
    return True

def settle_immersive_fixture(name):
    # On older OS versions, retain the original test cadence. AOSP 35
    # sometimes opens the onboarding overlay a frame after resume.
    if os.environ.get('ARENA_CI_API')!='35':return
    for attempt in range(4):
        time.sleep(.28)
        if dismiss_immersive_confirmation(shot(name)):
            return

def clear_systemui_anr(screen):
    if os.environ.get('ARENA_CI_API')=='35' and dismiss_immersive_confirmation(screen):
        return True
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
    clear_systemui_anr(shot(stem+'-player-reel'))
    if mode=='castle':
        # The original real frame has Fireball raised. Preserve it unchanged
        # as a negative; the positive defense below uses the separate Metal reel.
        poll(lambda:'RING_GATE selection ' in logs() and 'RECORDED_FIELD castle' in logs(),seconds=55)
        start=time.monotonic()
        for n in range(3):
            screenshot=shot(f'coach-selection-no-ring-{n}')
            x=round(target[0]/384*screenshot.width)
            y=round(target[1]/806*screenshot.height)
            assert pixels_near(screenshot,x,y)<20,'marker left over during recorded Fireball selection'
            assert 'COACH_RING_DRAW ' not in logs(),'drawn suggestion during recorded Fireball selection'
            time.sleep(.36)
        report=logs()
        assert time.monotonic()-start>=1.0
        assert 'COACH_RING_ON ' not in report and 'GUIDANCE Jugá' not in report
        (root/'coach-selection-verified.txt').write_text(report)
        print('Verified captured Castle scene preserves observed Fireball selection with no advisory marker.',flush=True)
        return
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
        # The motion reel does not promise the exact moment of a positive
        # frame. Preserve the actual screenshot requirement, but sample more
        # often so a late first paint cannot fall between two half-second polls.
        x,y=poll(visible_ring,seconds=100 if mode=='attack' else 70,
                 interval=.16 if mode=='attack' else .4)
    except AssertionError:
        shot(stem+'-marker-failed')
        (root/(stem+'-window.txt')).write_text(sh('dumpsys','window','windows'))
        (root/(stem+'-surfaces.txt')).write_text(sh('dumpsys','SurfaceFlinger','--list'))
        raise
    if mode=='defense':
        expected='GUIDANCE Jugá Murciélagos | Contra Barril de esqueletos | Debajo del puente ←'
        poll(lambda:expected in logs(),seconds=10)
    sh('input','tap',str(x+12),str(y))
    poll(lambda:'TOUCH ' in logs() and 'COACH_RING_OFF' in logs(),seconds=35)
    blocked=shot(stem+'-missing-card')
    assert pixels_near(blocked,x,y)<20,'recommendation still on screen after entering an incompatible state'
    tail=logs().rsplit('TOUCH ',1)[-1]
    assert 'COACH_RING_ON ' not in tail,'unexpected advisory after the incompatible frame'
    (root/(stem+'-logcat.txt')).write_text(logs())
    print(f'Verified Android screen → live capture → {target[2]} marker at measured tile → touch passes and marker clears',flush=True)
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

def float_smoke(production=False):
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
    redmi=production or os.environ.get('ARENA_FLOAT_REDMI')=='1'
    prepare='Preparar partida' if production else 'Activar botón flotante'
    if redmi:
        display=os.environ.get('ARENA_FLOAT_SIZE','480x1093')
        assert display in {'480x1093','720x1640'},display
        sh('wm','size',display)
    tap(prepare,capture)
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
    tap(prepare,capture)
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
    settle_immersive_fixture('float-system-ui-after-resume')
    off=button('idle-in-fixture','idle')
    assert 'FIRST_FRAME' not in logs(), 'capture started while prepared and paused'
    press(off)
    if os.environ.get('ARENA_CI_API')=='35':
        try:
            poll(lambda:'FLOAT_START_TAP' in logs(),seconds=6)
        except AssertionError:
            if dismiss_immersive_confirmation(shot('float-start-blocked')):
                press(button('idle-after-system-tutorial','idle'))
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
        if production:
            # Read the actual composited advisory panel; release does not log its text.
            def visible_panel():
                if not visible_knight():return False
                frame=Image.open(root/'float-redmi-opening.png').convert('RGB')
                w,h=frame.size
                panel=frame.crop((round(w*145/480),round(h*206/1093),round(w*470/480),round(h*309/1093)))
                letters=Image.new('L',panel.size)
                letters.putdata([0 if r>169 and g>175 and b>156 and max(r,g,b)-min(r,g,b)<46 else 255
                                 for r,g,b in panel.getdata()])
                letters=letters.resize((letters.width*3,letters.height*3),Image.Resampling.BICUBIC)
                buf=io.BytesIO();letters.save(buf,format='PNG')
                text=subprocess.check_output(['tesseract','stdin','stdout','--psm','6'],input=buf.getvalue(),timeout=12)
                text=text.decode(errors='replace').casefold()
                if 'caballero' not in text or '6 filas' not in text or '2 casillas' not in text:return False
                frame.save(root/'production-tile-with-caption.png')
                (root/'production-panel.txt').write_text(text)
                return True
            poll(visible_panel,seconds=55)
        else:
            poll(lambda:'FLOAT_HINT Jugá Caballero' in logs(),seconds=55)
            poll(lambda:'FLOAT_PLACE Río ↓ 6 filas · Eje de tu rey ← 2 casillas' in logs(),seconds=30)
        # A real lease must expire if the emulator stops delivering/processing
        # fresh frames. Do not confuse scheduler starvation with self-feedback.
        # Still require a new visibly correct marker and a clean 2.3 s window;
        # every drop with fresh analysis fails even if the marker recovers.
        seen_stalls=[]
        def verify_trace(trace):
            nonlocal seen_stalls
            if production:return  # RING_GATE is absent in distribution.
            events=overlay_drops(trace)
            seen_stalls=[line for state,line in events if state in ('starved','late-result')]
            bad=[line for state,line in events if state=='regression']
            assert not bad,'marker invalidated its own view with fresh analysis: '+str(bad)
        def stable_window():
            before=logs()
            verify_trace(before)
            if not visible_knight():return False
            time.sleep(2.3)
            after=logs()
            verify_trace(after)
            if not after.startswith(before) or 'COACH_RING_OFF' in after[len(before):]:return False
            if not visible_knight():return False
            final=logs()
            verify_trace(final)
            return final.startswith(before) and 'COACH_RING_OFF' not in final[len(before):]
        poll(stable_window,seconds=40)
        (root/'static-overlay-continuity.txt').write_text(
            f'Continuous marker and expected tile verified for at least 2.3s. '
            f'Capture/analysis/presentation delays before the clean window: {len(seen_stalls)}\n')
        steady=shot('float-redmi-steady')
        expected=(round(steady.width*162/384),round(steady.height*452/806))
        # Bound the actual composited mint strokes, not just the target center.
        x,y=expected
        sample=steady.crop((x-32,y-30,x+33,y+31))
        colored=[(a,b) for b in range(sample.height) for a in range(sample.width)
                 if (lambda p:p[1]-p[0]>48 and p[1]-p[2]>32)(sample.getpixel((a,b)))]
        assert len(colored)>20,'no usable Starter tile marker in steady screenshot'
        width=max(a for a,b in colored)-min(a for a,b in colored)+1
        height=max(b for a,b in colored)-min(b for a,b in colored)+1
        assert 13*steady.width/384<=width<=21.5*steady.width/384+2,(width,height,steady.size)
        assert 8*steady.height/806<=height<=16.5*steady.height/806+2,(width,height,steady.size)
        (root/'tile-marker-extent.txt').write_text(f'{width} x {height} px on {steady.width} x {steady.height}\n')
        pre_touch=logs()
        press((expected[0]+8,expected[1]))
        def invalid_board_cleared():
            current=logs()
            if not after_touch_removed(pre_touch,current):return False
            invalid=shot('float-redmi-cleared')
            return pixels_near(invalid,*expected)<20
        poll(invalid_board_cleared,seconds=8)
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
    settle_immersive_fixture('motion-system-ui-after-resume')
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
    settle_immersive_fixture('motion-system-ui-after-play')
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
def rework_home_smoke():
    assert 'Status: ok' in sh('am','start','-W','-n','org.arena.capture/.MainActivity','--ez','qa-home','true')
    clear_systemui_anr(shot('arena-cover'))
    def texts():
        return {n.get('text','').strip() for n in ui() if n.get('package')=='org.arena.capture'}
    initial=poll(lambda: texts() or None,seconds=40)
    assert 'Arena' in initial and 'TU PARTIDA' in initial,initial
    assert not initial.intersection({'Compartir pantalla','Detener captura','Dar permiso al aro','Probar apertura 1 contra 1'}),initial
    if 'Preparar partida' not in initial or 'Actualizaciones' not in initial:
        sh('input','swipe','240','780','240','390','300')
    poll(lambda:'Preparar partida' in texts(),seconds=25)
    tap('Preparar partida','org.arena.capture')
    poll(consent_ui,seconds=50)
    tap('Cancel','com.android.systemui')
    poll(lambda:'Pantalla no compartida' in texts() or 'Preparar partida' in texts(),seconds=35)
    assert 'FIRST_FRAME' not in logs() and 'FLOAT_READY' not in logs()
    if 'Actualizaciones' not in texts():
        sh('input','swipe','240','790','240','350','300')
    shot('arena-actions')
    tap('Actualizaciones','org.arena.capture')
    poll(lambda:'UpdateActivity' in focus() or 'Buscar actualización' in texts(),seconds=35)
    if 'Buscar actualización' not in texts():
        sh('input','swipe','240','790','240','350','300')
    poll(lambda:'Buscar actualización' in texts(),seconds=25)
    assert 'Descargar e instalar' not in texts(), 'Install available without a verified offer'
    shot('arena-updates')
    print('Verified redesigned cover, one preparation route, cancel, navigation and update state.',flush=True)
def production_home_smoke():
    # Only after a throwaway QA signature on the exact unsigned production build.
    pkg='app.arenacoach'
    assert 'Status: ok' in sh('am','start','-W','-n',pkg+'/org.arena.capture.MainActivity')
    def texts():
        return {n.get('text','').strip() for n in ui() if n.get('package')==pkg}
    poll(lambda:'Preparar partida' in texts() or 'TU PARTIDA' in texts(),seconds=35)
    clear_systemui_anr(shot('production-cover'))
    deny={'Compartir pantalla','Detener captura','Dar permiso al aro','Probar apertura 1 contra 1','DIAGNÓSTICO INTERNO'}
    assert not texts().intersection(deny)
    if 'Actualizaciones' not in texts():
        sh('input','swipe','240','780','240','390','300')
    tap('Actualizaciones',pkg)
    poll(lambda:'Buscar actualización' in texts(),seconds=35)
    assert 'Descargar e instalar' not in texts()
    shot('production-update')
    sh('input','keyevent','KEYCODE_BACK')
    poll(lambda:'Preparar partida' in texts(),seconds=35)
    float_smoke(production=True)
    (root/'production-home-verified.txt').write_text(
        'Signed only for the emulator: the exact R8 stage opened home and updates; consent cancel, '
        'retry, rendered marker and location text, fixture touch, pause/resume and removal passed.\n')

def large_floating_control_smoke():
    # Test actual glyphs, not TextView's accessibility text alone (it can
    # still report the whole word when the pixels are clipped).
    pkg='app.arenacoach'
    assert float(sh('settings','get','system','font_scale'))==1.0
    assert 'Status: ok' in sh('am','start','-W','-n',pkg+'/org.arena.capture.MainActivity')
    clear_systemui_anr(shot('large-control-home'))
    def in_view():
        for n in ui():
            if n.get('package')==pkg and n.get('text')=='Preparar partida':
                x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds','')))
                if x1<x2 and y2-y1>=75 and y2<1030:return (x1+x2)//2,(y1+y2)//2
        return None
    prepare=None
    for i in range(5):
        if prepare:=in_view():break
        sh('input','swipe','240','840','240','410','350')
    assert prepare, 'Could not reach the actual preparation button under large fonts.'
    sh('input','tap',str(prepare[0]),str(prepare[1]))
    try:
        poll(consent_ui,seconds=55)
    except AssertionError:
        shot('large-control-consent-failed')
        (root/'large-control-consent-activities.txt').write_text(sh('dumpsys','activity','activities'))
        raise
    confirm_consent()
    poll(lambda:'FLOAT_READY' in logs() and 'PREPARED ' in logs(),seconds=50)
    assert 'Status: ok' in sh('am','start','-W','-n','org.arena.fixture/.MainActivity','--ez','redmi_scene','true')
    def fixture_front():
        return any('org.arena.fixture/' in line for line in sh('dumpsys','activity','activities').splitlines()
                   if 'topResumedActivity' in line or 'mResumedActivity' in line)
    try:
        poll(fixture_front,seconds=40)
    except AssertionError:
        clear_systemui_anr(shot('large-control-fixture-wait'))
        poll(fixture_front,seconds=30)
    settle_immersive_fixture('large-system-ui-after-resume')
    # Exercise this scale change while the separate control service is already
    # running. This test targets app glyphs, not System UI's scaled consent.
    sh('settings','put','system','font_scale','2.0')
    assert float(sh('settings','get','system','font_scale'))==2.0
    def verify_label(state, color, expected):
        def inspect():
            picture=shot('large-'+state)
            w,h=picture.size
            dots=[(x,y) for y in range(68,min(370,h//3)) for x in range(w*2//5,w)
                  if max(abs(a-b) for a,b in zip(picture.getpixel((x,y)),color))<=10]
            if len(dots)<125:return None
            left,top=min(x for x,y in dots),min(y for x,y in dots)
            right,bottom=max(x for x,y in dots)+1,max(y for x,y in dots)+1
            if not (100<=right-left<=260 and 53<=bottom-top<=132):return None
            crop=picture.crop((left+5,top+4,right-5,bottom-4))
            glyphs=Image.new('L',crop.size)
            glyphs.putdata([0 if min(rgb)>176 else 255 for rgb in crop.getdata()])
            sized=glyphs.resize((glyphs.width*3,glyphs.height*3),Image.Resampling.BICUBIC)
            buf=io.BytesIO();sized.save(buf,format='PNG')
            word=subprocess.check_output(['tesseract','stdin','stdout','--psm','7'],
                input=buf.getvalue(),timeout=10).decode(errors='replace').strip()
            (root/('large-'+state+'.txt')).write_text(f'{left},{top},{right},{bottom} {word}\n')
            if expected.casefold() not in {x.casefold() for x in re.findall(r'[A-Za-z]+',word)}:return None
            ink=Image.eval(glyphs,lambda x:255-x).getbbox()
            if ink is None or not (ink[0]>=1 and ink[1]>=1 and ink[2]<=crop.width-1 and ink[3]<=crop.height-1):return None
            if ink[3]-ink[1]<22:return None  # confirms font scale actually reached this service
            return left,top,right,bottom
        return poll(inspect,seconds=35,interval=.22)
    idle=(133,234,183);running=(255,150,110)
    first=verify_label('start',idle,'Iniciar')
    x=(first[0]+first[2])//2;y=(first[1]+first[3])//2
    sh('input','tap',str(x),str(y))
    poll(lambda:'FIRST_FRAME' in logs(),seconds=50)
    second=verify_label('stop',running,'Detener')
    assert max(abs(a-b) for a,b in zip(first,second))<=3,(first,second)
    sh('input','tap',str(x),str(y))
    poll(lambda:'FLOAT_STOP_TAP' in logs() and 'PAUSED without surface' in logs(),seconds=35)
    third=verify_label('paused',idle,'Iniciar')
    assert max(abs(a-b) for a,b in zip(first,third))<=3,(first,third)
    assert fixture_front()
    (root/'large-control-verified.txt').write_text('200% font: full rendered labels, same anchoring, start/pause confirmed.\n')
    (root/'large-control-logcat.txt').write_text(logs())

def compact_home_smoke():
    # Emulator only: render and use the actual small-screen cover at 200% type.
    # Bounds from the accessibility tree are checked before sending a tap.
    pkg='org.arena.capture'
    result=sh('am','start','-W','-n',pkg+'/.MainActivity','--ez','qa-home','true')
    assert 'Status: ok' in result,result
    size=shot('compact-cover').size
    assert size==(480,960),size
    assert float(sh('settings','get','system','font_scale'))==2.0
    width,height=size
    def app_nodes():
        return [n for n in ui() if n.get('package')==pkg]
    def label(name):
        return [n for n in app_nodes() if n.get('text','').strip()==name]
    def inside(n):
        a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds','')))
        return 0<a<c<width and height*.06<b<d<height*.94 and d-b>=70
    def ensure_control(name,screen):
        for _ in range(6):
            choices=label(name)
            assert len(choices)<2,(name,len(choices))
            if choices and choices[0].get('clickable')=='true' and inside(choices[0]):
                shot(screen)
                return choices[0]
            sh('input','swipe',str(width//2),str(round(height*.78)),
               str(width//2),str(round(height*.38)),'360')
        shot(screen+'-failed')
        raise AssertionError(name+' is not fully in reach at 200%')
    poll(lambda:label('Arena'),seconds=35)
    assert not {'Compartir pantalla','Detener captura','Dar permiso al aro','Probar apertura 1 contra 1'}.intersection(
        n.get('text','') for n in app_nodes())
    ensure_control('Preparar partida','compact-prepare')
    updates=ensure_control('Actualizaciones','compact-updates-link')
    x1,y1,x2,y2=map(int,re.findall(r'\d+',updates.get('bounds','')))
    sh('input','tap',str((x1+x2)//2),str((y1+y2)//2))
    poll(lambda:'UpdateActivity' in focus() or any('Actualizaciones' in n.get('text','') and
        'de Arena' in n.get('text','') for n in app_nodes()),seconds=40)
    ensure_control('Buscar actualización','compact-update-check')
    assert not label('Descargar e instalar')
    sh('input','keyevent','KEYCODE_BACK')
    poll(lambda: 'MainActivity' in focus() or label('Preparar partida'),seconds=30)
    assert 'FIRST_FRAME' not in logs() and 'FLOAT_READY' not in logs()
    (root/'compact-home-verified.txt').write_text(
        '200% text/compact viewport: one preparation action; updates reachable and returned to Arena; no capture started.\n')
    print('Verified compact Arena home and update entry point at 200% text size.',flush=True)

capture='app.arenacoach' if any(os.environ.get(k)=='1' for k in ('ARENA_PROD_HOME','ARENA_LARGE_FLOAT')) else 'org.arena.capture'
fixture='org.arena.fixture'
coach=os.environ.get('ARENA_COACH_SMOKE')=='1'
try:
    sh('input','keyevent','KEYCODE_WAKEUP');sh('wm','dismiss-keyguard')
    sh('am','force-stop',capture);sh('am','force-stop',fixture)
    sh('setprop','log.tag.ArenaCapture','INFO');sh('setprop','log.tag.ArenaFixture','INFO')
    adb('logcat','-c')
    sh('cmd','appops','set',capture,'SYSTEM_ALERT_WINDOW','allow')
    if os.environ.get('ARENA_LARGE_FLOAT')=='1':
        large_floating_control_smoke()
        raise SystemExit(0)
    if os.environ.get('ARENA_PROD_HOME')=='1':
        production_home_smoke()
        raise SystemExit(0)
    if os.environ.get('ARENA_COMPACT_HOME')=='1':
        compact_home_smoke()
        raise SystemExit(0)
    if os.environ.get('ARENA_REWORK_HOME')=='1':
        rework_home_smoke()
        raise SystemExit(0)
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
    poll(consent_ui,seconds=65)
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
            coach_smoke('defense')
            coach_smoke('attack')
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





