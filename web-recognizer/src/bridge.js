// Must be the same module entry Fenshot uses internally; configuring the default
// (JSEP/WebGPU) entry would not set the thread limit for the WASM inference session.
import * as ort from "onnxruntime-web/wasm";
import { Chess } from "chess.js";
import { createRecognizer, resolveOrientation } from "@scoriiu/fenshot";
import { flipPlacement180 } from "../board-orientation.mjs";
import { PositionTracker } from "../position-tracker.mjs";
import { inferPlayerColor, resolveInitialTurn } from "../player-context.mjs";
import { assessBoardScan, hasExactlyOneKingEach } from "../scan-quality.mjs";
import { planRecognizerRecovery } from "../recognizer-recovery.mjs";
import { BoardCalibration } from "../board-calibration.mjs";
import { turnCandidates, calibrateTransition } from "../midgame-calibration.mjs";
import { inspectBitmap, stageForState } from "../frame-audit.mjs";

const ASSET_BASE = "https://appassets.androidplatform.net/assets/";
const CONFIDENCE_MIN = 0.70;
const CONSENSUS_CONFIDENCE_MIN = 0.55;
let recognizer = null;
let recognizerPromise = null;
let scanRunning = false;
let frameMeta = null;
let candidatePlacement = null;
let candidateCount = 0;
let lastStablePlacement = null;
let pendingBaseline = null;
let pendingTurns = [];
let resyncStableCount = 0;
let resyncPlacement = null;
let lockedOrientation = null;
let calibration = new BoardCalibration();
let currentTurn = "w";
let playerColor = null;
let playerColorOverride = null;
let boardOrientationOverride = "auto";
let forceResyncOnNextStableRead = false;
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
let retryNotBefore = 0;
let lastRecoveryNoticeAt = 0;

function effectivePlayerColor() {
  return playerColorOverride || playerColor;
}

function emit(payload) {
  try {
    const json = JSON.stringify({
      timestamp: Date.now(),
      playerColorSelection: playerColorOverride || "auto",
      ...(frameMeta || {}),
      ...(frameMeta ? {scanMs: Date.now()-frameMeta.scanStart} : {}),
      ...payload,
      pipelineStage: payload.pipelineStage || stageForState(payload.state),
    });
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
    const candidate = createRecognizer({
      modelUrl: `${ASSET_BASE}models/chess-tiles-v2.onnx`,
      wasmPaths: {
        mjs: `${ASSET_BASE}ort/ort-wasm-simd-threaded.mjs`,
        wasm: `${ASSET_BASE}ort/ort-wasm-simd-threaded.wasm`,
      },
    });
    // Fenshot 0.1.5 defines warmUp(): void and deliberately swallows warm-up
    // errors. It is a preloader, not an awaitable readiness signal; the first
    // recognize() call is what exposes a model/WASM initialization failure to
    // this recovery path. Keep those failures inside the bounded retry policy.
    candidate.warmUp();
    recognizer = candidate;
    return candidate;
  }).catch((error) => {
    recognizer = null;
    recognizerPromise = null;
    throw error;
  });
  return recognizerPromise;
}

function resetStability() {
  candidatePlacement = null;
  candidateCount = 0;
}

function setPlayerColor(side) {
  playerColorOverride = side === "w" || side === "b" ? side : null;
  if (playerColorOverride === null) {
    // Returning to automatic mode invalidates any earlier/manual inference.
    // Reusing it could silently analyze the opposite side after a color switch.
    playerColor = null;
  }
  emit({
    state: "player-color-updated",
    details: playerColorOverride
      ? `Color del jugador confirmado: ${playerColorOverride === "w" ? "blancas" : "negras"}.`
      : `Color del jugador en automático${playerColor ? `: ${playerColor === "w" ? "blancas" : "negras"} inferidas` : "; esperando una señal fiable"}.`,
    playerColor: effectivePlayerColor() || "",
    playerColorSelection: playerColorOverride || "auto",
  });
}

function setBoardOrientation(selection) {
  const normalized = selection === "white" || selection === "black" ? selection : "auto";
  if (normalized === boardOrientationOverride) return;
  boardOrientationOverride = normalized;
  lastStablePlacement = null;
  resetStability();
  initialPositionHandled = false;
  // A changed orientation invalidates an automatically inferred player side too.
  // Keep an explicitly selected player color, but never reuse a stale automatic guess.
  if (playerColorOverride === null) playerColor = null;
  forceResyncOnNextStableRead = true;
  pendingBaseline = null; pendingTurns = []; lockedOrientation = null;
  emit({
    state: "orientation-updated",
    details: normalized === "auto"
      ? "Orientación automática activada. Se volverá a detectar y confirmar la posición."
      : `Orientación fijada manualmente: ${normalized === "white" ? "blancas abajo" : "negras abajo"}. Confirmá quién mueve para resincronizar una partida en curso.`,
    boardOrientationSelection: boardOrientationOverride,
    playerColor: effectivePlayerColor() || "",
  });
}

function resolveBoardOrientation(rawPlacement) {
  if (boardOrientationOverride === "white") {
    return { placement: rawPlacement, orientation: "white" };
  }
  if (boardOrientationOverride === "black") {
    return { placement: flipPlacement180(rawPlacement), orientation: "black" };
  }
  const automatic = resolveOrientation(rawPlacement);
  // A legal transition is stronger orientation evidence than pawn distribution.
  const flipped = flipPlacement180(rawPlacement);
  if(rawPlacement === START_PLACEMENT) return {placement:rawPlacement,orientation:"white"};
  if(flipped === START_PLACEMENT) return {placement:flipped,orientation:"black"};
  if(lockedOrientation) {
    const normal = lockedOrientation === "black" ? flipped : rawPlacement;
    const other = lockedOrientation === "black" ? rawPlacement : flipped;
    if(tracker.canConfirmSinglePly(other) && !tracker.canConfirmSinglePly(normal))return {placement:other,orientation:lockedOrientation==="white"?"black":"white"};
    return {placement:normal,orientation:lockedOrientation};
  }
  return automatic;
}

function setTurn(side) {
  currentTurn = resolveInitialTurn(tracker.latestPlacement || "", side);
  const result = tracker.setTurn(currentTurn);
  if(result.kind === "rebased"){pendingBaseline=null;pendingTurns=[];}
  resetStability();
  lastStablePlacement = tracker.latestPlacement;
  emit({
    state: result.kind === "invalid-position" ? "invalid-position" : "turn-updated",
    details: result.kind === "rebased"
      ? `Turno sincronizado; ${currentTurn === "w" ? "mueven blancas" : "mueven negras"}.`
      : `Turno seleccionado: ${currentTurn === "w" ? "blancas" : "negras"}.`,
    fen: result.fen || null,
    turn: currentTurn,
    playerColor: effectivePlayerColor() || "",
  });
}

async function scan(dataUrl, nativeFrameId) {
  // Back off after repeated runtime/model failures without terminating MediaProjection.
  // A temporary OCR/ONNX failure must not close the whole session.
  const now = Date.now();
  if (now < retryNotBefore) {
    if (lastStatus !== "recognizer-recovering" || now - lastRecoveryNoticeAt >= 3000) {
      lastStatus = "recognizer-recovering";
      lastRecoveryNoticeAt = now;
      emit({
        state: "recognizer-recovering",
        details: `El reconocedor está recuperándose; se reintentará en ${Math.max(1, Math.ceil((retryNotBefore - now) / 1000))} s. La captura continúa activa.`,
        consecutiveErrors: consecutiveRecognizerErrors,
        retryDelayMs: retryNotBefore - now,
      });
    }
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
  frameMeta={frameId:Number(nativeFrameId)||-1,scanStart:Date.now()};
  try {
    const instance = await ensureRecognizer();
    const response = await fetch(dataUrl);
    const blob = await response.blob();
    const bitmap = await createImageBitmap(blob);
    let result;
    try {
      frameMeta.imageWidth=bitmap.width;frameMeta.imageHeight=bitmap.height;
      frameMeta.frameHealth=inspectBitmap(bitmap);
      const read = await calibration.read(bitmap, image => instance.recognize(image),
        (image, r) => createImageBitmap(image, r.x, r.y, r.w, r.h),
        !tracker.snapshot().fen || lastStatus === "stabilizing" || lastStatus === "resync-required");
      result = read.result;
      frameMeta.calibrationSource=read.source;frameMeta.calibrationAttempts=read.attempted;frameMeta.geometryCorroborated=read.corroborated;
      frameMeta.calibrationMisses=read.misses;
      if(result){ frameMeta.rawPlacement=result.placement;frameMeta.corners=result.corners;frameMeta.meanConfidence=result.meanConfidence;frameMeta.minConfidence=result.minConfidence;frameMeta.reliable=result.reliable; }
      consecutiveRecognizerErrors = 0;
      retryNotBefore = 0;
    } finally {
      bitmap.close?.();
    }

    if (!result) {
      const health=frameMeta.frameHealth?.kind;
      const uniform=["dark","bright","uniform","transparent"].includes(health);
      emit({ state: "no-board", pipelineStage: uniform?"capture":"geometry", details: uniform?"El fotograma recibido es casi uniforme; no hay evidencia visual suficiente. Esto no confirma un bloqueo de Android.":"Se reciben píxeles variados, pero no se detectó un tablero completo." });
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

    const orientationResult = resolveBoardOrientation(result.placement);
    const placement = orientationResult.placement;

    // Preserve an already validated position when a single frame is less clear.
    // A changed board must still pass confidence and temporal-consensus checks.
    if (placement === lastStablePlacement && tracker.snapshot().fen && assessBoardScan(result, CONFIDENCE_MIN, CONSENSUS_CONFIDENCE_MIN).accepted) {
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
        playerColor: effectivePlayerColor() || "",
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
          : scanQuality.reason === "promotion-pending"
            ? "Coronación en curso; se conserva el historial hasta que aparezca la pieza definitiva."
            : `Confianza visual baja (mínima: ${Math.round((result.minConfidence || 0) * 100)}%); se espera una lectura más clara.`,
        meanConfidence: result.meanConfidence,
        minConfidence: result.minConfidence,
      });
      resetStability();
      return;
    }

    if (placement === candidatePlacement) candidateCount += 1;
    else {
      candidatePlacement = placement;
      candidateCount = 1;
    }

    const strongSinglePly = scanQuality.mode === "strict" &&
      result.minConfidence >= 0.85 && !forceResyncOnNextStableRead &&
      tracker.canConfirmSinglePly(placement);
    // Static compositor output may not deliver another frame until the user taps.
    // A strong scan that exactly matches a legal single move is sufficient;
    // moderate-confidence scans and unknown positions still need consensus.
    const corroboratedStatic = frameMeta.geometryCorroborated && scanQuality.mode === "strict" && result.minConfidence >= 0.85;
    if (candidateCount < scanQuality.requiredStableReads && !strongSinglePly && !corroboratedStatic) {
      lastStatus = "stabilizing";
      emit({
        state: "stabilizing",
        details: scanQuality.mode === "consensus"
          ? `Lectura con confianza media; confirmando la misma posición (${candidateCount}/${scanQuality.requiredStableReads}) antes de analizar.`
          : "Confirmando la posición con una segunda lectura…",
        meanConfidence: result.meanConfidence,
        minConfidence: result.minConfidence,
        orientation: orientationResult.orientation,
        playerColor: effectivePlayerColor() || "",
      });
      return;
    }

    // Changing orientation changes the square-to-piece mapping. For a midgame
    // position, discard the old legal history and require a side-to-move confirmation;
    // never blend placements from two coordinate orientations into one history.
    if (forceResyncOnNextStableRead && placement !== START_PLACEMENT) {
      forceResyncOnNextStableRead = false;
      tracker = createTracker(currentTurn);
      const pending = tracker.requireTurnConfirmation(placement);
      lastStablePlacement = placement;
      resetStability();
      lastStatus = pending.kind === "resync-required" ? "resync-required" : "invalid-position";
      emit({
        state: lastStatus,
        details: "Orientación aplicada. La posición quedó separada del historial anterior; seleccioná quién mueve para reconstruir una FEN coherente.",
        fen: null,
        turn: currentTurn,
        playerColor: effectivePlayerColor() || "",
        orientation: orientationResult.orientation,
        boardOrientationSelection: boardOrientationOverride,
      });
      return;
    }
    forceResyncOnNextStableRead = false;
    if(orientationResult.orientation==="white"||orientationResult.orientation==="black")lockedOrientation=orientationResult.orientation;

    // Apply game-start and player-color decisions only after the same placement
    // has passed the required consecutive-read threshold.
    if (placement === START_PLACEMENT) {
      if (!initialPositionHandled) {
        const inferredAtNewGame = inferPlayerColor(result.placement, orientationResult.orientation);
        // In automatic mode, do not carry the previous game's color into a new game
        // when the new orientation signal is ambiguous.
        if (playerColorOverride === null) playerColor = inferredAtNewGame;
        currentTurn = resolveInitialTurn(placement, currentTurn);
        tracker = createTracker(currentTurn);
        pendingBaseline=null;pendingTurns=[];
        lastStablePlacement = null;
        initialPositionHandled = true;
      }
    } else {
      initialPositionHandled = false;
    }
    if (playerColor === null) {
      playerColor = inferPlayerColor(result.placement, orientationResult.orientation);
    }

    let tracked;
    // Prefer the last trusted history after a missed scan, but do not trap the
    // session forever when the user switches games or several plies were missed.
    if(placement!==START_PLACEMENT && tracker.recoveryGame && !pendingBaseline){
      const recovered=tracker.observe(placement);
      if(recovered.fen){tracked=recovered;resyncStableCount=0;resyncPlacement=null;}
      else {
        if(resyncPlacement===placement)resyncStableCount++;
        else {resyncPlacement=placement;resyncStableCount=1;}
        if(resyncStableCount>=2){
          pendingBaseline=placement;
          pendingTurns=turnCandidates(Chess,buildConservativeFen,placement);
          tracker.requireTurnConfirmation(placement);
          resyncStableCount=0;resyncPlacement=null;
        }else tracked=recovered;
      }
    }
    if(!tracked && placement!==START_PLACEMENT && !tracker.snapshot().fen && (!tracker.recoveryGame || pendingBaseline)) {
      if(pendingBaseline && pendingBaseline!==placement){
        const recovered=calibrateTransition(createTracker,pendingBaseline,placement,pendingTurns);
        if(recovered){tracker=recovered.tracker;tracked=recovered.tracked;pendingBaseline=null;pendingTurns=[];}
      }
      if(!tracked){
        const turns=turnCandidates(Chess,buildConservativeFen,placement);
        if(turns.length===1){tracker=createTracker(turns[0]);tracked=tracker.observe(placement);pendingBaseline=null;pendingTurns=[];}
        else {
          pendingBaseline=placement;pendingTurns=turns.length?turns:["w","b"];
          tracker.requireTurnConfirmation(placement);
          emit({state:"resync-required",details:"Tablero detectado. Esperando una jugada para identificar automáticamente el turno, o confirmalo manualmente.",fen:null,playerColor:effectivePlayerColor()||"",orientation:orientationResult.orientation,corners:result.corners});
          lastStatus="resync-required";return;
        }
      }
    }
    lastStablePlacement = placement;
    tracked = tracked || tracker.observe(placement);
    if(tracked.fen){resyncStableCount=0;resyncPlacement=null;}
    lastStatus = tracked.kind === "resync-required" ? "resync-required" : "position";
    emit({
      state: tracked.kind === "resync-required" ? "resync-required" : tracked.kind === "invalid-position" ? "invalid-position" : "position",
      details: tracked.kind === "baseline"
        ? "Tablero reconocido y sincronizado."
        : tracked.kind === "move"
          ? `Movimiento validado: ${tracked.move} (${tracked.plies} ply).`
          : tracked.kind === "resync-required"
            ? "Cambio de tablero detectado; se intenta recuperar la posición y el turno automáticamente."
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
        playerColor: effectivePlayerColor() || "",
      corners: result.corners,
    });
  } catch (error) {
    consecutiveRecognizerErrors += 1;
    const recovery = planRecognizerRecovery({
      consecutiveFailures: consecutiveRecognizerErrors,
      now: Date.now(),
      baseDelayMs: 750,
      maxDelayMs: 12000,
    });
    if (recovery.resetRecognizer) {
      // ONNX Runtime or its WebAssembly session may be left in a failed state.
      // Drop the instance and retry after bounded exponential backoff.
      recognizer = null;
      recognizerPromise = null;
      retryNotBefore = recovery.retryAt;
      resetStability();
      lastRecoveryNoticeAt = Date.now();
    }
    lastStatus = recovery.state;
    const message = String(error?.message || error).slice(0, 220);
    try {
      window.NativeBridge?.onRecognizerLog?.(
        `recognizer exception ${consecutiveRecognizerErrors}: ${String(error?.stack || error).slice(0, 1200)}`
      );
    } catch (_) {}
    emit({
      state: recovery.state,
      details: recovery.resetRecognizer
        ? `Falló el reconocedor ${consecutiveRecognizerErrors} veces seguidas (${message}). Se reinicia automáticamente en ${Math.ceil(recovery.delayMs / 1000)} s; la captura no se detiene.`
        : `Falló el reconocimiento (${consecutiveRecognizerErrors}; ${message}). Se volverá a intentar.`,
      consecutiveErrors: consecutiveRecognizerErrors,
      errorName: String(error?.name || "Error").slice(0, 80),
      errorStack: String(error?.stack || "").slice(0, 1200),
      retryDelayMs: recovery.delayMs,
    });
  } finally {
    scanRunning = false;
    frameMeta = null;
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
      // Fenshot 0.1.5 warmUp() is void and swallows preload failures, so this
      // confirms only that the JS bridge instantiated the recognizer. A real
      // scan result is required before declaring inference healthy.
      emit({ state: "recognizer-loading", details: "Puente listo; la disponibilidad del modelo se confirmará al completar una lectura real." });
    } catch (error) {
      emit({ state: "recognizer-error", details: String(error?.message || error).slice(0, 220) });
    }
  },
  scan,
  setTurn,
  setPlayerColor,
  setBoardOrientation,
  diagnostics: () => ({
    scanRunning,
    lastStatus,
    candidateCount,
    candidatePlacement,
    lastStablePlacement,
    sideToMove: currentTurn,
    playerColor: effectivePlayerColor(),
    playerColorOverride,
    boardOrientationOverride,
    forceResyncOnNextStableRead,
    consecutiveRecognizerErrors,
    retryNotBefore,
    recognizerCircuitOpen: Date.now() < retryNotBefore,
  }),
});

emit({ state: "recognizer-loading", details: "Puente local cargado; esperando confirmar la primera inferencia." });
