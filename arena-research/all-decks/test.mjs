import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
import {parseCatalog,cross,report,subsets,deckGroups,groupMatchups} from "./coverage.mjs";
import {rankFromRollouts} from "./initiative.mjs";
import {profiles} from "./profiles.mjs";
const text=readFileSync(new URL("../card-coverage-audit.tsv",import.meta.url),"utf8").trimEnd();
const cards=parseCatalog(text), r=report(cards);
assert.deepEqual(r,{"families":124,"forms":{"champion":9,"evolution":46,"base":115,"hero":18},"pairs":35344,"pendingByStatus":{"not-run":179574,"needs-simulator-mapping":32490},"completeOutcomes":0,"deckSubsets2to4":[[2,28],[3,56],[4,70]]});
const tests=[[[{"id":"esperar","kind":"wait","results":{"ready":0,"unready":0}},{"id":"atacar","kind":"play","results":{"ready":4,"unready":25},"legalInSimulation":true},{"id":"ciclar","kind":"play","results":{"ready":3,"unready":5},"legalInSimulation":true}],6,"atacar"],[[{"id":"esperar","kind":"wait","results":{"ready":0,"unready":0}},{"id":"sobreextender","kind":"play","results":{"ready":-17,"unready":40},"legalInSimulation":true},{"id":"presionar","kind":"play","results":{"ready":-2,"unready":14},"legalInSimulation":true}],6,"presionar"],[[{"id":"esperar","kind":"wait","results":{"ready":0,"unready":0}},{"id":"sobreextender","kind":"play","results":{"ready":-17,"unready":40},"legalInSimulation":true}],6,"esperar"],[[{"id":"esperar","kind":"wait","results":{"ready":0,"unready":0}},{"id":"casilla ilegal","kind":"play","results":{"ready":10,"unready":40},"legalInSimulation":false}],6,"esperar"],[[{"id":"esperar","kind":"wait","results":{"ready":0,"unready":0}},{"id":"rival no evaluado","kind":"play","results":{"ready":null,"unready":40},"legalInSimulation":true}],6,"esperar"],[[{"id":"esperar","kind":"wait","results":{"ready":0,"unready":0}},{"id":"apertura","kind":"play","results":{"ready":4,"unready":8},"legalInSimulation":true},{"id":"ataque sin reserva","kind":"play","results":{"ready":-8,"unready":30},"legalInSimulation":true}],3,"apertura"],[[{"id":"esperar","kind":"wait","results":{"ready":0,"unready":0}},{"id":"carril opuesto","kind":"play","results":{"ready":6,"unready":10},"legalInSimulation":true},{"id":"mismo carril","kind":"play","results":{"ready":2,"unready":8},"legalInSimulation":true}],6,"carril opuesto"],[[{"id":"esperar","kind":"wait","results":{"ready":0}},{"id":"atacar","kind":"play","results":{"ready":3,"unready":5},"legalInSimulation":true}],6,null]];
for(const [actions, risk, want] of tests) assert.equal(rankFromRollouts(actions,{ready:1,unready:2},risk).choice,want);
const ids=new Set(), mirrors=new Set();
for(const c of cross(cards)){
  assert.equal(c.outcome,null);assert.equal(c.placements,null);
  assert(!ids.has(c.testId));ids.add(c.testId);
  if(c.ours===c.rival) mirrors.add(c.ours);
}
assert.equal(ids.size,212064);assert.equal(mirrors.size,188);
assert.throws(()=>parseCatalog(text+"\n"+text.split(/\r?\n/)[1]),/duplicate/);
assert.equal([...subsets(["a","b"],3)].length,0);
console.log(JSON.stringify(r,null,2));
console.log(tests.length+" synthetic initiative controls passed.");
const json = path => JSON.parse(readFileSync(new URL(path,import.meta.url),"utf8"));
const prof=profiles(cards,json("../current-rules-evidence.json"),json("./reference-cases.json").cases);
assert.deepEqual(prof,json("./card-profiles.json"));
assert.equal(prof.filter(x=>x.exactFormRuleRefs.length).length,26);
assert(prof.every(x=>!x.usageCertified&&!x.counterCertified&&!x.placementCertified));

const distinct=[...new Map(cards.map(c=>[c.key,c])).values()];
const ours=distinct.slice(0,8), rival=distinct.slice(-8);
assert.equal([...deckGroups(ours)].length,255);
assert.equal([...deckGroups(rival)].filter(g=>g.length===4).length,70);
assert.throws(()=>[...deckGroups([...ours.slice(0,7),ours[0]])],/eight distinct/);
assert.equal([...groupMatchups(ours,rival)].length,65025);
const historical=readFileSync(new URL("./historical-catalog-crosscheck.tsv",import.meta.url),"utf8").trimEnd().split("\n").slice(1).map(row=>row.split("\t"));
assert.equal(historical.length,115);
assert.equal(historical.filter(x=>x[1]).length,104);
assert.deepEqual(historical.filter(x=>x[5]==="disagrees").map(x=>x[0]),["goblin-hut","mirror"]);
