"""Bake the optional, fixed HTTPS release channel into the Android app."""
import json
import os
import re
import sys
from urllib.parse import urlsplit

url=os.environ.get('ARENA_UPDATE_MANIFEST','')
host=''
if url:
    u=urlsplit(url)
    if not (re.fullmatch(r'https://[a-zA-Z0-9.-]+(?:\:[0-9]+)?/[a-zA-Z0-9/._%-]+',url)
            and u.hostname and '.' in u.hostname and u.port in (None,443)
            and not u.query and not u.fragment and not u.username and not u.password):
        raise SystemExit('Canal no permitido: se requiere una URL HTTPS fija')
    host=u.hostname
with open(sys.argv[1],'w',encoding='utf-8') as out:
    diagnostic='false' if os.environ.get('ARENA_DISTRIBUTION')=='1' else 'true'
    opening='true' if diagnostic=='true' and os.environ.get('ARENA_STARTER_DECK_HAND') else 'false'
    out.write('package org.arena.capture;\nfinal class ReleaseChannel {\n'
              f'  static final String URL="{url}", HOST="{host}";\n'
              f'  static final boolean ENABLE_FIXTURE={diagnostic};\n'
              f'  static final boolean ENABLE_OPENING_PILOT={opening};\n'
              f'  static final boolean PRIVATE_CHANNEL={"true" if diagnostic=="false" else "false"};\n'
              '}\n')

if len(sys.argv)>2 and url:
    with open(sys.argv[2],'w',encoding='utf-8') as meta:
        json.dump({'channel':url,'host':host},meta,sort_keys=True)
