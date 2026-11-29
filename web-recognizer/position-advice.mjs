/** Moves and terminal states for the exact tracked game, including its repetition history. */
export function positionAdvice(game) {
  const choices = game.moves({ verbose: true });
  if (!choices.length) return { terminal: game.isCheck() ? "checkmate" : "stalemate", legalMoves: [] };
  if (game.isInsufficientMaterial()) return { terminal: "material", legalMoves: [] };
  if (game.isDrawByFiftyMoves()) return { terminal: "fifty-moves", legalMoves: [] };
  if (game.isThreefoldRepetition()) return { terminal: "repetition", legalMoves: [] };
  return { terminal: null, legalMoves: choices.map(move => move.lan) };
}
