"""Normalize official named form mentions without treating them as current combat stats."""
import csv,json,re
from pathlib import Path
here=Path(__file__).resolve().parent
def normalize(s):
 return re.sub(r'[^a-z0-9]+',' ',s.casefold()).strip()
aliases={
 'archer':'archers','archers card':'archers','barbarians barbarians':'barbarians',
 'dart goblin and':'dart goblin','mortar mortar':'mortar','p e k k a':'pekka',
 'mini p e k k a':'mini pekka'
}
articles={}
source=here/'official-variant-mentions.tsv'
with source.open() as f:
 for item in csv.DictReader(f,delimiter='\t'):
  k=normalize(item['key']);k=aliases.get(k,k)
  if k in ('coins','more','unlock a'):continue
  # Multiple headings may refer to same card form, not a distinct entity.
  articles.setdefault((k,item['mentioned_form']),set()).add((item['article_date_utc'],item['official_url']))
current=json.loads((here/'mechanics-baseline.json').read_text())
for k,form,n in [
 ('archer queen','evolution','december_2026'),('barbarian king','champion','december_2026'),
 ('giant','evolution','november_2026'),('mirror','evolution','november_2026')
]:
 form_source=current['sources'][n]
 date=next(a['date'] for a in current['history_verified'] if a['source']==n)
 articles.setdefault((k,form),set()).add((date,form_source))
result=[]
for (k,form),vs in sorted(articles.items()):
 source=sorted(vs)
 result.append({'key':k.replace(' ','-'),'form':form,'first_indexed_mention':source[0][0],
                'last_indexed_mention':source[-1][0],
                'sources':[{'article_date':i,'url':j} for i,j in source],
                'combat_validation':'not inferred from mention'})
out=here/'official-known-forms.json'
out.write_text(json.dumps({'as_of':'2026-12-07','coverage':'official mentions curated by name; not a claim of complete current roster',
                           'variants':result},ensure_ascii=False,indent=2)+'\n')
from collections import Counter
print(len(result),Counter(x['form'] for x in result))
for r in result:
 assert r['sources'] and all(s['url'].startswith('https://supercell.com/') for s in r['sources'])
