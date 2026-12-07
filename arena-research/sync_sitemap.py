"""Index official published canonical sources for historical rule audit."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.request import urlopen
from urllib.parse import urlsplit
from xml.etree import ElementTree as xml
import collections, csv, re, json
root=Path(__file__).resolve().parent
ns={'s':'http://www.sitemaps.org/schemas/sitemap/0.9'}
index_path=root/'source-sitemap.xml'
if not index_path.exists():
 with urlopen('https://supercell.com/sitemap.xml',timeout=25) as source:
  index_path.write_bytes(source.read())
sites=[i.text for i in xml.parse(index_path).getroot().findall('.//s:loc',ns)]
def scan(url):
 with urlopen(url,timeout=30) as r:
  content=r.read()
 doc=xml.fromstring(content)
 out=[]
 for node in doc.findall('s:url',ns):
  link=node.findtext('s:loc',namespaces=ns)
  if link is None:continue
  p=urlsplit(link).path
  if not re.fullmatch(r'/en/games/clashroyale/blog/(?:release-notes|news|esports|community)/[^/]+/?',p):continue
  out.append({'url':link.rstrip('/')+'/', 'lastmod':node.findtext('s:lastmod',namespaces=ns), 'sitemap':url})
 return out
index={}
with ThreadPoolExecutor(max_workers=2) as pool:
 for result in pool.map(scan,sites):
  for row in result:index[row['url']]=row
records=sorted(index.values(),key=lambda x:x['url'])
(root/'official-sitemap.json').write_text(json.dumps(records,indent=2)+'\n')
print('Sitemaps:',len(sites),'unique official Clash Royale English posts:',len(records))
print(collections.Counter(urlsplit(i['url']).path.split('/')[5] for i in records))
print('release and balance targets',sum('/release-notes/' in i['url'] or any(t in i['url'] for t in ('balance','evolution','heroes','champion')) for i in records))
