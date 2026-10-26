/**
 * Backoff policy for transient ONNX/WebView recognizer failures.
 * Recognition failures are not a reason to terminate the user's capture session.
 */
export function planRecognizerRecovery({
  consecutiveFailures,
  now = Date.now(),
  baseDelayMs = 750,
  maxDelayMs = 12000,
} = {}) {
  const failures = Math.max(1, Math.trunc(Number(consecutiveFailures) || 1));
  const baseCandidate = Number(baseDelayMs);
  const maxCandidate = Number(maxDelayMs);
  const safeBase = Number.isFinite(baseCandidate) && baseCandidate > 0
    ? Math.trunc(baseCandidate)
    : 750;
  const safeMax = Math.max(
    safeBase,
    Number.isFinite(maxCandidate) && maxCandidate > 0 ? Math.trunc(maxCandidate) : 12000
  );
  const resetRecognizer = failures >= 3;
  const exponent = Math.min(16, Math.max(0, failures - 3));
  const delayMs = resetRecognizer
    ? Math.min(safeMax, safeBase * (2 ** exponent))
    : 0;

  return {
    resetRecognizer,
    delayMs,
    retryAt: Math.max(0, Number(now) || 0) + delayMs,
    state: resetRecognizer ? "recognizer-recovering" : "recognizer-error",
  };
}
