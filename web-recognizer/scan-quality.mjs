/**
 * Validates the public result contract of @scoriiu/fenshot.
 *
 * Fenshot's documented BoardScanResult contains placement, reliable,
 * minConfidence, meanConfidence, and corners. It does not expose a
 * `plausible` property; relying on one rejects every successful scan.
 */
export function hasExactlyOneKingEach(placement) {
  if (typeof placement !== "string") return false;
  const ranks = placement.split("/");
  if (ranks.length !== 8) return false;

  let whiteKings = 0;
  let blackKings = 0;

  for (const rank of ranks) {
    let files = 0;
    let previousWasDigit = false;

    for (const symbol of rank) {
      if (symbol >= "1" && symbol <= "8") {
        if (previousWasDigit) return false;
        files += Number(symbol);
        previousWasDigit = true;
        continue;
      }

      if (!"prnbqkPRNBQK".includes(symbol)) return false;
      files += 1;
      previousWasDigit = false;
      if (symbol === "K") whiteKings += 1;
      if (symbol === "k") blackKings += 1;
    }

    if (files !== 8) return false;
  }

  return whiteKings === 1 && blackKings === 1;
}

export function isReliableBoardScan(result, minimumConfidence = 0.70) {
  return Boolean(
    result &&
    typeof result.placement === "string" &&
    result.reliable === true &&
    Number.isFinite(result.minConfidence) &&
    result.minConfidence >= minimumConfidence &&
    hasExactlyOneKingEach(result.placement)
  );
}
