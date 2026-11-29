import test from "node:test";
import assert from "node:assert/strict";
import { Chess } from "chess.js";
import { PositionTracker } from "../position-tracker.mjs";
import { automaticOrientation, flipPlacement180 } from "../board-orientation.mjs";
import { positionAdvice } from "../position-advice.mjs";
const start = new Chess().fen().split(" ")[0];
const estimateWhite = raw => ({ placement: raw, orientation: "white" });
test("a pawnless ending stays black-side-up until there is evidence of rotation", () => {
  const position = "8/5k2/8/3R4/8/8/4K3/8";
  assert.equal(automaticOrientation(flipPlacement180(position), "black", null, estimateWhite, start).placement, position);
  assert.equal(automaticOrientation(position, "black", position, estimateWhite, start).orientation, "white");
  assert.equal(automaticOrientation(flipPlacement180(start), "white", position, estimateWhite, start).orientation, "black");
});
test("terminal detection distinguishes mate, stalemate, material and threefold repetition", () => {
  const game = new Chess();
  for (const m of ["f3","e5","g4","Qh4#"]) game.move(m);
  assert.equal(positionAdvice(game).terminal, "checkmate");
  assert.equal(positionAdvice(new Chess("7k/5K2/6Q1/8/8/8/8/8 b - - 0 1")).terminal, "stalemate");
  assert.equal(positionAdvice(new Chess("7k/8/8/8/8/8/8/K7 w - - 0 1")).terminal, "material");
  game.reset();
  for (const m of ["Nf3","Nf6","Ng1","Ng8","Nf3","Nf6","Ng1","Ng8"]) game.move(m);
  assert.equal(positionAdvice(game).terminal,"repetition");
});
test("a same-turn confirmation preserves en-passant and castling history", () => {
  const g = new Chess();
  const t = new PositionTracker({ ChessClass: Chess, buildFen: (p, side) => p + " " + side + " KQkq - 0 1" });
  t.observe(start);
  for (const m of ["e4","a6","e5","d5"]) { g.move(m); t.observe(g.fen().split(" ")[0]); }
  const old = t.snapshot().fen;
  assert.equal(t.setTurn("w").fen, old);
  assert.ok(positionAdvice(t.game).legalMoves.includes("e5d6"));
});
test("the engine whitelist retains all four promotion choices and forbids illegal moves", () => {
  const moves = positionAdvice(new Chess("7k/P7/8/8/8/8/8/7K w - - 0 1")).legalMoves;
  for (const piece of "qrbn") assert.ok(moves.includes("a7a8" + piece));
  assert.ok(!moves.includes("a7a8"));
  assert.ok(!positionAdvice(new Chess()).legalMoves.includes("e2e5"));
});
