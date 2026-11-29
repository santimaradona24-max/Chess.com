import {test} from "node:test";import assert from "node:assert/strict";import {Chess} from "chess.js";
test("initial legal moves and turn",()=>{const g=new Chess();assert.equal(g.moves().length,20);g.move({from:"e2",to:"e4"});assert.equal(g.turn(),"b");assert.equal(g.undo().san,"e4");assert.equal(g.turn(),"w")});
test("reject illegal move",()=>{const g=new Chess();assert.throws(()=>g.move({from:"e2",to:"e5"}))});
test("promotion options",()=>{const g=new Chess("7k/P7/8/8/8/8/8/7K w - - 0 1");assert.equal(g.moves({square:"a7",verbose:true}).filter(m=>m.promotion).length,4)});
test("checkmate detected",()=>{const g=new Chess();["f3","e5","g4","Qh4#"].forEach(m=>g.move(m));assert.equal(g.isCheckmate(),true)});
