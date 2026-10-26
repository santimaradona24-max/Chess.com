const START_PLACEMENT = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR";

/**
 * Infer which color the viewer is playing from board orientation.
 * Fenshot classifies a screenshot as if White were at the bottom; the
 * pawn-advance direction distinguishes a board flipped for Black.
 * Return null rather than guessing when the pawn signal is weak.
 */
export function inferPlayerColor(rawPlacement, orientation) {
  if (orientation !== "white" && orientation !== "black") return null;
  const rows = String(rawPlacement || "").split("/");
  if (rows.length !== 8) return null;

  const whitePawnRanks = [];
  const blackPawnRanks = [];
  rows.forEach((row, index) => {
    const rank = 8 - index;
    for (const piece of row) {
      if (piece === "P") whitePawnRanks.push(rank);
      else if (piece === "p") blackPawnRanks.push(rank);
    }
  });

  if (whitePawnRanks.length < 2 || blackPawnRanks.length < 2) return null;
  const mean = (values) => values.reduce((sum, value) => sum + value, 0) / values.length;
  const pawnSeparation = mean(blackPawnRanks) - mean(whitePawnRanks);
  if (Math.abs(pawnSeparation) < 0.75) return null;

  if (orientation === "white" && pawnSeparation > 0) return "w";
  if (orientation === "black" && pawnSeparation < 0) return "b";
  return null;
}

/**
 * The initial position always has White to move, regardless of which
 * color the user is playing. Only use a manual selection for a mid-game
 * baseline where turn cannot be recovered from the piece placement alone.
 */
export function resolveInitialTurn(placement, requestedTurn) {
  if (placement === START_PLACEMENT) return "w";
  return requestedTurn === "b" ? "b" : "w";
}
