import * as ort from "onnxruntime-web";
import { Chess } from "chess.js";
import { createRecognizer, resolveOrientation } from "@scoriiu/fenshot";
import { PositionTracker } from "../position-tracker.mjs";
import { inferPlayerColor, resolveInitialTurn } from "../player-context.mjs";
import { assessBoardScan, hasExactlyOneKingEach } from "../scan-quality.mjs";

const ASSET_BASE = "https://appassets.androidplatform.net/assets/";
const CONFIDENCE_MIN = 0.70;
const CONSENSUS_CONFIDENCE_MIN = 0.55;
let recognizer = null;
let recognizerPromise = null;
let scanRunning = false;
let candidatePlacement = null;
let candidateCount = 0;
let lastStablePlacement = null;
let currentTurn = "w";
let playerColor = null;
let initialPositionHandled = false;
const START_PLACEMENT = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR";
function buildConservativeFen(placement, turn) {
  // A screenshot cannot reveal castling history or the en-passant target.
  // Preserve full castling rights only when the exact initial position is visible;
  // otherwise avoid inventing historical rights from a mid-game piece arrangement.
  const castling = placement === START_PLACEMENT ? "KQkq" : "-";
  return `${placement} ${turn === "b" ? "b" : "w"} ${castling} - 0 1`;
}
const createTracker = (sideToMove) => new PositionTracker({
  ChessClass: Chess,
  buildFen: buildConservativeFen,
  sideToMove,
});
let tracker = createTracker(currentTurn);
let lastStatus = "initializing";
let consecutiveRecognizerErrors = 0;
let recognizerCircuitOpen = false;

function emit(payload) {
  try {
    const json = JSON.stringify({ timestamp: Date.now(), ...payload });
    if (window.NativeBridge && typeof window.NativeBridge.onScan === "function") {
      window.NativeBridge.onScan(json);
    }
  } catch (_) {
    // A reporting failure must not break the recognizer loop.
  }
}

function ensureRecognizer() {
  if (recognizer) return Promise.resolve(recognizer);
  if (recognizerPromise) return recognizerPromise;

  // The threaded SIMD WASM build is served from the appassets origin. The
  // native WebView client adds COOP/COEP headers to enable cross-origin isolation.
  ort.env.wasm.numThreads = 1;
  ort.env.wasm.wasmPaths = {
    mjs: `${ASSET_BASE}ort/ort-wasm-simd-threaded.mjs`,
    wasm: `${ASSET_BASE}ort/ort-wasm-simd-threaded.wasm`,
  };
  recognizerPromise = Promise.resolve().then(() => {
    recognizer = createRecognizer({
      modelUrl: `${ASSET_BASE}models/chess-tiles-v2.onnx`,
      wasmPaths: {
        mjs: `${ASSET_BASE}ort/ort-wasm-simd-threaded.mjs`,
        wasm: `${ASSET_BASE}ort/ort-wasm-simd-threaded.wasm`,
      },
    });
    try { recognizer.warmUp(); } catch (_) { /* first scan can still attempt loading */ }
    return recognizer;
  }).catch((error) => {
    recognizerPromise = null;
    throw error;
  });
  return recognizerPromise;
}

function resetStability() {
  candidatePlacement = null;
  candidateCount = 0;
}

function setTurn(side) {
  currentTurn = resolveInitialTurn(tracker.latestPlacement || "", side);
  const result = tracker.setTurn(currentTurn);
  resetStability();
  lastStablePlacement = tracker.latestPlacement;
  emit({
    state: result.kind === "invalid-position" ? "invalid-position" : "turn-updated",
    details: result.kind === "rebased"
      ? `Turno sincronizado; ${currentTurn === "w" ? "mueven blancas" : "mueven negras"}.`
      : `Turno seleccionado: ${currentTurn === "w" ? "blancas" : "negras"}.`,
    fen: result.fen || null,
    turn: currentTurn,
    playerColor: playerColor || "",
  });
}

async function scan(dataUrl, nativeFrameId) {
  // After repeated runtime/model failures, stop retrying every frame. Native code receives a
  // fatal state and ends the session instead of burning CPU or leaving stale analysis visible.
  if (recognizerCircuitOpen) {
    try { window.NativeBridge?.onScanFinished?.(Number(nativeFrameId) || -1); } catch (_) {}
    return;
  }
  // Native capture is single-flight. If a stale invocation reaches the JS bridge, finish it
  // explicitly so Android does not wait forever for a completion callback.
  if (scanRunning) {
    try { window.NativeBridge?.onScanFinished?.(Number(nativeFrameId) || -1); } catch (_) {}
    return;
  }
  scanRunning = true;
  try {
    const instance = await ensureRecognizer();
    const response = await fetch(dataUrl);
    const blob = await response.blob();
    const bitmap = await createImageBitmap(blob);
    let result;
    try {
      result = await instance.recognize(bitmap);
      consecutiveRecognizerErrors = 0;
    } finally {
      bitmap.close?.();
    }

    if (!result) {
      if (lastStatus !== "no-board") emit({ state: "no-board", details: "No se detecta un tablero completo en la pantalla." });
      lastStatus = "no-board";
      resetStability();
      return;
    }

    // Fenshot 0.1.5 does return `plausible`, even though its README omits it.
    // Keep a structural fallback for versions that only expose documented fields.
    const hasExpectedKings = hasExactlyOneKingEach(result.placement);
    const plausible = typeof result.plausible === "boolean"
      ? result.plausible
      : hasExpectedKings;
    if (!hasExpectedKings || !plausible) {
      lastStatus = "uncertain";
      emit({
        state: "uncertain",
        details: "No se reconoció exactamente un rey blanco y uno negro; se espera otra lectura.",
        meanConfidence: result.meanConfidence,
        minConfidence: result.minConfidence,
      });
      resetStability();
      return;
    }

    const orientationResult = resolveOrientation(result.placement);
    const placement = orientationResult.placement;

    // Preserve an already validated position when a single frame is less clear.
    // A changed board must still pass confidence and temporal-consensus checks.
    if (placement === lastStablePlacement && tracker.snapshot().fen) {
      const snapshot = tracker.snapshot();
      resetStability();
      lastStatus = "position";
      emit({
        state: "position",
        details: "La posición validada sigue igual; se mantiene el análisis.",
        fen: snapshot.fen,
        turn: snapshot.turn,
        meanConfidence: result.meanConfidence,
        minConfidence: result.minConfidence,
        orientation: orientationResult.orientation,
        playerColor: playerColor || "",
        corners: result.corners,
      });
      return;
    }

    const scanQuality = assessBoardScan(
      result,
      CONFIDENCE_MIN,
      CONSENSUS_CONFIDENCE_MIN
    );
    if (!scanQuality.accepted) {
      lastStatus = "uncertain";
      emit({
        state: "uncertain",
        details: scanQuality.reason === "kings"
          ? "La posición no contiene exactamente un rey de cada color."
          : `Confianza visual baja (mínima: ${Math.round((result.minConfidence || 0) * 100)}%); se espera una lectura más clara.`,
        meanConfidence: result.meanConfidence,
        minConfidence: result.minConfidence,
      });
      resetStability();
      return;
    }

    // Chess.com normally flips the board so the logged-in player is at the bottom.
    // Infer color only from a structurally plausible scan that meets the confidence
    // policy or will be confirmed by the temporal consensus below.
    if (placement === START_PLACEMENT) {
      if (!initialPositionHandled) {
        const inferredAtNewGame = inferPlayerColor(result.placement, orientationResult.orientation);
        if (inferredAtNewGame !== null) playerColor = inferredAtNewGame;
        currentTurn = resolveInitialTurn(placement, currentTurn);
        tracker = createTracker(currentTurn);
        lastStablePlacement = null;
        initialPositionHandled = true;
      }
    } else {
      initialPositionHandled = false;
    }
    if (playerColor === null) {
      playerColor = inferPlayerColor(result.placement, orientationResult.orientation);
    }

    if (placement === candidatePlacement) candidateCount += 1;
    else {
      candidatePlacement = placement;
      candidateCount = 1;
    }

    if (candidateCount < scanQuality.requiredStableReads) {
      lastStatus = "stabilizing";
      emit({
        state: "stabilizing",
        details: scanQuality.mode === "consensus"
          ? `Lectura con confianza media; confirmando la misma posición (${candidateCount}/${scanQuality.requiredStableReads}) antes de analizar.`
          : "Confirmando la posición con una segunda lectura…",
        meanConfidence: result.meanConfidence,
        minConfidence: result.minConfidence,
        orientation: orientationResult.orientation,
        playerColor: playerColor || "",
      });
      return;
    }

    lastStablePlacement = placement;
    const tracked = tracker.observe(placement);
    lastStatus = tracked.kind === "resync-required" ? "resync-required" : "position";
    emit({
      state: tracked.kind === "resync-required" ? "resync-required" : tracked.kind === "invalid-position" ? "invalid-position" : "position",
      details: tracked.kind === "baseline"
        ? "Tablero reconocido y sincronizado."
        : tracked.kind === "move"
          ? `Movimiento validado: ${tracked.move} (${tracked.plies} ply).`
          : tracked.kind === "resync-required"
            ? "No se pudo validar el cambio con las últimas dos jugadas legales; seleccioná quién mueve."
            : tracked.kind === "invalid-position"
              ? "La posición detectada no es válida. Esperando nueva lectura."
              : "Posición estable.",
      fen: tracked.fen,
      turn: tracked.turn,
      transition: tracked.kind,
      move: tracked.move || "",
      plies: tracked.plies || 0,
      meanConfidence: result.meanConfidence,
      minConfidence: result.minConfidence,
      orientation: orientationResult.orientation,
        playerColor: playerColor || "",
      corners: result.corners,
    });
  } catch (error) {
    consecutiveRecognizerErrors += 1;
    const fatal = consecutiveRecognizerErrors >= 3;
    if (fatal) recognizerCircuitOpen = true;
    lastStatus = fatal ? "recognizer-fatal-error" : "recognizer-error";
    emit({
      state: lastStatus,
      details: fatal
        ? `El reconocedor falló ${consecutiveRecognizerErrors} veces seguidas; la sesión se detendrá para evitar resultados obsoletos: ${String(error?.message || error).slice(0, 180)}`
        : `Falló el reconocimiento (${consecutiveRecognizerErrors}/3): ${String(error?.message || error).slice(0, 220)}`,
      consecutiveErrors: consecutiveRecognizerErrors,
    });
  } finally {
    scanRunning = false;
    try {
      if (window.NativeBridge && typeof window.NativeBridge.onScanFinished === "function") {
        window.NativeBridge.onScanFinished(Number(nativeFrameId) || -1);
      }
    } catch (_) { /* capture loop will time out or report the next native error */ }
  }
}

window.ChessVision = Object.freeze({
  warmUp: async () => {
    try {
      await ensureRecognizer();
      emit({ state: "recognizer-loaded", details: "Puente y clasificador inicializados; el runtime y el modelo se terminan de preparar antes de la primera lectura válida." });
    } catch (error) {
      emit({ state: "recognizer-error", details: String(error?.message || error).slice(0, 220) });
    }
  },
  scan,
  setTurn,
  diagnostics: () => ({
    scanRunning,
    lastStatus,
    candidateCount,
    candidatePlacement,
    lastStablePlacement,
    sideToMove: currentTurn,
    playerColor,
    consecutiveRecognizerErrors,
    recognizerCircuitOpen,
  }),
});

emit({ state: "recognizer-loaded", details: "Puente local de reconocimiento cargado." });
