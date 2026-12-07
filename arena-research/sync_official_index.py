"""Build a provenance index from public Supercell archive metadata. No game/account/asset access."""
import csv, json, re, sys, time, urllib.error, urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime,timezone
from pathlib import Path
from urllib.parse import urljoin

origin='https://supercell.com'
base='/en/games/clashroyale/blog/'
out=Path(__file__).resolve().parent
next_data=re.compile(r'<script id="__NEXT_DATA__" type="application/json">([^<]+)</script>')
def fetch(uri):
 for attempt in range(3):
  try:
   with urllib.request.urlopen(uri,timeout=18) as res:
    s=res.read().decode('utf-8')
   found=next_data.search(s)
   if not found: raise ValueError('missing public metadata')
   return json.loads(found[1])['props']['pageProps']
  except (urllib.error.URLError,TimeoutError,OSError,ValueError,KeyError) as e:
   if attempt==2:raise RuntimeError(f'{uri}: {e}') from e
   time.sleep(1.5*(attempt+1))
def kind(title,link):
 s=title.lower()
 if 'merge tactics' in s:return 'mode:merge-tactics'
 if any(x in s for x in ('balance','changes','wip')):return 'balance'
 if any(x in s for x in ('patch','update','season','evolution','champion','hero','introduc')):return 'release'
 if '/release-notes/' in link:return 'release-other'
 return 'context'
index=fetch(origin+base)
pages=index['pageNumbers']
def archive_page(p):
 uri=origin+base if p==1 else f'{origin}{base}page/{p}/'
 doc=index if p==1 else fetch(uri)
 if doc['currentPage']!=p:raise ValueError(f'wrong page {p}: {doc["currentPage"]}')
 return p,doc['articles'],uri
catalog={}; errors=[]
with ThreadPoolExecutor(max_workers=3) as pool:
 rows=[pool.submit(archive_page,p) for p in pages]
 for p,job in zip(pages,rows):
  try:
   p,entries,uri=job.result()
   for a in entries:
    link=urljoin(origin,a['linkUrl']).rstrip('/')+'/'
    if not link.startswith(origin+base):continue
    catalog[link]={'date_utc':a['publishDate'],'title':a['title'],'url':link,
                   'archive_page':p,'archive_url':uri,'kind':kind(a['title'],link)}
  except (ValueError,KeyError,RuntimeError) as exc:
   errors.append({'page':p,'error':str(exc)})
records=sorted(catalog.values(),key=lambda a:(a['date_utc'],a['url']))
artifact={'source':'Supercell English Clash Royale public blog index','indexed_at':datetime.now(timezone.utc).isoformat(),
          'pages_expected':len(pages),'pages_read':len(pages)-len(errors),'errors':errors,'entries':records}
(out/'official-index.json').write_text(json.dumps(artifact,indent=2,ensure_ascii=False)+'\n')
with (out/'official-index.csv').open('w') as f:
 writer=csv.DictWriter(f,fieldnames=['date_utc','title','url','archive_page','archive_url','kind'])
 writer.writeheader()
 writer.writerows(records)
print('pages',len(pages)-len(errors),'of',len(pages),'official entries',len(records))
if records:print('catalog range:',records[0]['date_utc'],records[-1]['date_utc'])
print('failed pages:',errors)
