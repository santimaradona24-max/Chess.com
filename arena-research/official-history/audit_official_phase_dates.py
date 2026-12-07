"""Find strictly labelled patch section dates without treating publication as deployment."""
import argparse
import calendar
import csv
from datetime import date
from pathlib import Path
import re
from urllib.parse import urlparse

from index_official_clash_archive import BLOG, canonical, data
from index_official_sections import nodes, prose

MONTH={m.lower():i for i,m in enumerate(calendar.month_name) if m}
CAP=re.compile(r'^(?:(balance update|maintenance)\s*(?::|[-–—])?\s*)?'
               r'('+'|'.join(MONTH)+r')\s+(\d{1,2})(?:st|nd|rd|th)?(?:\s*,?\s*(\d{4}))?$',re.I)

def phase(label,title,published):
    m=CAP.fullmatch(label.strip())
    if m is None:return None
    action,month,day,year=m.groups()
    # Plain dates in event timetables are not effective balance dates.
    if not action and not re.search(r'\bbalance\b',title,re.I):return None
    years=[int(year)] if year else [published.year-1,published.year,published.year+1]
    votes=[]
    for y in years:
        try:d=date(y,MONTH[month.casefold()],int(day))
        except ValueError:continue
        if abs((d-published).days)<=62:votes.append(d)
    if len(votes)!=1:return None
    return ("explicit-"+action.casefold().replace(" ","-") if action else "dated-balance-header",
            votes[0],"year-stated" if year else "year-resolved-near-publication")

def candidates(block):
    if not isinstance(block,dict) or block.get('__typename')!='TextBlock':return
    yield (block.get('title') or '',"text-block-title")
    for n in nodes(block.get("text")):
        if isinstance(n,dict) and str(n.get('nodeType','')).startswith('heading-'):
            yield (prose(n),"rich-text-heading")

def main():
    p=argparse.ArgumentParser(description=__doc__)
    for k in ('articles','cache','out'):p.add_argument('--'+k,type=Path,required=True)
    p.add_argument('--as-of',type=date.fromisoformat,required=True)
    a=p.parse_args()
    rows=set()
    with a.articles.open() as f:
        for r in csv.DictReader(f,delimiter='\t'):
            if r['date_source']!='article' or r['as_of']!='True':continue
            u=canonical(r['url'])
            j=data((a.cache/(urlparse(u).path[len(BLOG)+1:-1].replace('/','_')+'.html')).read_bytes())
            pub=date.fromisoformat(j['publishDate'][:10])
            if pub>a.as_of:continue
            for n,b in enumerate(j['bodyCollection']):
                for heading,structure in candidates(b):
                    item=phase(heading,j['title'],pub)
                    if not item:continue
                    kind,stated,basis=item
                    rel='after-publication' if stated>pub else 'before-publication' if stated<pub else 'same-day'
                    rows.add((str(stated),str(pub),kind,rel,basis,structure,n,u))
    with a.out.open('w',newline='') as out:
        w=csv.writer(out,delimiter='\t',lineterminator='\n')
        w.writerow(('section_date','published_date','label_kind','relation','year_basis','structure','block_index','official_url'))
        w.writerows(sorted(rows))
    print(len(rows),'date anchors;',len({r[-1] for r in rows}),'official articles;',sum(r[3]=='after-publication' for r in rows),'after publication;',sum(r[3]=='before-publication' for r in rows),'before publication')
if __name__=='__main__':main()
