import test from "node:test";
import assert from "node:assert/strict";
import { planRecognizerRecovery } from "../recognizer-recovery.mjs";

test("does not restart the recognizer on the first two transient errors", () => {
  assert.deepEqual(
    planRecognizerRecovery({ consecutiveFailures: 1, now: 1000 }),
    { resetRecognizer: false, delayMs: 0, retryAt: 1000, state: "recognizer-error" }
  );
  assert.equal(planRecognizerRecovery({ consecutiveFailures: 2 }).resetRecognizer, false);
});

test("starts bounded automatic recovery at the third consecutive error", () => {
  assert.deepEqual(
    planRecognizerRecovery({ consecutiveFailures: 3, now: 5000 }),
    { resetRecognizer: true, delayMs: 750, retryAt: 5750, state: "recognizer-recovering" }
  );
});

test("uses exponential backoff and respects its cap", () => {
  assert.equal(planRecognizerRecovery({ consecutiveFailures: 4 }).delayMs, 1500);
  assert.equal(planRecognizerRecovery({ consecutiveFailures: 5 }).delayMs, 3000);
  assert.equal(planRecognizerRecovery({ consecutiveFailures: 8 }).delayMs, 12000);
  assert.equal(planRecognizerRecovery({ consecutiveFailures: 20 }).delayMs, 12000);
});

test("accepts custom timing values without returning negative delays", () => {
  const result = planRecognizerRecovery({
    consecutiveFailures: 3,
    now: 10,
    baseDelayMs: -1,
    maxDelayMs: -2,
  });
  assert.equal(result.delayMs, 750);
  assert.equal(result.retryAt, 760);
});
