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
