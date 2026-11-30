// A static placement does not encode whose turn it is. Use check legality
// or a subsequent legal transition; never choose a side from the player's color.
export function turnCandidates(ChessClass, buildFen, placement) {
  const candidates=[];
  for(const turn of ["w","b"]){
    try{
      const game=new ChessClass(buildFen(placement,turn));
      const opposite=new ChessClass(buildFen(placement,turn==="w"?"b":"w"));
      if(!opposite.isCheck())candidates.push(turn);
    }catch(_){}
  }
  return candidates;
}
export function calibrateTransition(createTracker, prior, next, turns=["w","b"]) {
  const matches=[];
  for(const turn of turns){
    const trial=createTracker(turn);
    if(trial.observe(prior).kind!=="baseline")continue;
    const tracked=trial.observe(next);
    if(tracked.kind==="move")matches.push({tracker:trial,tracked});
  }
  if(matches.length!==1)return null;
  return matches[0];
}
