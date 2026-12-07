"""Index public Supercell articles without assuming a slug means a patch or its date."""
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor
from datetime import date
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.parse import urlparse
import argparse
import csv
import hashlib
import json
import re
import time
from xml.etree import ElementTree as ET

ROOT = "https://supercell.com"
BLOG = "/en/games/clashroyale/blog"
SITE = "/sitemap.xml"
NS = "{http://www.sitemaps.org/schemas/sitemap/0.9}"
ARTICLE = re.compile(BLOG + r"/([a-z-]+)/([a-z0-9-]+)/?$")
NEXT = re.compile(r'<script id="__NEXT_DATA__" type="application/json">(.*?)</script>',re.S)
BALANCE_WORDS=re.compile(r"balance|patch notes?|\bhotfix|update|rework|new season",re.I)
CARDS = {
    "knight": r"(?<!mega )(?:\bknight\b)",
    "giant": r"(?<!royal )(?<!electro )(?<!goblin )(?<!rune )(?<!skeleton )(?<! snowball)(?:\bgiant\b)(?!\s+snowball)",
    "mini_pekka": r"\bmini[\s.]*p\.?e\.?k\.?k\.?a\b",
    "musketeer": r"\bmusketeer\b",
    "archers": r"\barchers\b",
    "minions": r"(?<!mega )\bminions\b",
    "arrows": r"\barrows\b",
    "fireball": r"\bfireball\b",
}

def canonical(url):
    parsed=urlparse(url)
    if parsed.scheme!="https" or parsed.netloc!="supercell.com" or parsed.query or parsed.fragment:
        raise ValueError(f"Unexpected host or query: {url}")
    m=ARTICLE.fullmatch(parsed.path)
    if not m or m[1]=="page":raise ValueError(f"Not an English article: {url}")
    return ROOT+parsed.path.rstrip("/")+"/"

def fetch(cache, key, url):
    p=cache/key
    if p.exists():return p.read_bytes()
    for attempt in range(3):
        try:
            time.sleep(.22)
            with urlopen(Request(url,headers={"User-Agent":"Arena-source-index/1.0","Accept-Encoding":"identity"}),timeout=12) as r:
                pu=urlparse(r.geturl())
                if pu.scheme!="https" or pu.netloc!="supercell.com":
                    raise ValueError("Official source redirected off-domain")
                raw=r.read(12_000_001)
            if len(raw)>12_000_000:raise ValueError("Oversize response")
            p.with_suffix(p.suffix+".part").write_bytes(raw)
            p.with_suffix(p.suffix+".part").replace(p)
            return raw
        except (OSError,ValueError):
            if attempt==2:raise
            time.sleep(attempt+1)

def data(raw):
    m=NEXT.search(raw.decode())
    if not m:raise ValueError("No official page metadata")
    return json.loads(m[1])["props"]["pageProps"]

def paths_from_sitemap(cache):
    top=ET.fromstring(fetch(cache,"sitemap.xml",ROOT+SITE))
    found=set()
    for ref in top.findall(f"{NS}sitemap/{NS}loc"):
        filename=urlparse(ref.text).path
        if not re.fullmatch(r"/sitemap-[0-9]+\.xml",filename) or ref.text!=ROOT+filename:
            raise ValueError(f"Unexpected nested sitemap: {ref.text}")
        doc=ET.fromstring(fetch(cache,filename[1:],ref.text))
        for record in doc.findall(f"{NS}url/{NS}loc"):
            u=record.text
            if u.startswith(ROOT+BLOG+"/"):
                try: found.add(canonical(u))
                except ValueError:continue
    return found

def archive(cache):
    def page(i):
        url=ROOT+BLOG+("/" if i==1 else f"/page/{i}/")
        node=data(fetch(cache,f"archive-{i}.html",url))
        if i!=int(node["currentPage"]):raise ValueError(f"Server changed page {i}")
        records={}
        for a in node["articles"]:
            if a["locale"]!="en" or a["category"]!="Clash Royale":
                raise ValueError((i,a["locale"],a["category"]))
            records[canonical(ROOT+a["linkUrl"])]=(a["publishDate"],i,a["title"])
        return records,max(node["pageNumbers"])
    first,total=page(1)
    duplicate=defaultdict(list)
    with ThreadPoolExecutor(max_workers=4) as exe:
        for records,end in exe.map(page,range(2,total+1)):
            if end!=total:raise ValueError("Archive pagination changed during fetch")
            for url,row in records.items():
                if url in first:
                    if not duplicate[url]:duplicate[url].append(first[url])
                    duplicate[url].append(row)
                else:first[url]=row
    return first,total,dict(duplicate)

def strings(x):
    if isinstance(x,dict):
        # Structured rich text nodes have their own textual value. Other
        # numeric fields, author aliases, art captions and links aren't cards.
        if x.get("nodeType")=="text" and isinstance(x.get("value"),str):
            yield x["value"]
        else:
            for k,v in x.items():
                if k not in ("links","hero","thumbnail","sys","imgUrl","altText","image"):
                    yield from strings(v)
    elif isinstance(x,list):
        for y in x:yield from strings(y)

def read_article(source,cache):
    slug=canonical(source)[len(ROOT+BLOG)+1:-1].replace("/","_")
    p=data(fetch(cache,slug+".html",source))
    if p.get("locale")!="en" or p.get("gameName")!="Clash Royale":
        raise ValueError("Wrong locale or title from site")
    if not isinstance(p.get("title"),str):raise ValueError("Missing article title")
    published=date.fromisoformat(p["publishDate"][:10])
    parts=list(strings(p.get("bodyCollection",[])))
    text=" ".join(parts).lower()
    mentions={k:len(re.findall(v,text,re.I)) for k,v in CARDS.items()} if parts else {}
    return published,p["title"],mentions,bool(parts),bool(p.get("showInNewsFeed"))

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache",type=Path,required=True)
    parser.add_argument("--out",type=Path,required=True)
    parser.add_argument("--as-of",type=date.fromisoformat,required=True)
    parser.add_argument("--fetch-articles",action="store_true")
    parser.add_argument("--inventory-only",action="store_true")
    parser.add_argument("--jobs",type=int,default=4,choices=range(1,6))
    args=parser.parse_args()
    args.out.mkdir(parents=True,exist_ok=True);args.cache.mkdir(parents=True,exist_ok=True)
    links=paths_from_sitemap(args.cache)
    archived,pages,duplicates=({},0,{}) if args.inventory_only else archive(args.cache)
    print("Archived aliases with conflicting records",len(duplicates),flush=True)
    print("Sitemap articles",len(links),"dated archive",len(archived),"pages",pages,flush=True)
    print("Sitemap only",len(links-archived.keys()),"archive only",len(archived.keys()-links),flush=True)
    missing={}; rows=[]
    def request(u):
        source="sitemap+archive" if u in links and u in archived else "sitemap" if u in links else "archive"
        category,slug=ARTICLE.fullmatch(urlparse(u).path).groups()
        entry={"url":u,"source":source,"section":category,"slug":slug}
        if u in archived and u not in duplicates:
            original,page,title=archived[u]
            entry.update(date_utc=original[:10],archive_page=page,article_title=title,date_source="archive")
        if args.fetch_articles:
            try:
                pub,title,mentions,body_in_snapshot,in_news_feed=read_article(u,args.cache)
                if "date_utc" in entry and str(pub)!=entry["date_utc"]:entry["date_mismatch"]=entry["date_utc"]
                entry.update(date_utc=str(pub),article_title=title,date_source="article",body_in_snapshot=body_in_snapshot,in_news_feed=in_news_feed)
                if mentions:entry["mentions"]=mentions
            except (ValueError,KeyError,TypeError,OSError) as err:
                entry["article_unverified"]=type(err).__name__
        if entry.get("date_utc"):
            entry["as_of"]=entry["date_utc"]<=str(args.as_of)
        return entry
    with ThreadPoolExecutor(max_workers=args.jobs) as exe:
        for entry in exe.map(request,sorted(links|archived.keys())):
            rows.append(entry)
            if args.fetch_articles and len(rows)%25==0:print("Checked",len(rows),flush=True)
            if "article_unverified" in entry:missing[entry["url"]]=entry["article_unverified"]
    cols=("date_utc","section","slug","source","date_source","archive_page","as_of","body_in_snapshot","article_unverified","article_title","url")
    # Pure index. Nothing here is a chart of actually tested changes or deployment rules.
    with (args.out/"official-article-index.tsv").open("w",newline="") as fh:
        w=csv.DictWriter(fh,fieldnames=cols,delimiter="\t",extrasaction="ignore",lineterminator="\n")
        w.writeheader();w.writerows(sorted(rows,key=lambda x:(x.get("date_utc",""),x["url"]),reverse=True))
    (args.out/"official-article-mentions.json").write_text(json.dumps({
        "cutoff_inclusive":str(args.as_of),
        "archives":pages,
        "rows":len(rows),
        "counts":dict(Counter(x["section"] for x in rows)),
        "local_source_digests":{p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in sorted(args.cache.glob("sitemap*.xml"))},
        "archive_slug_collisions":duplicates,
        "dates_checked":sum(x.get("date_source")=="article" for x in rows),
        "archive_dates_only":sum(x.get("date_source")=="archive" for x in rows),
        "title_balance_candidates":sum(bool(BALANCE_WORDS.search(x.get("article_title",""))) for x in rows if x.get("as_of")),
        "lexical_hits_not_rules":[{"url":x["url"],"date_utc":x["date_utc"],"matches":{k:v for k,v in x["mentions"].items() if v}}
                                for x in rows if x.get("as_of") and any(x.get("mentions",{}).values())],
        "fetch_failures":missing
    },ensure_ascii=False,indent=2)+"\n")
    print("Checked article dates",sum(x.get("date_source")=="article" for x in rows),
          "body fields",sum(x.get("body_in_snapshot",False) for x in rows),"fetch failures",len(missing),flush=True)

if __name__=="__main__":main()
