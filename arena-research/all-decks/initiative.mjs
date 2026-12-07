// This ranks externally scored offline rollouts, not live actions or card effects.
export function rankFromRollouts(actions, scenarioWeights, maxRelativeLoss) {
  const weights = Object.entries(scenarioWeights);
  const ids = new Set(actions.map(a=>a.id));
  if (!weights.length || weights.some(([,w])=>!Number.isFinite(w)||w<=0)
      || !Number.isFinite(maxRelativeLoss)||maxRelativeLoss<0
      || ids.size!==actions.length || actions.filter(a=>a.kind==="wait").length!==1)
    throw new Error("invalid paired rollout batch");
  const scores = a => weights.every(([k])=>Number.isFinite(a.results?.[k]));
  const wait = actions.find(a=>a.kind==="wait");
  if (!scores(wait)) return {choice:null, reason:"missing-baseline", ranked:[]};
  const totalWeight=weights.reduce((s,[,w])=>s+w,0);
  const ranked = actions.filter(a=>scores(a)&&(a.kind==="wait"||a.legalInSimulation===true))
    .map(a=>{
      const gain=weights.map(([k,w])=>[a.results[k]-wait.results[k],w]);
      return {id:a.id,kind:a.kind,meanGain:gain.reduce((s,[g,w])=>s+g*w,0)/totalWeight,
        worstGain:Math.min(...gain.map(([g])=>g))};
    }).filter(x=>x.kind==="wait"||(x.meanGain>0&&x.worstGain>=-maxRelativeLoss));
  ranked.sort((a,b)=>b.meanGain-a.meanGain||b.worstGain-a.worstGain||a.id.localeCompare(b.id,"en"));
  return {choice:ranked[0].id,reason:ranked[0].kind==="wait"?"no-positive-qualified-alternative":"positive-qualified-alternative",ranked};
}
