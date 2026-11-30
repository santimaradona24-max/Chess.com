import {test} from "node:test";
import assert from "node:assert/strict";
import {assessBoardScan,hasExactlyOneKingEach} from "../scan-quality.mjs";
const start="rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR";
test("missing and malformed geometry never qualifies as a position",()=>{
 for(const p of [null,"","8/8/8/8/8/8/8/8","8/8/8/8/8/8/8/KK5k","9/8/8/8/8/8/8/K6k","8/8/8/8/8/8/8/K5k"])assert.equal(hasExactlyOneKingEach(p),false);
});
test("strict and consensus confidence use different sample counts",()=>{
 assert.equal(assessBoardScan({placement:start,minConfidence:.95,reliable:true}).requiredStableReads,2);
 assert.equal(assessBoardScan({placement:start,minConfidence:.60,reliable:false}).requiredStableReads,3);
 for(const c of [.54,NaN,Infinity,undefined])assert.equal(assessBoardScan({placement:start,minConfidence:c,reliable:true}).accepted,false);
 assert.equal(assessBoardScan({placement:start,minConfidence:.99,reliable:true,plausible:false}).accepted,false);
});
