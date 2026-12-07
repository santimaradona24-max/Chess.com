"""Extract source-linked named form headings from official article sections."""
import concurrent.futures, csv, json, re, time, unicodedata
from pathlib import Path
from urllib.request import urlopen
root=Path(__file__).resolve().parent
raw=[json.loads(line) for line in (root/'official-mechanics-index.jsonl').read_text().splitlines()]
cands=[r for r in raw if 'date_utc' in r and any(k in r.get('mechanics_index',{}) for k in ('evolution','heroes','champion')) and r['date_utc']>='2023-06-01' and 'merge-tactics' not in r['url']]
nxt=re.compile(r'<script id="__NEXT_DATA__" type="application/json">([^<]+)</script>')
form_match=re.compile(r'^(?:〔?\s*)(?:(?P<pre>hero|heroic|evolved)\s+(?P<card_before>[\w. &’\'-]{2,36})|(?P<card_after>[\w. &’\'-]{2,36})\s+(?P<post>evolution|hero))\b',re.I)
skip=re.compile(r'^new|^card$|^cards$|^card evolutions|^balanc|^remaining|launch|deck|in battles|changes|form|abilities|unlocked|slots?|\bmode\b',re.I)
def letters(n):
 if isinstance(n,dict):
  if n.get('nodeType')=='text':yield n.get('value','')
  else:
   for part in n.get('content',[]):yield from letters(part)
 elif isinstance(n,list):
  for p in n:yield from letters(p)
def walk(n):
 if isinstance(n,dict):
  if str(n.get('nodeType','')).startswith('heading-'):
   yield ' '.join(''.join(letters(n)).split())
  for k,v in n.items():
   if k=='title' and isinstance(v,str) and v.strip():yield v.strip()
   elif k in ('content','text','json','featureText','bodyCollection'):yield from walk(v)
 elif isinstance(n,list):
  for part in n:yield from walk(part)
def scan(rec):
 try:
  with urlopen(rec['url'],timeout=14) as res: html=res.read().decode('utf-8')
  m=nxt.search(html)
  if not m:return rec['url'],[],True
  data=json.loads(m[1])['props']['pageProps']
  rows=[]
  for name in walk(data.get('bodyCollection',[])):
   hit=form_match.search(name)
   if not hit:continue
   word=hit['pre'] or hit['post']; card=(hit['card_before'] or hit['card_after']).strip()
   if skip.search(card) or len(card.split())>5:continue
   norm=' '.join(unicodedata.normalize('NFKC',card).casefold().split()).strip(' -')
   if not norm:continue
   rows.append((norm,'hero' if word.lower().startswith('hero') else 'evolution',card,rec['date_utc'],rec['url']))
  return rec['url'],list(set(rows)),False
 except (OSError,ValueError,KeyError,TimeoutError) as e:
  return rec['url'],[],True
out=root/'official-variant-mentions.tsv';errors=[]
with out.open('w') as f, concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
 w=csv.writer(f,delimiter='\t');w.writerow(['key','mentioned_form','article_card_label','article_date_utc','official_url'])
 for url,rows,err in pool.map(scan,sorted(cands,key=lambda r:r['date_utc'],reverse=True)):
  if err:errors.append(url)
  for row in sorted(rows):w.writerow(row)
  f.flush()
(root/'official-variant-scan-status.json').write_text(json.dumps({'attempted':len(cands),'failed_urls':errors,'scope':'heading mentions; human review required; not a complete roster'},indent=2)+'\n')
print('official pages attempted',len(cands),'failures',len(errors))
