// Frame evidence is measured on the user-authorized capture, not on private app data.
// A uniform or dark image alone does not establish that a window is protected.
export function inspectRgba(rgba) {
  if (!rgba || rgba.length < 4 || rgba.length % 4) return { kind: "unavailable", sampleCount: 0 };
  const n = rgba.length / 4;
  let sum=0, square=0, dark=0, transparent=0, light=0, lo=255, hi=0;
  for (let i=0;i<rgba.length;i+=4) {
    const a=rgba[i+3];
    if (a<16) transparent++;
    const y=(77*rgba[i]+150*rgba[i+1]+29*rgba[i+2])/256;
    sum+=y; square+=y*y; lo=Math.min(lo,y); hi=Math.max(hi,y);
    if(y<=8)dark++;
    if(y>=247)light++;
  }
  const mean=sum/n, deviation=Math.sqrt(Math.max(0,square/n-mean*mean));
  const kind=transparent/n>=0.995?"transparent":dark/n>=0.995?"dark":light/n>=0.995?"bright":hi-lo<=3?"uniform":"varied";
  const round=x=>Math.round(x*1000)/1000;
  return {kind,sampleCount:n,meanLuma:round(mean),lumaDeviation:round(deviation),lumaRange:round(hi-lo),darkFraction:round(dark/n),transparentFraction:round(transparent/n)};
}

export function stageForState(state) {
  if (["capture-error","capture-content-hidden","capture-stopped","capture-uniform"].includes(state)) return "capture";
  if (state==="no-board") return "geometry";
  if (["uncertain","stabilizing"].includes(state)) return "recognition";
  if (["resync-required","invalid-position","waiting-player-turn","waiting-player-color","position","turn-updated"].includes(state)) return "position";
  if (String(state).startsWith("recognizer-")) return "runtime";
  return "session";
}

export function inspectBitmap(bitmap) {
  try {
    const scale=Math.min(1,64/Math.max(bitmap.width,bitmap.height));
    const w=Math.max(1,Math.round(bitmap.width*scale)), h=Math.max(1,Math.round(bitmap.height*scale));
    const canvas=typeof OffscreenCanvas==="function"?new OffscreenCanvas(w,h):document.createElement("canvas");
    canvas.width=w;canvas.height=h;
    const ctx=canvas.getContext("2d",{willReadFrequently:true});
    if(!ctx)return {kind:"unavailable",sampleCount:0};
    ctx.drawImage(bitmap,0,0,w,h);
    return inspectRgba(ctx.getImageData(0,0,w,h).data);
  } catch (_) {return {kind:"unavailable",sampleCount:0};}
}
