/**
 * Structural safeguards and temporal-confidence policy for Fenshot scans.
 * A medium-confidence scan is usable only after three identical consecutive
 * placements; low confidence or a structurally impossible board is rejected.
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

/**
 * Fenshot 0.1.5 includes `plausible`, while its public docs do not list it.
 * Honor it when present; otherwise apply the equivalent king-count check.
 */
export function assessBoardScan(result, strictConfidence = 0.70, consensusConfidence = 0.55) {
  if (!result || typeof result.placement !== "string") {
    return { accepted: false, reason: "missing-placement" };
  }

  const structureValid = hasExactlyOneKingEach(result.placement);
  const plausible = typeof result.plausible === "boolean"
    ? result.plausible
    : structureValid;

  if (!structureValid || !plausible) {
    return { accepted: false, reason: "kings" };
  }
  // A pawn on either back rank cannot be a completed legal position.
  // Promotion dialogs and animation frames can expose exactly this transient state.
  const ranks = result.placement.split("/");
  if (/[pP]/.test(ranks[0]) || /[pP]/.test(ranks[7])) {
    return { accepted: false, reason: "promotion-pending" };
  }
  if (!Number.isFinite(result.minConfidence)) {
    return { accepted: false, reason: "confidence" };
  }

  if (result.reliable === true && result.minConfidence >= strictConfidence) {
    return { accepted: true, mode: "strict", requiredStableReads: 2 };
  }
  if (result.minConfidence >= consensusConfidence) {
    return { accepted: true, mode: "consensus", requiredStableReads: 3 };
  }

  return { accepted: false, reason: "confidence" };
}
