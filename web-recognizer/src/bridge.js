import * as ort from "onnxruntime-web";
import { Chess } from "chess.js";
import { createRecognizer, resolveOrientation } from "@scoriiu/fenshot";
import { PositionTracker } from "../position-tracker.mjs";
import { inferPlayerColor, resolveInitialTurn } from "../player-context.mjs";
import { hasExactlyOneKingEach, isReliableBoardScan } from "../scan-quality.mjs";

const ASSET_BASE = "https://appassets.androidplatform.net/assets/";
const CONFIDENCE_MIN = 0.70;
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

    // Fenshot's public BoardScanResult has no "plausible" property.
    // Validate the fields it actually returns and independently require both kings.
    const hasExpectedKings = hasExactlyOneKingEach(result.placement);
    if (!isReliableBoardScan(result, CONFIDENCE_MIN)) {
      lastStatus = "uncertain";
      emit({
        state: "uncertain",
        details: !hasExpectedKings
          ? "Se detectó un tablero, pero no se reconoció exactamente un rey blanco y uno negro."
          : "Lectura ambigua; se omite el análisis hasta obtener una lectura estable.",
        meanConfidence: result.meanConfidence,
        minConfidence: result.minConfidence,
      });
      resetStability();
      return;
    }

    const orientationResult = resolveOrientation(result.placement);
    const placement = orientationResult.placement;

    // Chess.com normally flips the board so the logged-in player is at the bottom.
    // Infer that color from pawn direction, but keep the result unknown if the signal
    // is weak (few pawns, equal ranks, or an unusual endgame).
    if (playerColor === null) {
      playerColor = inferPlayerColor(result.placement, orientationResult.orientation);
    }

    // The actual first move is always White's. Do not confuse the player's color
    // with the side to move: a Black player still watches White move first.
    if (placement === START_PLACEMENT) {
      if (!initialPositionHandled) {
        // A new game may put the same account on the opposite side; do not
        // carry the last game's color into the next board orientation.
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

    if (placement === candidatePlacement) candidateCount += 1;
    else {
      candidatePlacement = placement;
      candidateCount = 1;
    }

    if (candidateCount < 2) {
      lastStatus = "stabilizing";
      emit({
        state: "stabilizing",
        details: "Confirmando la posición con una segunda lectura…",
        meanConfidence: result.meanConfidence,
        minConfidence: result.minConfidence,
        orientation: orientationResult.orientation,
        playerColor: playerColor || "",
      });
      return;
    }

    if (placement === lastStablePlacement && tracker.snapshot().fen) {
      const snapshot = tracker.snapshot();
      lastStatus = snapshot.kind === "resync-required" ? "resync-required" : "position";
      emit({
        state: snapshot.kind === "resync-required" ? "resync-required" : "position",
        details: snapshot.kind === "resync-required"
          ? "El tablero cambió y requiere confirmar el turno."
          : "Posición estable; esperando cambios.",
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
