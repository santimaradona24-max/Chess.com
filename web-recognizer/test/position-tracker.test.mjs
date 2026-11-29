import test from "node:test";
import assert from "node:assert/strict";
import { Chess } from "chess.js";
import { flipPlacement180 } from "../board-orientation.mjs";
import { PositionTracker, placementOf } from "../position-tracker.mjs";
import { inferPlayerColor, resolveInitialTurn } from "../player-context.mjs";
import { assessBoardScan, hasExactlyOneKingEach } from "../scan-quality.mjs";

const buildFen = (placement, turn) => `${placement} ${turn} KQkq - 0 1`;
const placement = (game) => placementOf(game.fen());
const makeTracker = (turn = "w") => new PositionTracker({ ChessClass: Chess, buildFen, sideToMove: turn });

test("establishes a baseline without inventing a move", () => {
  const game = new Chess();
  const tracker = makeTracker("w");
  const result = tracker.observe(placement(game));
  assert.equal(result.kind, "baseline");
  assert.equal(result.turn, "w");
  assert.equal(result.plies, 0);
});

test("rotates all eight files and ranks when forcing the black-at-bottom view", () => {
  const start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR";
  assert.equal(
    flipPlacement180(start),
    "RNBKQBNR/PPPPPPPP/8/8/8/8/pppppppp/rnbkqbnr"
  );
  assert.throws(() => flipPlacement180("8/8"), /eight ranks/);
});

test("manual orientation changes invalidate the old history until the side to move is confirmed", () => {
  const source = new Chess();
  const tracker = makeTracker("w");
  tracker.observe(placement(source));
  source.move("e4");
  const orientedPlacement = placement(source);
  const pending = tracker.requireTurnConfirmation(orientedPlacement);
  assert.equal(pending.kind, "resync-required");
  assert.equal(tracker.snapshot().fen, null);
  assert.equal(tracker.observe(orientedPlacement).kind, "resync-required");
  const rebased = tracker.setTurn("b");
  assert.equal(rebased.kind, "rebased");
  assert.equal(rebased.turn, "b");
  assert.equal(placementOf(rebased.fen), orientedPlacement);
});

test("reconciles one legal move and updates side to move", () => {
  const source = new Chess();
  const tracker = makeTracker("w");
  tracker.observe(placement(source));
  source.move("e4");
  const result = tracker.observe(placement(source));
  assert.equal(result.kind, "move");
  assert.equal(result.move, "e4");
  assert.equal(result.turn, "b");
});

test("recovers a missed two-ply frame without losing turn state", () => {
  const source = new Chess();
  const tracker = makeTracker("w");
  tracker.observe(placement(source));
  source.move("e4");
  source.move("e5");
  const result = tracker.observe(placement(source));
  assert.equal(result.kind, "move");
  assert.equal(result.plies, 2);
  assert.equal(result.move, "e4 e5");
  assert.equal(result.turn, "w");
});

test("requires explicit side confirmation after an unreconciled position", () => {
  const tracker = makeTracker("w");
  const source = new Chess();
  tracker.observe(placement(source));
  source.move("e4");
  source.move("e5");
  source.move("Nf3");
  source.move("Nc6");
  source.move("Bb5");
  const result = tracker.observe(placement(source));
  // The observed position is too many plies away to be silently trusted.
  assert.equal(result.kind, "resync-required");
  assert.equal(tracker.snapshot().fen, null);
  const rebased = tracker.setTurn("b");
  assert.equal(rebased.kind, "rebased");
  assert.equal(rebased.turn, "b");
  assert.equal(placementOf(rebased.fen), placement(source));
});

test("reconciles castling as a single legal transition", () => {
  const source = new Chess();
  const tracker = makeTracker("w");
  tracker.observe(placement(source));
  for (const san of ["e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6"]) {
    source.move(san);
    assert.equal(tracker.observe(placement(source)).kind, "move", `failed to track ${san}`);
  }
  source.move("O-O");
  const result = tracker.observe(placement(source));
  assert.equal(result.kind, "move");
  assert.equal(result.move, "O-O");
});

test("preserves en-passant state when all intervening moves are observed", () => {
  const source = new Chess();
  const tracker = makeTracker("w");
  tracker.observe(placement(source));
  for (const san of ["e4", "a6", "e5", "d5"]) {
    source.move(san);
    assert.equal(tracker.observe(placement(source)).kind, "move", `failed to track ${san}`);
  }
  source.move("exd6");
  const result = tracker.observe(placement(source));
  assert.equal(result.kind, "move");
  assert.equal(result.move, "exd6");
});

test("recognizes promotion without guessing the promoted piece", () => {
  const buildFenWithoutCastling = (position, turn) => `${position} ${turn} - - 0 1`;
  const tracker = new PositionTracker({
    ChessClass: Chess,
    buildFen: buildFenWithoutCastling,
    sideToMove: "w",
  });
  const source = new Chess("7k/P7/8/8/8/8/8/7K w - - 0 1");
  tracker.observe(placement(source));
  source.move({ from: "a7", to: "a8", promotion: "q" });
  const result = tracker.observe(placement(source));
  assert.equal(result.kind, "move");
  assert.match(result.move, /a8=Q/);
});


test("repeated identical board observations do not fabricate another move", () => {
  const source = new Chess();
  const tracker = makeTracker("w");
  const first = tracker.observe(placement(source));
  const second = tracker.observe(placement(source));
  const third = tracker.observe(placement(source));
  assert.equal(first.kind, "baseline");
  assert.equal(second.kind, "same");
  assert.equal(third.kind, "same");
  assert.equal(second.fen, first.fen);
  assert.equal(third.turn, "w");
});

test("manual side-to-move confirmation rebases the observed board and keeps tracking legal moves", () => {
  const source = new Chess();
  const tracker = makeTracker("w");
  tracker.observe(placement(source));
  const rebased = tracker.setTurn("b");
  assert.equal(rebased.kind, "rebased");
  assert.equal(rebased.turn, "b");

  const blackToMove = new Chess(rebased.fen);
  blackToMove.move("e5");
  const result = tracker.observe(placement(blackToMove));
  assert.equal(result.kind, "move");
  assert.equal(result.move, "e5");
  assert.equal(result.turn, "w");
});

test("a placement missing kings is rejected and never exposes a trusted FEN", () => {
  const tracker = makeTracker("w");
  const result = tracker.observe("8/8/8/8/8/8/8/8");
  assert.equal(result.kind, "invalid-position");
  assert.equal(tracker.snapshot().fen, null);
  assert.equal(tracker.observe("8/8/8/8/8/8/8/8").kind, "resync-required");
});


test("infers White when the board is oriented White-at-bottom", () => {
  const start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR";
  assert.equal(inferPlayerColor(start, "white"), "w");
});

test("infers Black from a 180-degree Black-at-bottom board", () => {
  const start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR";
  const blackView = start.split("/").reverse().map((rank) => rank.split("").reverse().join("")).join("/");
  assert.equal(inferPlayerColor(blackView, "black"), "b");
});

test("does not guess player color when the pawn-orientation signal is weak", () => {
  assert.equal(inferPlayerColor("8/8/8/8/8/8/4P3/4K2k", "white"), null);
  assert.equal(inferPlayerColor("not-a-placement", "black"), null);
});

test("a new game always starts with White to move, even for a Black player", () => {
  const start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR";
  assert.equal(resolveInitialTurn(start, "b"), "w");
  assert.equal(resolveInitialTurn(start, "w"), "w");
  assert.equal(resolveInitialTurn("8/8/8/8/8/8/4P3/4K2k", "b"), "b");
});


const START_PLACEMENT = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR";

test("accepts a high-confidence scan using the documented Fenshot result fields", () => {
  const result = {
    placement: START_PLACEMENT,
    reliable: true,
    minConfidence: 0.82,
    meanConfidence: 0.94,
    corners: { topLeft: { x: 0, y: 0 } },
  };
  assert.equal(Object.hasOwn(result, "plausible"), false);
  assert.equal(hasExactlyOneKingEach(result.placement), true);
  assert.deepEqual(assessBoardScan(result), {
    accepted: true,
    mode: "strict",
    requiredStableReads: 2,
  });
});

test("uses three identical readings for medium-confidence scans", () => {
  const result = {
    placement: START_PLACEMENT,
    plausible: true,
    reliable: false,
    minConfidence: 0.64,
    meanConfidence: 0.84,
  };
  assert.deepEqual(assessBoardScan(result), {
    accepted: true,
    mode: "consensus",
    requiredStableReads: 3,
  });
});

test("rejects very low confidence, impossible king counts, and explicit implausibility", () => {
  assert.equal(assessBoardScan({
    placement: START_PLACEMENT,
    plausible: true,
    reliable: false,
    minConfidence: 0.49,
  }).accepted, false);
  assert.equal(assessBoardScan({
    placement: "8/8/8/8/8/8/8/8",
    plausible: true,
    reliable: true,
    minConfidence: 0.99,
  }).accepted, false);
  assert.equal(assessBoardScan({
    placement: START_PLACEMENT,
    plausible: false,
    reliable: true,
    minConfidence: 0.99,
  }).accepted, false);
  assert.equal(assessBoardScan(null).accepted, false);
});

test("static-frame single-ply validation is nonmutating and rejects illegal or multiple plies", () => {
  const game = new Chess();
  const tracker = makeTracker("w");
  assert.equal(tracker.canConfirmSinglePly(placement(game)), false);
  tracker.observe(placement(game));
  const original = tracker.snapshot().fen;
  game.move("e4");
  const afterOne = placement(game);
  assert.equal(tracker.canConfirmSinglePly(afterOne), true);
  assert.equal(tracker.snapshot().fen, original);
  game.move("e5");
  assert.equal(tracker.canConfirmSinglePly(placement(game)), false);
  assert.equal(tracker.canConfirmSinglePly("8/8/8/8/8/8/8/8"), false);
  assert.equal(tracker.observe(afterOne).plies, 1);
  assert.equal(tracker.canConfirmSinglePly(afterOne), false);
  tracker.requireTurnConfirmation(afterOne);
  assert.equal(tracker.canConfirmSinglePly(placement(game)), false);
});

test("recovers from a transient unrecognized position without losing the promotion history", () => {
  for (const piece of ["q", "r", "b", "n"]) {
    const source = new Chess("7k/1P6/8/8/8/8/8/7K w - - 0 1");
    const tracker = new PositionTracker({ ChessClass: Chess, buildFen: (p,t) => `${p} ${t} - - 0 1`, sideToMove: "w" });
    tracker.observe(placement(source));
    const transient = "1P5k/8/8/8/8/8/8/7K";
    assert.equal(assessBoardScan({placement:transient, plausible:true, reliable:true, minConfidence:0.99}).reason,"promotion-pending");
    assert.equal(tracker.observe(transient).kind, "resync-required");
    assert.equal(tracker.snapshot().fen, null);
    source.move({from:"b7",to:"b8",promotion:piece});
    assert.equal(tracker.canConfirmSinglePly(placement(source)),true);
    const result = tracker.observe(placement(source));
    assert.equal(result.kind,"move");
    assert.equal(result.fen,source.fen());
    assert.equal(result.turn,"b");
  }
});

test("explicit orientation reset never restores the previous orientation history", () => {
  const source = new Chess();
  const tracker = makeTracker("w");
  tracker.observe(placement(source));
  tracker.requireTurnConfirmation(placement(source));
  source.move("e4");
  assert.equal(tracker.canConfirmSinglePly(placement(source)),false);
  assert.equal(tracker.observe(placement(source)).kind,"resync-required");
});
