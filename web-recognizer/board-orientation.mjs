/**
 * Rotate a valid 8-rank chess placement by 180 degrees.
 *
 * Piece symbols and colors are preserved; rank order and file order are reversed.
 * This is used only to normalize board geometry, not to infer side-to-move or history.
 */
export function flipPlacement180(placement) {
  const ranks = String(placement || "").trim().split("/");
  if (ranks.length !== 8) {
    throw new RangeError("A chess placement must contain exactly eight ranks");
  }
  return ranks
    .reverse()
    .map((rank) => [...rank].reverse().join(""))
    .join("/");
}

/** Hold an established orientation through pawnless endings. An exact rotated board
 * or a fresh initial position supplies independent evidence of a real flip. */
export function automaticOrientation(raw, previous, placement, estimate, startingPosition) {
  const rotated = flipPlacement180(raw);
  if (raw === startingPosition) return { placement: raw, orientation: "white" };
  if (rotated === startingPosition) return { placement: rotated, orientation: "black" };
  if (!previous) return estimate(raw);
  if (raw === placement) return { placement: raw, orientation: "white" };
  if (rotated === placement) return { placement: rotated, orientation: "black" };
  return previous === "black" ? { placement: rotated, orientation: "black" }
    : { placement: raw, orientation: "white" };
}
