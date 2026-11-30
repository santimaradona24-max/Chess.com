// Geometry-only detector. Works on pixels already available through the normal capture API.
export function findGrid({width:w,height:h,data:d}) {
  if (!d || d.length!==w*h*4 || Math.min(w,h)<32 || Math.max(w,h)>384) return null;
  const l=new Float32Array(w*h);for(let i=0;i<l.length;i++)l[i]=(77*d[i*4]+150*d[i*4+1]+29*d[i*4+2])/256;
  const dx=new Float64Array(w),dy=new Float64Array(h);
  for(let y=0;y<h;y++)for(let x=0;x<w;x++){const v=l[y*w+x];if(x)dx[x]+=Math.abs(v-l[y*w+x-1]);if(y)dy[y]+=Math.abs(v-l[(y-1)*w+x]);}
  function axisCandidates(proj,s){
    const out=[];for(let start=0;start+s<=proj.length;start++){
      let sum=0,min=Infinity;for(let k=1;k<8;k++){const v=proj[Math.round(start+s*k/8)];sum+=v;min=Math.min(min,v);}
      out.push({start,rank:sum/7+min*1.5});
    }out.sort((a,b)=>b.rank-a.rank);return out.slice(0,5);
  }
  function score(x,y,s){
    let a=[],b=[];
    for(let r=0;r<8;r++)for(let c=0;c<8;c++)for(const oy of [.08,.92])for(const ox of [.08,.92]){
      const px=Math.floor(x+(c+ox)*s/8),py=Math.floor(y+(r+oy)*s/8);
      ((r+c)&1?b:a).push(l[py*w+px]);
    }
    a.sort((u,v)=>u-v);b.sort((u,v)=>u-v);
    const am=a[a.length>>1],bm=b[b.length>>1],contrast=Math.abs(am-bm);if(contrast<15)return 0;
    let err=0;for(let i=0;i<a.length;i++)err+=Math.min(contrast,Math.abs(a[i]-am))+Math.min(contrast,Math.abs(b[i]-bm));
    const relative=err/(a.length*2*contrast);return contrast/(contrast+12)*(1-relative*1.8);
  }
  const short=Math.min(w,h);let best=null;
  for(let s=Math.max(32,Math.floor(short*.40));s<=short;s++){
    const xs=axisCandidates(dx,s),ys=axisCandidates(dy,s);
    for(const x of xs)for(const y of ys){const q=score(x.start,y.start,s);if(!best||q>best.score)best={x:x.start,y:y.start,w:s,h:s,score:q};}
  }
  return best&&best.score>=.57?best:null;
}
export function gridRegion(bitmap) {
  try {
    const scale=Math.min(1,96/Math.min(bitmap.width,bitmap.height),384/Math.max(bitmap.width,bitmap.height));
    const w=Math.max(1,Math.round(bitmap.width*scale)),h=Math.max(1,Math.round(bitmap.height*scale));
    const canvas=typeof OffscreenCanvas==="function"?new OffscreenCanvas(w,h):document.createElement("canvas");
    canvas.width=w;canvas.height=h;
    const ctx=canvas.getContext("2d",{willReadFrequently:true});
    if(!ctx)return null;
    ctx.drawImage(bitmap,0,0,w,h);
    const g=findGrid(ctx.getImageData(0,0,w,h));
    if(!g)return null;
    const sx=bitmap.width/w,sy=bitmap.height/h;
    return {x0:g.x*sx,y0:g.y*sy,x1:(g.x+g.w)*sx,y1:(g.y+g.h)*sy};
  } catch (_) {return null;}
}
