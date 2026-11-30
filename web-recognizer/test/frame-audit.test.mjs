import test from "node:test";
import assert from "node:assert/strict";
import {inspectRgba,stageForState} from "../frame-audit.mjs";
const rgba=values=>new Uint8ClampedArray(values.flatMap(c=>[c,c,c,255]));
test("dark, white, uniform and varied frames are distinguished",()=>{
  assert.equal(inspectRgba(rgba([0,0,0,0])).kind,"dark");
  assert.equal(inspectRgba(rgba([255,255,255,255])).kind,"bright");
  assert.equal(inspectRgba(rgba([82,82,82,82])).kind,"uniform");
  assert.equal(inspectRgba(rgba([0,250,120,30])).kind,"varied");
});
test("empty, malformed and transparent inputs",()=>{
  assert.equal(inspectRgba([]).kind,"unavailable");
  assert.equal(inspectRgba([1,2,3]).kind,"unavailable");
  assert.equal(inspectRgba(new Uint8ClampedArray([0,0,0,0])).kind,"transparent");
});
test("metrics use luminance and expose no pixel samples",()=>{
  const r=inspectRgba(rgba([0,255]));
  assert.equal(r.meanLuma,127.5);assert.equal(r.darkFraction,0.5);
  assert.equal(r.lumaDeviation,127.5);assert.equal(r.lumaRange,255);
  assert.equal(r.pixels,undefined);
});
test("separates capture, geometry, recognition, position and runtime stages",()=>{
  for(const [s,stage] of [["capture-content-hidden","capture"],["no-board","geometry"],["uncertain","recognition"],["stabilizing","recognition"],["resync-required","position"],["position","position"],["recognizer-recovering","runtime"]])assert.equal(stageForState(s),stage);
});
