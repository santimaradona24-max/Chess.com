"""Resume a bounded primary-source inventory of card balance and rule changes."""
import collections, concurrent.futures, hashlib, json, re, sys, time
import urllib.request, urllib.error
from pathlib import Path
base=Path(__file__).resolve().parent
files=json.loads((base/'official-sitemap.json').read_text())
page_files=json.loads((base/'official-index.json').read_text())['entries']
latest={r['url']:r['date_utc'] for r in page_files}
next_data=re.compile(r'<script id="__NEXT_DATA__" type="application/json">([^<]+)</script>')
search={
 'evolution':r'\bevol(?:ution|ve|ved|utions)\b',
 'heroes':r'\bhero(?:es)?\b|hero slot',
 'champion':r'\bchampions?\b',
 'tiles':r'\btiles?\b|placement range|deploy(?:ment)? (?:area|range|radius)',
 'pocket':r'\bpocket\b|(?:tower|towers) (?:goes down|go down|is destroyed|are destroyed)',
 'cost':r'elixir cost|elixir spent|elixir refund',
 'range':r'(?:attack|sight|vision|power shot) range',
 'tempo':r'hit speed|first attack|deploy time|first hit|attacks? every',
 'targets':r'(?:targets?|targeting) (?:air|ground|building)|crown tower damage',
 'level':r'level (?:11|15|16)|tournament standard',
 'mode':r'(?:2v2|1v1|ladder|trophy road|chaos|touchdown|merge tactics)',
}
cards={k:re.compile(v,re.I) for k,v in {'knight':r'(?<![A-Za-z])Knight(?![A-Za-z])','archers':r'(?<![A-Za-z])Archers?(?![A-Za-z])',
 'minions':r'(?<![A-Za-z])Minions(?![A-Za-z])','arrows':r'\bArrows\b','fireball':r'\bFireball\b',
 'giant':r'(?<![A-Za-z])Giant(?![A-Za-z])','musketeer':r'\bMusketeer\b','mini-pekka':r'Mini\s+P\.?E\.?K\.?K\.?A\.?'
}.items()}
anchors=[
 '/en/games/clashroyale/blog/news/clash-royales-2nd-birthday/',
 '/en/games/clashroyale/blog/release-notes/season-9/',
 '/en/games/clashroyale/blog/release-notes/card-evolution-2/',
 '/en/games/clashroyale/blog/release-notes/december-update-2025/',
 '/en/games/clashroyale/blog/news/mid-march-update/',
 '/en/games/clashroyale/blog/release-notes/june-update-2026/',
 '/en/games/clashroyale/blog/release-notes/new-season-king-vs-king/',
 '/en/games/clashroyale/blog/release-notes/new-season-fight-the-holiday-spirit/'
]
targets=set('https://supercell.com'+p for p in anchors)
targets.update(i['url'] for i in files if '/release-notes/' in i['url'] or any(t in i['url'] for t in ('balance','evolution','heroes','champion')))
out=base/'official-mechanics-index.jsonl'
def body_strings(n):
 if isinstance(n,list):
  for it in n:yield from body_strings(it)
 elif isinstance(n,dict):
  for k,v in n.items():
   if k in ('value','text','title') and isinstance(v,str): yield v
   elif k not in ('asset','image','img','imgUrl','url','linkUrl'):yield from body_strings(v)
def scan(url):
 try:
  with urllib.request.urlopen(url,timeout=18) as r: raw=r.read()
  m=next_data.search(raw.decode('utf-8'))
  if not m:raise ValueError('page not indexed as official article')
  d=json.loads(m[1])['props']['pageProps']
  if not d.get('publishDate') or not d.get('title'):raise ValueError('missing title/publishDate')
  body=' '.join(body_strings(d.get('bodyCollection',{})))
  if len(body)<40:raise ValueError('official article body schema not readable')
  low=d['title'].lower()
  return {'url':url,'date_utc':d['publishDate'],'title':d['title'],'sha256':hashlib.sha256(raw).hexdigest(),
          'mode_note':'merge-tactics' if 'merge tactics' in low else 'check article/mode',
          'mechanics_index':{k:n for k,p in search.items() if (n:=len(re.findall(p,body,re.I)))},
          'starter_card_name_hits':{k:n for k,p in cards.items() if (n:=len(p.findall(body)))},
          'note':'Keyword index; card-name hits (e.g. Giant) may include compounds; check source before using a rule.'}
 except (urllib.error.URLError,TimeoutError,ValueError,KeyError,OSError) as error:
  return {'url':url,'error':type(error).__name__+': '+str(error)}
seen=set()
if out.exists():
 for line in out.read_text().splitlines():
  try:
   saved=json.loads(line)
   if 'date_utc' in saved or '--retry-errors' not in sys.argv:
    seen.add(saved['url'])
  except ValueError: pass
ordered=list(dict.fromkeys(['https://supercell.com'+p for p in anchors]+sorted(targets,key=lambda u:latest.get(u,''),reverse=True)))
pending=[i for i in ordered if i not in seen]
print('official targets:',len(ordered),'remaining:',len(pending),flush=True)
with out.open('a') as f,concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
 for i,result in enumerate(pool.map(scan,pending),1):
  f.write(json.dumps(result,ensure_ascii=False)+'\n');f.flush()
  if i%15==0 or i==len(pending):print('completed this pass:',i,'of',len(pending),flush=True)
records=list({d['url']:d for row in out.read_text().splitlines() if (d:=json.loads(row))}.values())
good=[row for row in records if 'date_utc' in row]
print('confirmed public metadata + body',len(good),'failures',len(records)-len(good),flush=True)
if good: print('dated article coverage:',min(i['date_utc'] for i in good),max(i['date_utc'] for i in good),flush=True)
