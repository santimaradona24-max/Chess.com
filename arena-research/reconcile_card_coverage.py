"""Join only identity/form coverage, never let simulator numbers overwrite official claims."""
from __future__ import annotations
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

def make_tables(here: Path):
    sources = json.loads((here / "current-rules-evidence.json").read_text())
    known = json.loads((here / "official-known-forms.json").read_text())
    for url in sources["sources"].values():
        p = urlparse(url)
        assert p.scheme=="https" and p.hostname in {"supercell.com","support.supercell.com"}
    rules = sources["rules"]
    ruleset_keys = [tuple(row[k] for k in ("key","mode","epoch","role","field")) for row in rules]
    assert len(ruleset_keys) == len(set(ruleset_keys))
    for rec in rules+sources["additional_identities"]:
        assert rec["sources"] and all(s in sources["sources"] for s in rec["sources"])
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
    return rows, rules

def main():
    rows,rules=make_tables(HERE)
    safe={(r["key"],r["form"]):r for r in rows}
    # Important cross-version distinctions must survive every regenerate.
    assert ("archers","evolution") in safe and ("archer-queen","evolution") in safe
    assert ("giant","evolution") in safe and ("giant","hero") in safe
    assert ("minion-giant","base") in safe and ("minions","base") in safe
    assert safe["mirror","evolution"]["identity_coverage"]=="official-only"
    assert safe["barbarian-king","champion"]["identity_coverage"]=="official-only"
    assert ("zappies","evolution") not in safe   # C.H.A.O.S. modifier isn't a form.
    assert all(x["current_tile"]=="not-certified" for x in rows)
    with (HERE/"card-coverage-audit.tsv").open("w",newline="") as out:
        table=csv.DictWriter(out,rows[0].keys(), delimiter="\t",lineterminator="\n")
        table.writeheader();table.writerows(rows)
    statuses=Counter(r["identity_coverage"] for r in rows)
    print(len(rows),"separate identities/forms;",dict(statuses),len(rules),"audited scoped claims")
    for row in rows:
        if row["identity_coverage"]=="official-only":print(row["key"],row["form"])
if __name__=="__main__":
    main()
