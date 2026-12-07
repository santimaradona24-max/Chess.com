"""Associate exact roster names/form headings with published sources, not current stats."""
from collections import defaultdict,Counter
from datetime import date
from pathlib import Path
from urllib.parse import urlparse
import argparse
import csv
import json
import re
import unicodedata
from index_official_clash_archive import ARTICLE,BLOG,ROOT,canonical,data,strings

UNQUALIFIED="unspecified-card-family"
MODIFIERS={
    "evolution":("evo","evolved","evolutions","evolution","card evolution"),
    "hero":("hero","hero form"),
    "champion":("champion",),
    "base":("base","base card","normal"),
}
# Canonical card keys remain stable. These are orthography only, not a guess
# about naming changes, forms or effects.
ALIASES={
    "mini-pekka":("mini p e k k a","mini pekka"),
    "pekka":("p e k k a","pekka"),
    "x-bow":("x bow","xbow"),
    "goblinstein":("goblinstein",),
}
def fold(s):
    result=unicodedata.normalize('NFKD',s.lower())
    result=''.join(c for c in result if not unicodedata.combining(c))
    return ' '.join(re.findall(r'[a-z0-9]+',result))

def parse_heading(raw,keys):
    s=fold(raw)
    s=re.sub(r"\s+(?:buffs?|nerfs?|rework|bug fix|adjustment)$","",s)
    if s in keys:return keys[s],UNQUALIFIED
    for form,words in MODIFIERS.items():
        for word in words:
            if s.startswith(word+" ") and s[len(word)+1:] in keys:
                return keys[s[len(word)+1:]],form
            if s.endswith(" "+word) and s[:-len(word)-1] in keys:
                return keys[s[:-len(word)-1]],form
    return None

def headings(value):
    if isinstance(value,dict):
        ty=value.get('nodeType','')
        if isinstance(ty,str) and ty.startswith('heading-'):
            title=''.join(strings(value))
            if title.strip():yield title
        elif value.get('__typename') in ('FeatureBlock','TextBlock'):
            title=value.get('title')
            if isinstance(title,str) and title.strip():yield title
        for k,v in value.items():
            if k in ('content','json','text'):yield from headings(v)
    elif isinstance(value,list):
        for v in value:yield from headings(v)

def verify():
    keys={'archers':'archers','archer queen':'archer-queen','mini p e k k a':'mini-pekka',
          'p e k k a':'pekka','mega knight':'mega-knight','knight':'knight','three musketeers':'three-musketeers'}
    expected=[
        ('Archers',('archers',UNQUALIFIED)),('Archer Queen Evolution',('archer-queen','evolution')),
        ('Hero Mini P.E.K.K.A.',('mini-pekka','hero')),('Evolved P.E.K.K.A. (Nerf)',('pekka','evolution')),
        ('Mega Knight Evolution',('mega-knight','evolution')),('Knight Evolution Rework',('knight','evolution')),
        ('Three Musketeers buff',('three-musketeers',UNQUALIFIED)),
        ('Knight or Mega Knight',None),('Knight/Caballero',None),('Mighty Knight Ability',None),
        ('Knight Evolutions and Other Fixes',None),('Summary of the Hunt',None),
    ]
    for val,want in expected:
        if parse_heading(val,keys)!=want:raise AssertionError((val,parse_heading(val,keys),want))

def main():
    verify()
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--roster',type=Path,required=True)
    parser.add_argument('--articles',type=Path,required=True)
    parser.add_argument('--cache',type=Path,required=True)
    parser.add_argument('--out',type=Path,required=True)
    parser.add_argument('--as-of',type=date.fromisoformat,required=True)
    a=parser.parse_args()
    with a.roster.open() as fp: roster=list(csv.DictReader(fp,delimiter='\t'))
    known={(r['key'],r['form']) for r in roster}
    keys={}
    for key in {k for k,_ in known}:
        for alias in (fold(key),)+ALIASES.get(key,()):
            if alias in keys and keys[alias]!=key:raise ValueError("Ambiguous alias")
            keys[alias]=key
    data_rows=[]
    with a.articles.open() as fp:
        for entry in csv.DictReader(fp,delimiter='\t'):
            if entry['date_source']!='article' or entry['as_of']!='True':continue
            u=canonical(entry['url'])
            p=a.cache/(urlparse(u).path[len(BLOG)+1:-1].replace("/", "_")+'.html')
            node=data(p.read_bytes())
            pub=date.fromisoformat(node['publishDate'][:10])
            if pub>a.as_of:continue
            title=node['title']
            advisory='merge-only-title' if 'merge tactics' in title.lower() else 'mixed-or-unspecified'
            card_headings=set(filter(None,(parse_heading(s,keys) for s in headings(node['bodyCollection']))))
            for key,form in sorted(card_headings):
                data_rows.append((key,form,str(pub),advisory,'yes' if (key,form) in known else 'no',u))
    data_rows.sort()
    with a.out.open('w',newline='') as target:
        w=csv.writer(target,delimiter='\t',lineterminator='\n');w.writerow(('key','explicit_form','article_date_utc','scope_hint','in_existing_model_or_source_inventory','official_url'))
        w.writerows(data_rows)
    tally=Counter(x[1] for x in data_rows)
    families={x[0] for x in data_rows}
    explicit={(x[0],x[1]) for x in data_rows if x[1]!=UNQUALIFIED}
    accepted=explicit&known
    outside=explicit-known
    print('records',len(data_rows),'exact_scope',dict(tally),'families',len(families),'of',len({k for k,_ in known}),
          'official_articles',len({x[-1] for x in data_rows}),'distinct_explicit',len(explicit),'already_in_roster',len(accepted))
    print('outside of roster (review sources, no auto-add):',sorted(outside))
    print('families without exact heading (not absence of any discussion):',sorted({k for k,_ in known}-families))
    print('forms without exact heading (not absence of a form):',len({k for k in known if k[1] in MODIFIERS and k[1]!="base"}-explicit))

if __name__=='__main__':main()
