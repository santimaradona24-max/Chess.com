import { assessBoardScan } from "./scan-quality.mjs";

// All returned rectangles use original screenshot coordinates, not dp or percentages.
export function normalizeCorners(result, width, height, crop={x:0,y:0,w:width,h:height}) {
  const c=result?.corners;
  if(!c || ![c.x0,c.y0,c.x1,c.y1].every(Number.isFinite)) return null;
  const fw=result.frame?.width || crop.w, fh=result.frame?.height || crop.h;
  if(!(fw>0&&fh>0&&c.x1>c.x0&&c.y1>c.y0)) return null;
  const x0=crop.x+c.x0*crop.w/fw, y0=crop.y+c.y0*crop.h/fh;
  const x1=crop.x+c.x1*crop.w/fw, y1=crop.y+c.y1*crop.h/fh;
  if(x0< -2||y0< -2||x1>width+2||y1>height+2)return null;
  const ratio=(x1-x0)/(y1-y0);
  if(ratio<0.78||ratio>1.28||Math.min(x1-x0,y1-y0)<64)return null;
  return {x0,y0,x1,y1};
}
export function paddedCrop(c,w,h,pad=0.12) {
  if(!c)return null;
  const d=Math.max(c.x1-c.x0,c.y1-c.y0)*pad;
  const x=Math.max(0,Math.floor(c.x0-d)), y=Math.max(0,Math.floor(c.y0-d));
  const x1=Math.min(w,Math.ceil(c.x1+d)), y1=Math.min(h,Math.ceil(c.y1+d));
  return {x,y,w:x1-x,h:y1-y};
}
export function searchRegions(w,h) {
  const short=Math.min(w,h), long=Math.max(w,h);
  if(short<120)return [];
  // Overlapping windows include boards at either edge and the center; no assumption
  // about the host app, clock, game mode, or absolute screen coordinates.
  const extent=Math.min(long,Math.round(short*1.35));
  if(extent>=long*0.98)return [];
  const offsets=[0.5,0,1,0.25,0.75];
  return offsets.map(f=>{
    const at=Math.round((long-extent)*f);
    return h>=w?{x:0,y:at,w,h:extent}:{x:at,y:0,w:extent,h};
  }).filter((r,i,a)=>a.findIndex(q=>q.x===r.x&&q.y===r.y)===i);
}
const sameRegion=(a,b)=>a&&b&&Math.abs(a.x0-b.x0)+Math.abs(a.y0-b.y0)+Math.abs(a.x1-b.x1)+Math.abs(a.y1-b.y1)<Math.max(a.x1-a.x0,a.y1-a.y0)*0.18;
const quality=r=>assessBoardScan(r);
export class BoardCalibration {
  constructor(){this.lock=null;this.cursor=0;this.misses=0;this.width=0;this.height=0;this.frames=0;}
  async read(bitmap, recognize, makeCrop, needsConfirmation=false) {
    const w=bitmap.width,h=bitmap.height;
    if(w!==this.width||h!==this.height){this.lock=null;this.cursor=0;this.misses=0;this.width=w;this.height=h;}
    let best=null, source=null, corroborated=false, attempted=0;
    this.frames++;
    const readings=[];
    const visit=async(region,label)=>{
      let input=bitmap;
      try {
        if(region) input=await makeCrop(bitmap,region);
        attempted++;
        const r=await recognize(input);
        if(!r)return;
        const corners=normalizeCorners(r,w,h,region||undefined);
        const candidate={...r,corners,frame:{width:w,height:h}};
        if(!corners)return;
        readings.push({candidate,label});
        const rank=x=>quality(x).accepted?2+(x.reliable?1:0)+(Number(x.meanConfidence)||0):Number(x.meanConfidence)||0;
        if(!best||rank(candidate)>rank(best)){best=candidate;source=label;}
      } finally {if(input!==bitmap)input.close?.();}
    };
    const started=Date.now();
    const allowed=()=>Date.now()-started<6500;
    // First examine the last validated board region. A full-frame pass automatically
    // replaces it after a layout change or failed crop; it is never a permanent ROI.
    if(this.lock)await visit(paddedCrop(this.lock,w,h),"cached-region");
    if(!quality(best).accepted || needsConfirmation || this.frames%12===0) {
      if(allowed())await visit(null,"full-frame");
    }
    if(best&&quality(best).accepted&&needsConfirmation&&!corroborated&&allowed()) {
      const crop=paddedCrop(best.corners,w,h,0.19);
      if(crop&&(crop.w<w*0.96||crop.h<h*0.96))await visit(crop,"geometry-confirmation");
    }
    if(!quality(best).accepted){
      const regions=searchRegions(w,h);
      for(let n=0;n<regions.length&&allowed();n++){
        await visit(regions[this.cursor++%regions.length],"adaptive-window");
        if(quality(best).accepted)break;
      }
    }
    if(quality(best).accepted){
      const agree=readings.filter(({candidate})=>quality(candidate).accepted&&candidate.placement===best.placement&&sameRegion(candidate.corners,best.corners));
      const conflict=readings.some(({candidate})=>quality(candidate).accepted&&sameRegion(candidate.corners,best.corners)&&candidate.placement!==best.placement&&candidate.meanConfidence>=best.meanConfidence-0.03);
      corroborated=agree.length>=2&&!conflict;
      if(conflict){best={...best,reliable:false};}
      this.lock=best.corners;this.misses=0;
    }
    else if(++this.misses>=2){this.lock=null;}
    return {result:best,corroborated,attempted,source,misses:this.misses};
  }
}
