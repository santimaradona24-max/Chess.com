import test from "node:test";
import assert from "node:assert/strict";
import { Chess } from "chess.js";
import { BoardCalibration, normalizeCorners, searchRegions } from "../board-calibration.mjs";
import { PositionTracker, placementOf } from "../position-tracker.mjs";
import { turnCandidates, calibrateTransition } from "../midgame-calibration.mjs";
const fen="r1bqk1nr/pppp1ppp/2n5/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R";
const result={placement:fen,minConfidence:0.96,meanConfidence:0.99,reliable:true,plausible:true};
test("maps cropped detector coordinates into original screenshot",()=>{
  assert.deepEqual(normalizeCorners({corners:{x0:10,y0:20,x1:110,y1:120},frame:{width:200,height:200}},400,800,{x:0,y:200,w:400,h:400}),{x0:20,y0:240,x1:220,y1:440});
});
test("adaptive search covers top, middle, and bottom in portrait and left/right in landscape",()=>{
  for(const [w,h] of [[720,1600],[1600,720]]){
    const regions=searchRegions(w,h);
    assert.ok(regions.some(r=>r.x===0&&r.y===0));
    assert.ok(regions.some(r=>r.x+r.w===w&&r.y+r.h===h));
  }
});
test("failed full screenshot recovers from crop and automatically tracks relocated board",async()=>{
  const c=new BoardCalibration();let closed=0;
  const image={width:400,height:900};
  const crop=async(_,r)=>({width:r.w,height:r.h,region:r,close(){closed++}});
  let phase=0;
  const read=async img=>{
    const y=phase?30:350;
    const r=img.region||{x:0,y:0,w:400,h:900};
    if(!img.region && !phase)return null;
    if(y<r.y||y+320>r.y+r.h)return null;
    return {...result,corners:{x0:40-r.x,y0:y-r.y,x1:360-r.x,y1:y+320-r.y}};
  };
  const a=await c.read(image,read,crop,true);
  assert.equal(a.result.placement,fen);
  assert.equal(c.lock.y0,350);
  phase=1;
  const b=await c.read(image,read,crop,true);
  assert.equal(b.result.placement,fen);
  assert.equal(c.lock.y0,30);
  assert.ok(closed>=2);
});
test("empty screenshots never create a trusted calibration",async()=>{
  const c=new BoardCalibration();const a=await c.read({width:400,height:900},async()=>null,async(_,r)=>({...r,close(){}}));
  assert.equal(a.result,null);assert.equal(c.lock,null);
});
const build=(p,t)=>`${p} ${t} - - 0 1`;
const create=t=>new PositionTracker({ChessClass:Chess,buildFen:build,sideToMove:t});
test("midgame turn is ambiguous until a legal move supplies evidence",()=>{
  const g=new Chess(build(fen,"w"));
  const before=placementOf(g.fen());
  assert.deepEqual(turnCandidates(Chess,build,before),["w","b"]);
  g.move("d3");
  const r=calibrateTransition(create,before,placementOf(g.fen()));
  assert.equal(r.tracked.turn,"b");
});
test("midgame turn inferred from check, without guessing player color",()=>{
  assert.deepEqual(turnCandidates(Chess,build,"4k3/8/8/8/8/8/4R3/7K"),["b"]);
});
