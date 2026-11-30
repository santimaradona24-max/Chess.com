import { chromium } from "playwright";
import { readFile } from "node:fs/promises";
import { resolve, extname } from "node:path";
import assert from "node:assert/strict";
import { flipPlacement180 } from "./board-orientation.mjs";
const root=resolve("../app/src/main/assets");
const browser=await chromium.launch({headless:true,args:["--no-sandbox"]});
const manifest=JSON.parse(await readFile(".visual-fixtures/testset-manifest.json","utf8"));
const cases=["chesscom-italian-white.png","lichess-italian-black.png","lichess-queens-only-board-marble.png","whole-screen-two-boards.png"];
try{
  for(const file of cases){
    const page=await browser.newPage();
    await page.addInitScript(()=>{
      window.results=[];
      window.NativeBridge={onScan:s=>window.results.push(JSON.parse(s)),onScanFinished:id=>{window.finished=id},onRecognizerLog:()=>{}};
    });
    await page.route("https://appassets.androidplatform.net/assets/**",async route=>{
      const path=resolve(root,new URL(route.request().url()).pathname.slice("/assets/".length));
      if(!path.startsWith(root+"/"))return route.abort();
      const mime={".html":"text/html",".js":"text/javascript",".mjs":"text/javascript",".wasm":"application/wasm",".onnx":"application/octet-stream"}[extname(path)]||"application/octet-stream";
      await route.fulfill({status:200,body:await readFile(path),contentType:mime,headers:{"Cross-Origin-Opener-Policy":"same-origin","Cross-Origin-Embedder-Policy":"require-corp","Cross-Origin-Resource-Policy":"same-origin"}});
    });
    await page.goto("https://appassets.androidplatform.net/assets/recognizer.html");
    await page.waitForFunction(()=>!!window.ChessVision);
    const data="data:image/png;base64,"+(await readFile(".visual-fixtures/"+file)).toString("base64");
    await page.evaluate(async data=>{await window.ChessVision.scan(data,1);await window.ChessVision.scan(data,2);await window.ChessVision.scan(data,3)},data);
    const events=await page.evaluate(()=>window.results);
    const expected=manifest[file].fen;
    const raw=events.filter(x=>x.rawPlacement).map(x=>x.rawPlacement);
    assert.ok(raw.some(x=>x===expected||flipPlacement180(x)===expected),file+": no exact recognition: "+JSON.stringify(events.slice(-3)));
    assert.ok(events.some(x=>x.corners&&["position","resync-required","stabilizing"].includes(x.state)),file+": no valid board geometry");
    console.log("PASS",file,"expected",expected,"states",events.slice(-3).map(x=>x.state).join(","));
    await page.close();
  }
}finally{await browser.close();}
