/**
 * Small, dependency-injected chess position tracker.
 *
 * It never infers a move from piece-count deltas alone. Every accepted
 * transition must be reproducible by the legal move generator from the prior
 * position. When that is not possible (missed frames, new game, board edited),
 * the tracker asks for a side-to-move confirmation rather than inventing one.
 */

const placementOf = (fen) => String(fen || "").trim().split(/\s+/)[0] || "";
const moveSpec = (move) => ({ from: move.from, to: move.to, ...(move.promotion ? { promotion: move.promotion } : {}) });

export class PositionTracker {
  constructor({ ChessClass, buildFen, sideToMove = "w" }) {
    if (typeof ChessClass !== "function") throw new TypeError("ChessClass must be a constructor");
    if (typeof buildFen !== "function") throw new TypeError("buildFen must be a function");
    this.ChessClass = ChessClass;
    this.buildFen = buildFen;
    this.defaultTurn = sideToMove === "b" ? "b" : "w";
    this.game = null;
    this.latestPlacement = null;
    this.awaitingTurnConfirmation = false;
  }

  setTurn(sideToMove) {
    this.defaultTurn = sideToMove === "b" ? "b" : "w";
    if (!this.latestPlacement) {
      this.game = null;
      this.awaitingTurnConfirmation = false;
      return { kind: "turn-set", fen: null, turn: this.defaultTurn };
    }
    try {
      this.game = new this.ChessClass(this.buildFen(this.latestPlacement, this.defaultTurn));
      this.awaitingTurnConfirmation = false;
      return { kind: "rebased", fen: this.game.fen(), turn: this.game.turn() };
    } catch (error) {
      this.game = null;
      this.awaitingTurnConfirmation = true;
      return { kind: "invalid-position", error: String(error?.message || error), turn: this.defaultTurn };
    }
  }

  requireTurnConfirmation(placement) {
    const nextPlacement = String(placement || "").trim();
    if (!nextPlacement) return { kind: "invalid-observation", fen: null };
    this.latestPlacement = nextPlacement;
    this.game = null;
    this.awaitingTurnConfirmation = true;
    return {
      kind: "resync-required",
      fen: null,
      placement: nextPlacement,
      turn: this.defaultTurn,
      reason: "The board orientation changed; side-to-move confirmation is required.",
    };
  }

  snapshot() {
    if (!this.game) return { kind: this.awaitingTurnConfirmation ? "resync-required" : "empty", fen: null };
    return { kind: "same", fen: this.game.fen(), turn: this.game.turn() };
  }

  // A strong single frame may establish a move only when it reproduces exactly
  // one legal ply from the already validated game. This check never mutates it.
  canConfirmSinglePly(placement) {
    if (!this.game || this.awaitingTurnConfirmation || placement === placementOf(this.game.fen())) return false;
    return this.#findOnePly(placement) !== null;
  }

  observe(placement) {
    const nextPlacement = String(placement || "").trim();
    if (!nextPlacement) return { kind: "invalid-observation", fen: null };
    this.latestPlacement = nextPlacement;

    if (this.awaitingTurnConfirmation) {
      return { kind: "resync-required", fen: null, placement: nextPlacement, turn: this.defaultTurn };
    }

    if (!this.game) {
      try {
        this.game = new this.ChessClass(this.buildFen(nextPlacement, this.defaultTurn));
        return { kind: "baseline", fen: this.game.fen(), turn: this.game.turn(), plies: 0 };
      } catch (error) {
        this.game = null;
        this.awaitingTurnConfirmation = true;
        return { kind: "invalid-position", fen: null, placement: nextPlacement, error: String(error?.message || error) };
      }
    }

    const currentPlacement = placementOf(this.game.fen());
    if (nextPlacement === currentPlacement) {
      return { kind: "same", fen: this.game.fen(), turn: this.game.turn(), plies: 0 };
    }

    const oldFen = this.game.fen();
    const onePly = this.#findOnePly(nextPlacement);
    if (onePly) {
      const applied = this.game.move(moveSpec(onePly));
      return { kind: "move", fen: this.game.fen(), turn: this.game.turn(), move: applied.san, plies: 1 };
    }

    // A capture callback can arrive after two quick moves. Try exactly two legal
    // plies before declaring sync lost. Search is bounded to legal chess moves.
    const twoPly = this.#findTwoPly(nextPlacement);
    if (twoPly) {
      const first = this.game.move(moveSpec(twoPly[0]));
      const second = this.game.move(moveSpec(twoPly[1]));
      return { kind: "move", fen: this.game.fen(), turn: this.game.turn(), move: `${first.san} ${second.san}`, plies: 2 };
    }

    // Not a legal 1- or 2-ply transition from the last trusted position.
    // Preserve the newly observed placement but do not guess whose turn it is.
    this.game = null;
    this.awaitingTurnConfirmation = true;
    return {
      kind: "resync-required",
      fen: null,
      placement: nextPlacement,
      priorFen: oldFen,
      turn: this.defaultTurn,
      reason: "The board changed without a validated one- or two-ply legal transition.",
    };
  }

  #findOnePly(targetPlacement) {
    if (!this.game) return null;
    for (const move of this.game.moves({ verbose: true })) {
      try {
        const trial = new this.ChessClass(this.game.fen());
        trial.move(moveSpec(move));
        if (placementOf(trial.fen()) === targetPlacement) return move;
      } catch (_) {
        // An individual candidate can be discarded; the next legal move is tried.
      }
    }
    return null;
  }

  #findTwoPly(targetPlacement) {
    if (!this.game) return null;
    const firstMoves = this.game.moves({ verbose: true });
    for (const first of firstMoves) {
      let afterFirst;
      try {
        afterFirst = new this.ChessClass(this.game.fen());
        afterFirst.move(moveSpec(first));
      } catch (_) {
        continue;
      }
      if (placementOf(afterFirst.fen()) === targetPlacement) return [first];
      for (const second of afterFirst.moves({ verbose: true })) {
        try {
          const afterSecond = new this.ChessClass(afterFirst.fen());
          afterSecond.move(moveSpec(second));
          if (placementOf(afterSecond.fen()) === targetPlacement) return [first, second];
        } catch (_) {
          // Continue through the remaining legal candidates.
        }
      }
    }
    return null;
  }
}

export { placementOf };
