"""Mechanical checks for a distributable Arena update; never publishes a file."""
import argparse
import gzip
import ipaddress
import json
from pathlib import Path
import re
import subprocess
import zipfile
from urllib.parse import urlsplit
from make_manifest import manifest

def require_public_channel(url, host):
    u=urlsplit(url)
    if (u.scheme!='https' or u.hostname!=host or u.port not in (None,443)
            or u.username is not None or u.password is not None or u.query or u.fragment or not u.path):
        raise ValueError('se requiere el canal HTTPS fijo de distribución')
    try:ipaddress.ip_address(host)
    except ValueError:pass
    else:raise ValueError('el canal de beta no puede ser una IP de prueba')
    if not re.fullmatch(r'(?:[a-z0-9][a-z0-9-]*\.)+[a-z]{2,}',host):
        raise ValueError('dominio inválido')
    if host.endswith(('.invalid','.local','.test','.example','.localhost')) or host in ('example.com','example.net','example.org'):
        raise ValueError('el canal debe ser de distribución, no de prueba')

def elements(xmltree):
    stack=[]
    for line in xmltree.splitlines():
        m=re.match(r'^(\s*)([EA]): (.*)$',line)
        if not m:continue
        depth=len(m[1]); kind=m[2]; value=m[3]
        if kind=='E':
            while stack and stack[-1][0]>=depth:stack.pop()
            node=(depth,value.split()[0],{})
            stack.append(node)
            yield node
        elif stack:
            key,val=value.split('=',1)
            key=key.split('(')[0].replace('http://schemas.android.com/apk/res/android:','android:')
            stack[-1][2][key]=val.strip()
def unquoted(s):
    m=re.match(r'^"([^"]*)"',s)
    return m[1] if m else s
def false_attribute(value):
    return value in ('false','(type 0x12)0x0')
def inspected_manifest(tree):
    nodes=list(elements(tree))
    application=next((attrs for _,name,attrs in nodes if name=='application'),{})
    if not false_attribute(application.get('android:debuggable','false')):
        raise ValueError('el APK es depurable')
    if 'android:networkSecurityConfig' in application:
        raise ValueError('no se admite configuración TLS de laboratorio en esta beta')
    if not false_attribute(application.get('android:usesCleartextTraffic','false')):
        raise ValueError('tráfico de texto plano habilitado')
    for name,kind in [('org.arena.update.UpdateActivity','activity'),('org.arena.update.UpdateResult','receiver')]:
        matches=[a for _,n,a in nodes if n==kind and unquoted(a.get('android:name',''))==name]
        if len(matches)!=1 or not false_attribute(matches[0].get('android:exported')):
            raise ValueError(f'{name} no está integrado como componente privado')
    declared={unquoted(a.get('android:name','')) for _,n,a in nodes if n=='uses-permission'}
    if not {'android.permission.INTERNET','android.permission.REQUEST_INSTALL_PACKAGES'}<=declared:
        raise ValueError('faltan permisos del flujo de actualización')
def check_embedded_channel(apk, channel, host):
    try:
        with zipfile.ZipFile(apk) as z:
            entries=[item for item in z.infolist() if item.filename=='assets/arena-release.json']
            if len(entries)!=1 or not 1<=entries[0].file_size<=4096:
                raise ValueError('el APK no contiene exactamente un canal verificable')
            info=json.loads(z.read(entries[0]))
    except (UnicodeDecodeError,zipfile.BadZipFile) as exc:
        raise ValueError('canal incrustado ilegible') from exc
    if info!={'channel':channel,'host':host}:
        raise ValueError('el canal incrustado no coincide con el canal de distribución')

def check_release_assets(apk):
    banks={
        'scene-castle.bin':b'ARL1',
        'castle-giant.bin':b'CRG1',
        'castle-quick-hand.bin':b'CQH1',
    }
    with zipfile.ZipFile(apk) as z:
        key_path='assets/arena-update-key.txt'
        keys=[item for item in z.infolist() if item.filename==key_path]
        if (len(keys)!=1 or keys[0].file_size!=64
                or not re.fullmatch(rb'[0-9a-f]{64}',z.read(keys[0]))):
            raise ValueError('falta una credencial válida del canal privado')
        for name in z.namelist():
            if name.startswith(('assets/coach-', 'assets/diagnostic-anchors',
                                'assets/diagnostic-replay', 'assets/diagnostic-hand')):
                raise ValueError('el APK de entrega contiene un recurso del emulador')
        for bank,header in banks.items():
            name='assets/'+bank
            if z.namelist().count(name)!=1:
                raise ValueError('falta un banco único de recomendación: '+bank)
            with z.open(name) as f:
                if f.read(4)!=header:
                    raise ValueError('banco de recomendación inválido: '+bank)
        metal='assets/metal-tactics.bin.gz'
        if z.namelist().count(metal)!=1:
            raise ValueError('falta el banco de ataque y defensa de arena metálica')
        with z.open(metal) as f:
            try:
                with gzip.GzipFile(fileobj=f) as packed:
                    if packed.read(4)!=b'AMT1':
                        raise ValueError('banco de ataque inválido')
            except (OSError,EOFError) as exc:
                raise ValueError('banco de ataque ilegible') from exc

def preflight(args):
    require_public_channel(args.channel,args.host)
    require_public_channel(args.url,args.host)
    if args.package.startswith(('org.arena.capture','org.arena.fixture','org.arena.update.qa')):
        raise ValueError('paquete de laboratorio, no distribuir')
    lab=args.lab_certificate.lower().replace(':','')
    if not re.fullmatch('[a-f0-9]{64}',lab):raise ValueError('huella de laboratorio inválida')
    if lab==args.certificate.lower().replace(':',''):
        raise ValueError('firma de laboratorio, no distribuir')
    md=manifest(args.apk,url=args.url,host=args.host,pinned=args.certificate,
                previous=args.previous,expected=args.package,aapt=args.aapt,signer=args.apksigner)
    tree=subprocess.check_output([args.aapt,'dump','xmltree',args.apk,'--file','AndroidManifest.xml'],text=True)
    inspected_manifest(tree)
    check_embedded_channel(args.apk,args.channel,args.host)
    check_release_assets(args.apk)
    return md
if __name__=='__main__':
    import json
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('apk',type=Path)
    for x in ('channel','url','host','package','certificate','lab-certificate','aapt','apksigner'):
        p.add_argument('--'+x,required=True)
    p.add_argument('--previous',type=int,required=True)
    a=p.parse_args()
    try:print(json.dumps(preflight(a),sort_keys=True))
    except (ValueError,subprocess.CalledProcessError) as exc:p.exit(1,f'Beta retenida: {exc}\n')
