import test from "node:test";
import assert from "node:assert/strict";
import {findGrid} from "../grid-detector.mjs";
import {BoardCalibration} from "../board-calibration.mjs";
test("synthetic checkerboards with noise and occupied squares",()=>{
let state=42;const rnd=()=>{state=(Math.imul(state,1664525)+1013904223)>>>0;return state/4294967296};
for(let i=0;i<120;i++){
 const width=96,height=180,data=new Uint8ClampedArray(width*height*4);
 const size=48+8*Math.floor(rnd()*7), x=Math.floor(rnd()*(width-size+1)),y=Math.floor(rnd()*(height-size+1));
 const dark=30+Math.floor(rnd()*90),light=dark+40+Math.floor(rnd()*60), tile=size/8;
 const pieces=Array.from({length:64},()=>rnd()<.52?(rnd()<.5?15:245):null);
 for(let py=0;py<height;py++)for(let px=0;px<width;px++){
 let v=18+Math.floor(rnd()*12);if(px>=x&&px<x+size&&py>=y&&py<y+size){const r=Math.floor((py-y)/tile),c=Math.floor((px-x)/tile);v=(r+c)%2?dark:light;const dx=(px-x)/tile-c-.5,dy=(py-y)/tile-r-.5;if(pieces[r*8+c]!=null&&dx*dx+dy*dy<.115)v=pieces[r*8+c];v+=Math.floor(rnd()*9)-4;}
 const p=4*(py*width+px);data[p]=data[p+1]=data[p+2]=v;data[p+3]=255;}
 const out=findGrid({width,height,data});assert.ok(out&&Math.abs(out.x-x)<=2&&Math.abs(out.y-y)<=2&&Math.abs(out.w-size)<=3,"fixture "+i);
}
for(let i=0;i<20;i++){const width=96,height=180,data=new Uint8ClampedArray(width*height*4);for(let p=0;p<data.length;p+=4){const v=i<10?32:Math.floor(rnd()*256);data[p]=data[p+1]=data[p+2]=v;data[p+3]=255;}assert.equal(findGrid({width,height,data}),null,"negative "+i);}
});
test("independent geometry is used only as a crop for validated neural recognition",async()=>{
 const bitmap={width:400,height:900};
 const placement="rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR";
 let cropped=0;
 const r=await new BoardCalibration().read(bitmap,async im=>{
 if(im===bitmap)return null;
 cropped++;
 const box=im.region;
 return {placement,plausible:true,reliable:true,meanConfidence:.98,minConfidence:.9,corners:{x0:40-box.x,y0:350-box.y,x1:360-box.x,y1:670-box.y}};
 },async(_,region)=>({width:region.w,height:region.h,region,close(){}}),false,()=>({x0:40,y0:350,x1:360,y1:670}));
 assert.equal(r.source,"independent-grid");assert.equal(r.result.placement,placement);assert.equal(cropped,1);
});
test("a geometry candidate alone is never accepted as a chess position",async()=>{
 const r=await new BoardCalibration().read({width:400,height:900},async()=>null,async(_,region)=>({...region,close(){}}),false,()=>({x0:40,y0:350,x1:360,y1:670}));
 assert.equal(r.result,null);
});