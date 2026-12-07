"""Index exact card/form labels with published section scope; no balance inference."""
import argparse
from collections import Counter
import csv
from datetime import date
import re
from pathlib import Path
from urllib.parse import urlparse

from index_official_card_headings import ALIASES, UNQUALIFIED, fold, parse_heading
from index_official_clash_archive import BLOG, canonical, data, strings

UNKNOWN="unscoped"
MODES={
    "merge-tactics": ('merge tactics',),
    "chaos-event": ('c h a o s','chaos draft','legends of chaos'),
    "seasonal-trophy-road": ('seasonal trophy road',),
    "daily-puzzles": ('daily puzzles','daily puzzle'),
    "touchdown": ('touchdown',),
    "friendly": ('friendly battles','friendly battle'),
    "practice": ('training camp','practice mode','practice rematch'),
    "2v2": ('2v2', 'two versus two'),
    "ranked": ('ranked',),
}
TOKENS=('paragraph','ordered-list','unordered-list','table')

def mode(text):
    padded=" "+fold(text)+" "
    hits={key for key, phrases in MODES.items()
          if any(" "+phrase+" " in padded for phrase in phrases)}
    return next(iter(hits)) if len(hits)==1 else "mixed" if len(hits)>1 else UNKNOWN

def nodes(tree):
    if not isinstance(tree,dict):return ()
    if "json" in tree:tree=tree["json"]
    return tree.get("content",()) if isinstance(tree,dict) else ()

def prose(node):return "".join(strings(node)).strip()

def bold_label(node):
    if node.get("nodeType")!="paragraph":return False
    children=node.get("content",())
    meaningful=[c for c in children if prose(c)]
    return bool(meaningful) and all(c.get("nodeType")=="text" and
        any(mark.get("type")=="bold" for mark in c.get("marks",())) for c in meaningful)

def index(title,blocks,keymap,known):
    # Only a positive local heading or an explicitly named whole-mode article
    # sets a mode. General releases are not presumed standard battle data.
    title_scope=mode(title)
    if title_scope not in {"merge-tactics","chaos-event","seasonal-trophy-road","daily-puzzles"}:
        title_scope=UNKNOWN
    stack={}
    rows=set()
    def add(raw,kind,description=()):
        card=parse_heading(raw,keymap)
        if card is None:return
        key,form=card
        if form==UNQUALIFIED and kind=="feature":
            nearest=next((x for _,x in sorted(stack.items(),reverse=True)),"")
            ability=any(re.match(r'^cycles?\s*[:\d]',prose(n),re.I) for n in description)
            if fold(nearest) in ("new evolution","new card evolution") and ability:
                form="evolution"
        scope=next((m for _,v in sorted(stack.items(),reverse=True) if (m:=mode(v))!=UNKNOWN),title_scope)
        rows.add((key,form,scope,kind,"family-only" if form==UNQUALIFIED else "known" if (key,form) in known else "review"))
    def enter(level,heading):
        for old in list(stack):
            if old>=level:del stack[old]
        stack[level]=heading
    for b in blocks:
        if not isinstance(b,dict):continue
        typ=b.get("__typename","")
        title=b.get("title") or ""
        if typ=="FeatureBlock":
            add(title,"feature",nodes(b.get("featureText")))
            continue
        if typ!="TextBlock":continue
        if title.strip():
            if parse_heading(title,keymap):
                add(title,"block-title")
            else:
                enter(2,title)
        content=tuple(n for n in nodes(b.get("text")) if isinstance(n,dict))
        for i,n in enumerate(content):
            typ=n.get("nodeType","")
            label=prose(n)
            if typ.startswith("heading-") and label:
                if parse_heading(label,keymap):
                    add(label,"heading")
                else:
                    enter(int(typ[-1]),label)
            elif label and bold_label(n) and i+1<len(content):
                following=content[i+1]
                typ2=following.get("nodeType")
                # A bold exact family gets promoted only when a body follows,
                # not for a table of contents, link, or prose mentioning a card.
                if typ2 in TOKENS and (typ2!="paragraph" or re.match(r'^[^:]{2,35}:\s*\S',prose(following))):
                    add(label,"bold-body-label")
    return rows

def main():
    args=argparse.ArgumentParser()
    for name in ('roster','articles','cache','out'):args.add_argument('--'+name,type=Path,required=True)
    args.add_argument('--as-of',type=date.fromisoformat,required=True)
    a=args.parse_args()
    with a.roster.open() as f: known={(r["key"],r["form"]) for r in csv.DictReader(f,delimiter="\t")}
    keymap={}
    for key,_ in known:
        for label in (fold(key),)+ALIASES.get(key,()):
            if label in keymap and keymap[label]!=key:raise ValueError("ambiguous alias "+label)
            keymap[label]=key
    rows=set()
    with a.articles.open() as f:
        for r in csv.DictReader(f,delimiter="\t"):
            if r['date_source']!='article' or r['as_of']!='True':continue
            u=canonical(r['url'])
            rel=urlparse(u).path[len(BLOG)+1:-1].replace('/','_')
            j=data((a.cache/(rel+'.html')).read_bytes())
            published=date.fromisoformat(j["publishDate"][:10])
            if published>a.as_of:continue
            for key,form,scope,style,identity in index(j['title'],j['bodyCollection'],keymap,known):
                rows.add((key,form,scope,style,identity,str(published),u))
    with a.out.open("w",newline="") as out:
        w=csv.writer(out,delimiter="\t",lineterminator="\n")
        w.writerow(("key","role_as_published","scope_as_published","structure","identity","published_utc","official_url"))
        w.writerows(sorted(rows))
    print(f"{len(rows)} rows, {len({r[-1] for r in rows})} official articles, {len({r[0] for r in rows})} distinct families")
    print(dict(Counter(r[2] for r in rows)))
    print(dict(Counter(r[3] for r in rows)))
if __name__=='__main__':main()
