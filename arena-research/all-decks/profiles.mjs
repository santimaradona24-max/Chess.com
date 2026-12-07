// One dossier per catalog form. Never copy a base, historical, or mode-specific value into another form.
export function profiles(catalog,rulesDoc,refs){
  return catalog.map(c=>{
    const exact=rulesDoc.rules.filter(r=>r.key===c.key&&r.role===c.form);
    const ruleRefs=exact.map(r=>({field:r.field,mode:r.mode,epoch:r.epoch,condition:r.condition,
      refs:r.sources.map(id=>{if(!rulesDoc.sources[id])throw new Error("unknown official source "+id);
        return rulesDoc.sources[id];})}));
    const our=refs.filter(r=>r.ours===c.id).map(r=>r.id);
    const enemy=refs.filter(r=>r.rival===c.id).map(r=>r.id);
    return {id:c.id,identitySource:c.source,identityLinks:c.linkedSources,
      exactFormRuleRefs:ruleRefs,examplesAsOurs:our,examplesAsRival:enemy,
      usageCertified:false,counterCertified:false,placementCertified:false};
  });
}
