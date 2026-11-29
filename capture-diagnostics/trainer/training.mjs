import {Chess} from "chess.js";
const game=new Chess(),el=id=>document.getElementById(id);
const symbols={p:"♟",r:"♜",n:"♞",b:"♝",q:"♛",k:"♚"};
let selected=null,hint=null,id=0,pending=null,autoReply=false;
const status=()=>game.isCheckmate()?"Jaque mate":game.isDraw()?"Tablas":(game.turn()==="w"?"Blancas":"Negras")+" al turno"+(game.isCheck()?" · Jaque":"");
function render(){
 el("status").textContent=status();
 const board=el("board");board.replaceChildren();
 const targets=selected?game.moves({square:selected,verbose:true}).map(m=>m.to):[];
 for(let r=8;r>=1;r--)for(let f=0;f<8;f++){
  const s="abcdefgh"[f]+r,p=game.get(s),b=document.createElement("button");
  b.className=((8-r+f)%2?"dark":"light")+(p?.color==="w"?" whitePiece":"")+(s===selected?" selected":"")+(hint?.from===s?" hint":"")+(hint?.to===s?" target":"")+(targets.includes(s)?" legal":"");
  b.textContent=p?symbols[p.type]:"";b.setAttribute("aria-label",s);b.onclick=()=>click(s);board.append(b);
 }
 el("apply").disabled=!hint||game.isGameOver()||!!pending;
 el("undo").disabled=!game.history().length;
}
function analyze(){
 selected=null;hint=null;pending=null;el("promotion").style.display="none";render();id++;
 if(game.isGameOver()){window.Trainer.cancel(id);el("analysis").textContent=status();return}
 el("analysis").textContent="Calculando…";
 window.Trainer.analyze(id,game.fen());
}
function move(m,manual=false){
 try{game.move(m);autoReply=manual&&el("auto").checked&&!game.isGameOver();analyze()}catch{el("analysis").textContent="Movimiento ilegal";render()}
}
function click(s){
 if(game.isGameOver()||pending)return;
 const p=game.get(s);
 if(p?.color===game.turn()){selected=selected===s?null:s;render();return}
 if(!selected)return;
 const options=game.moves({square:selected,verbose:true}).filter(m=>m.to===s);
 if(!options.length){selected=null;render();return}
 if(options.length===1){move({from:selected,to:s,promotion:options[0].promotion},true);return}
 pending=options;const box=el("promotion");box.replaceChildren();box.style.display="flex";
 for(const m of options){const b=document.createElement("button");b.textContent=symbols[m.promotion];b.onclick=()=>move({from:m.from,to:m.to,promotion:m.promotion},true);box.append(b)}
 const cancel=document.createElement("button");cancel.textContent="Cancelar";cancel.onclick=()=>{pending=null;box.style.display="none";render()};box.append(cancel);render();
}
window.engineResult=(req,result)=>{
 if(req!==id||game.isGameOver())return;
 if(result.error){el("analysis").textContent="Error de motor: "+result.error;return}
 const u=result.move||"",m=game.moves({verbose:true}).find(m=>m.from+m.to+(m.promotion||"")===u);
 if(!m){el("analysis").textContent="El motor no devolvió una jugada legal.";return}
 hint={from:m.from,to:m.to,promotion:m.promotion};el("analysis").textContent="Sugerencia: "+m.san+" ("+m.from+" → "+m.to+")\nEvaluación al turno: "+result.evaluation+" · Profundidad "+result.depth;render();
 if(autoReply&&el("auto").checked){autoReply=false;move(hint)}
};
el("apply").onclick=()=>{if(hint)move(hint)};
el("undo").onclick=()=>{game.undo();autoReply=false;analyze()};
el("reset").onclick=()=>{game.reset();autoReply=false;analyze()};
analyze();
