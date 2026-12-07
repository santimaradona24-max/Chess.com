"""Join only identity/form coverage, never let simulator numbers overwrite official claims."""
from __future__ import annotations
import argparse
from collections import Counter
import csv
import json
from pathlib import Path
import re
from urllib.parse import urlparse

HERE = Path(__file__).resolve().parent
FORMS = frozenset(("base", "evolution", "hero", "champion"))

def key(name: str, form: str) -> str:
    name = re.sub(r"[^a-z0-9]+", "-", name.casefold()).strip("-")
    if form == "hero":
        name = name.removeprefix("hero-")
    # Punctuation only; never collapse Near match, Mini and regular.
    return {"p-e-k-k-a":"pekka", "mini-p-e-k-k-a":"mini-pekka"}.get(name, name)

def read_scoped_rules(here: Path):
    sources = json.loads((here / "current-rules-evidence.json").read_text())
    for url in sources["sources"].values():
        p = urlparse(url)
        assert p.scheme=="https" and p.hostname in {"supercell.com","support.supercell.com"}
    rules = sources["rules"]
    ruleset_keys = [tuple(row[k] for k in ("key","mode","epoch","role","field")) for row in rules]
    assert len(ruleset_keys) == len(set(ruleset_keys))
    for rec in rules+sources["additional_identities"]:
        assert rec["sources"] and all(s in sources["sources"] for s in rec["sources"])
    return sources


def make_tables(here: Path):
    sources = read_scoped_rules(here)
    known = json.loads((here / "official-known-forms.json").read_text())
    indexed = {}
    for rec in known["variants"]:
        k=(key(rec["key"],rec["form"]),rec["form"])
        assert k not in indexed, k
        indexed[k] = {s["url"] for s in rec["sources"]}
    for rec in sources["additional_identities"]:
        k=(key(rec["key"],rec["form"]),rec["form"])
        indexed.setdefault(k,set()).update(sources["sources"][v] for v in rec["sources"])
    sim = {}
    with (here/"upstream-simulator-catalog.tsv").open(newline="") as f:
        for rec in csv.DictReader(f,delimiter="\t"):
            form=rec["form"]
            k=(key(rec["name"],form),form)
            assert form in FORMS and k not in sim, k
            sim[k]=rec
    rows=[]
    for k in sorted(set(indexed)|set(sim)):
        rec=sim.get(k)
        present=k in indexed
        state=("official-and-simulator" if rec else "official-only") if present else "simulator-only"
        rows.append(dict(key=k[0],form=k[1],identity_coverage=state,
                         simulator_id=rec["sim_id"] if rec else "",
                         simulator_cost=rec["cost"] if rec else "",
                         sources=" ".join(sorted(indexed.get(k,{}))),
                         current_combat="not-certified", current_tile="not-certified"))
    return rows, sources["rules"]


def verify(rows, rules):
    safe={(r["key"],r["form"]):r for r in rows}
    # Important cross-version distinctions must survive every regenerate.
    assert ("archers","evolution") in safe and ("archer-queen","evolution") in safe
    assert ("giant","evolution") in safe and ("giant","hero") in safe
    assert ("minion-giant","base") in safe and ("minions","base") in safe
    assert safe["mirror","evolution"]["identity_coverage"]=="official-only"
    assert safe["barbarian-king","champion"]["identity_coverage"]=="official-only"
    assert safe["valkyrie","hero"]["identity_coverage"]=="official-only"
    assert safe["valkyrie","hero"]["simulator_cost"]==""
    assert safe["clone","base"]["identity_coverage"]=="official-and-simulator"
    assert safe["hog-rider","base"]["identity_coverage"]=="official-and-simulator"
    assert ("zappies","evolution") not in safe   # C.H.A.O.S. modifier isn't a form.
    assert all(x["current_tile"]=="not-certified" for x in rows)
    assert len(safe)==len(rows), "duplicate card/form"
    assert all(x["current_combat"]=="not-certified" and x["form"] in FORMS for x in rows)
    for row in rows:
        marked = row["identity_coverage"]
        assert marked in {"official-and-simulator", "official-only", "simulator-only"}
        assert bool(row["sources"]) == (marked != "simulator-only")
        assert bool(row["simulator_id"]) == (marked != "official-only")
    latest={(x["key"],x["mode"],x["epoch"],x["field"]):x["value"] for x in rules}
    if ("fireball","standard-balance-patch","2026-09-08","crown-tower-damage-declared") in latest:
        assert latest["fireball","standard-balance-patch","2026-09-08","crown-tower-damage-declared"]["after"] == 159
        assert latest["fireball","standard-balance-patch","2026-06","crown-tower-damage-declared"]["after"] == 172
        assert ("giant","chaos-draft","2026-12","giant-barrel-damage-and-travel") in latest


def main():
    arg=argparse.ArgumentParser(description=__doc__)
    arg.add_argument("--regenerate",action="store_true",help="requires the separately collected source snapshots")
    args=arg.parse_args()
    if args.regenerate:
        required=("official-known-forms.json","upstream-simulator-catalog.tsv")
        missing=[name for name in required if not (HERE/name).is_file()]
        if missing:
            arg.error("missing source snapshots: "+", ".join(missing)+"; omit --regenerate to validate the checked-in crosswalk")
        rows,rules=make_tables(HERE)
        verify(rows,rules)
        with (HERE/"card-coverage-audit.tsv").open("w",newline="") as out:
            table=csv.DictWriter(out,rows[0].keys(), delimiter="\t",lineterminator="\n")
            table.writeheader();table.writerows(rows)
    else:
        with (HERE/"card-coverage-audit.tsv").open(newline="") as inp:
            rows=list(csv.DictReader(inp,delimiter="\t"))
        rules=read_scoped_rules(HERE)["rules"]
        verify(rows,rules)
    statuses=Counter(r["identity_coverage"] for r in rows)
    print(len(rows),"separate identities/forms;",dict(statuses),len(rules),"audited scoped claims")
    for row in rows:
        if row["identity_coverage"]=="official-only":print(row["key"],row["form"])
if __name__=="__main__":
    main()
