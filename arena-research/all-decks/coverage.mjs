// Research only. Counts and materializes test inputs, never derives counters from a name.
export const contexts = Object.freeze([
  "opening-at-cap", "punish-after-spend", "build-push", "hold-lane",
  "convert-defense", "protect-lead"
]);
export function parseCatalog(tsv) {
  const [header, ...rows] = tsv.trim().split(/\r?\n/);
  if (header.split("\t").slice(0,5).join(",") !== "key,form,identity_coverage,simulator_id,simulator_cost")
    throw new Error("catalog schema mismatch");
  const seen = new Set();
  return rows.map(line => {
    const [key, form, source, simulatorId, simulatorCost, refs] = line.split("\t");
    if (!key || !["base","champion","evolution","hero"].includes(form))
      throw new Error("invalid identity");
    if (!["official-and-simulator","official-only","simulator-only"].includes(source))
      throw new Error("invalid source");
    const id = key + ":" + form;
    if (seen.has(id)) throw new Error("duplicate " + id);
    seen.add(id);
    return {id, key, form, source, simulatorId:simulatorId||null,
      unverifiedSimulatorCost:simulatorCost==="" ? null : Number(simulatorCost),
      linkedSources:(refs||"").split(/\s+/).filter(Boolean)};
  });
}
export function* cross(cards, selected=contexts) {
  // Ordered: an action from our side against a hypothesis about the other side.
  // Mirrors are intentional; one family can occur in both decks.
  for (const ours of cards) for (const rival of cards) for (const context of selected) {
    yield { testId: [ours.id, rival.id, context].join("|"), ours:ours.id,
      rival:rival.id, context, outcome:null, placements:null,
      status:ours.simulatorId===null||rival.simulatorId===null?"needs-simulator-mapping":"not-run" };
  }
}
export function* subsets(cards,k,start=0,prefix=[]) {
  if(!Number.isInteger(k)||k<0) throw new RangeError("invalid subset length");
  if(k===0) { yield prefix; return; }
  for(let i=start;i<=cards.length-k;i++) yield* subsets(cards,k-1,i+1,[...prefix,cards[i]]);
}
export function report(catalog) {
  const n=catalog.length, pairs=n*n, forms={}, statuses={};
  for(const c of catalog) forms[c.form]=(forms[c.form]||0)+1;
  for(const t of cross(catalog)) statuses[t.status]=(statuses[t.status]||0)+1;
  return {families:new Set(catalog.map(c=>c.key)).size, forms, pairs,
    pendingByStatus:statuses, completeOutcomes:0,
    deckSubsets2to4:[2,3,4].map(k=>[k,[...subsets([...Array(8).keys()],k)].length])};
}

/** Every nonempty subset of a valid eight-family deck, including the whole deck. */
export function* deckGroups(deck){
  if(!Array.isArray(deck)||deck.length!==8||deck.some(c=>!c?.id||!c.key)
      ||new Set(deck.map(c=>c.key)).size!==8) throw new Error("deck must contain eight distinct families");
  for(let size=1;size<=8;size++) yield* subsets(deck,size);
}
/** Cross-deck groups as candidate inputs; this does not assert availability in hand or legal order. */
export function* groupMatchups(ours,rival){
  const left=[...deckGroups(ours)],right=[...deckGroups(rival)];
  for(const a of left) for(const b of right) yield [a,b];
}
