#!/usr/bin/env python3
"""Offline static acceptance checks for Chess Vision Native Lab.

This does not replace Gradle compilation or physical-device validation. It catches
important architecture regressions without requiring Android SDK or npm downloads.
"""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
errors: list[str] = []
checks = 0


def require(condition: bool, message: str) -> None:
    global checks
    checks += 1
    if not condition:
        errors.append(message)


def read(relative: str) -> str:
    p = ROOT / relative
    require(p.is_file(), f"Missing required file: {relative}")
    return p.read_text(encoding="utf-8") if p.is_file() else ""


manifest_text = read("app/src/main/AndroidManifest.xml")
try:
    manifest = ET.fromstring(manifest_text)
except ET.ParseError as exc:
    errors.append(f"Manifest XML does not parse: {exc}")
    manifest = ET.Element("manifest")
checks += 1
permissions = {n.get(ANDROID_NS + "name") for n in manifest.findall("uses-permission")}
for perm in (
    "android.permission.SYSTEM_ALERT_WINDOW",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION",
    "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
):
    require(perm in permissions, f"Required Android permission missing: {perm}")
services = {n.get(ANDROID_NS + "name"): n for n in manifest.findall("./application/service")}
require(services.get(".ScreenCaptureService") is not None, "ScreenCaptureService not declared")
require(services.get(".FloatingOverlayService") is not None, "FloatingOverlayService not declared")
if services.get(".ScreenCaptureService") is not None:
    require(services[".ScreenCaptureService"].get(ANDROID_NS + "foregroundServiceType") == "mediaProjection",
            "ScreenCaptureService must declare foregroundServiceType=mediaProjection")
if services.get(".FloatingOverlayService") is not None:
    require(services[".FloatingOverlayService"].get(ANDROID_NS + "foregroundServiceType") == "specialUse",
            "FloatingOverlayService must declare foregroundServiceType=specialUse")

capture = read("app/src/main/java/com/chessvision/lab/ScreenCaptureService.kt")
overlay = read("app/src/main/java/com/chessvision/lab/FloatingOverlayService.kt")
activity = read("app/src/main/java/com/chessvision/lab/MainActivity.kt")
bridge = read("web-recognizer/src/bridge.js")
player_context = read("web-recognizer/player-context.mjs")
tracker = read("web-recognizer/position-tracker.mjs")
tests = read("web-recognizer/test/position-tracker.test.mjs")
build_script = read("web-recognizer/build.mjs")
workflow = read(".github/workflows/build-apk.yml")
app_gradle = read("app/build.gradle.kts")

for needle, label in (
    ("MediaProjectionManager", "explicit MediaProjection consent flow"),
    ("createVirtualDisplay", "VirtualDisplay capture"),
    ("acquireLatestImage", "latest-only frame acquisition"),
    ("onCapturedContentVisibilityChanged", "single-app capture visibility transitions"),
    ("!serviceAlive || !webViewReady || !capturedContentVisible", "capture frame draining before recognition readiness"),
    ("onRenderProcessGone", "WebView renderer termination recovery"),
    ("recognizer-fatal-error", "fatal recognizer circuit breaker"),
    ("finally", "resource-safe cleanup paths"),
    ("image?.close()", "Image closed after processing"),
    ("RECOGNIZER_FRAME_TIMEOUT_MS", "recognizer timeout/watchdog"),
    ("analysisIds.get()", "stale engine-result rejection"),
    ("analysisRequests = Channel<AnalysisRequest>(Channel.CONFLATED)", "bounded conflated analysis queue"),
    ("stockfishEngine?.close()", "native engine cleanup"),
    ("window.ChessVision.scan", "continuous frame-to-recognizer bridge"),
):
    require(needle in capture, f"Capture service missing {label}")
require("FileOutputStream" not in capture and "openFileOutput" not in capture,
        "Capture service must not write raw frames to persistent storage")
require("FLAG_NOT_TOUCHABLE" in capture, "Invisible recognizer WebView must not intercept touch")
require("Settings.canDrawOverlays" in overlay, "Overlay permission must be checked before displaying windows")
require("TYPE_APPLICATION_OVERLAY" in overlay, "Native overlay window type missing")
require("ACTION_SET_TURN" in overlay, "Overlay must expose explicit turn resynchronization")
require("createScreenCaptureIntent" in activity, "Activity must request MediaProjection consent")
require("onScanFinished(Number(nativeFrameId) || -1)" in bridge,
        "JS completion callback must retain frame identity")
scan_quality = read("web-recognizer/scan-quality.mjs")
require("assessBoardScan(" in bridge and
        "result.reliable === true" in scan_quality and
        "result.minConfidence >= consensusConfidence" in scan_quality and
        "requiredStableReads: 3" in scan_quality,
        "Visual confidence policy must require temporal consensus for medium-confidence scans")
require("hasExactlyOneKingEach" in scan_quality and
        "whiteKings === 1 && blackKings === 1" in scan_quality,
        "Recognized positions must contain exactly one king per side")
require('typeof result.plausible === "boolean"' in bridge and
        "hasExactlyOneKingEach" in bridge,
        "Bridge must honor Fenshot plausibility when available and fall back to structural validation")
require("placement === lastStablePlacement && tracker.snapshot().fen" in bridge,
        "A previously validated unchanged board must survive a temporary confidence dip")
recovery_policy = read("web-recognizer/recognizer-recovery.mjs")
recovery_tests = read("web-recognizer/test/recognizer-recovery.test.mjs")
require("planRecognizerRecovery" in bridge and "retryNotBefore" in bridge and
        "recognizer-recovering" in bridge and "resetRecognizer" in recovery_policy,
        "Recognizer failures must use bounded, recoverable backoff instead of a permanent circuit")
require("restartRecognizer(" in capture and "MAX_AUTOMATIC_RECOGNIZER_RESTARTS" in capture and
        "ACTION_RETRY_RECOGNIZER" in capture and "recognizer-recovering" in overlay,
        "Native capture must preserve the session while restarting a failed recognizer")
require("uses exponential backoff" in recovery_tests and
        "first two transient errors" in recovery_tests and
        "third consecutive error" in recovery_tests,
        "Recognizer recovery policy must have regression tests")
require("setPosition(fen = request.fen)" in capture and "engine.search(moveTime = SEARCH_TIME_MS)" in capture,
        "Stockfish must run on the validated, current position")
require("#findOnePly" in tracker and "#findTwoPly" in tracker,
        "Position tracker must validate legal transitions rather than count piece changes")
require("resync-required" in tracker, "Position tracker must expose resynchronization state")
require("inferPlayerColor" in bridge and "resolveInitialTurn" in bridge,
        "Bridge must separate player color from side to move")
require("inferredAtNewGame" in bridge and "playerColor = inferredAtNewGame" in bridge,
        "Player color must be re-detected when a new game starts")
require("inferPlayerColor" in player_context and "resolveInitialTurn" in player_context,
        "Player-context inference and initial-turn correction are required")
require("detectedPlayerColor" in capture and "waiting-player-turn" in capture,
        "Stockfish recommendations must be limited to the detected player's turn")
require("Re-emit the waiting" in capture,
        "Waiting-for-player-turn must remain visible over repeated stable scans")
require("lastAnalyzedFen" in overlay and "isNewUnanalyzedPosition" in overlay,
        "The floating overlay must clear stale advice when the board position changes")
require('.put("playerColor", detectedPlayerColor ?: "")' in capture,
        "Analysis-ready events must preserve the detected player color in the overlay")
for special_case in ("castling", "en-passant", "promotion", "two-ply", "side confirmation", "Black-at-bottom", "White to move"):
    require(special_case in tests, f"Regression tests must cover {special_case}")
for asset in ("chess-tiles-v2.onnx", "ort-wasm-simd-threaded.mjs", "ort-wasm-simd-threaded.wasm"):
    require(asset in build_script and asset in workflow, f"Local recognizer build must package {asset}")
require("actions/upload-artifact@v4" in workflow and "app-debug.apk" in workflow,
        "CI must upload the generated debug APK")
require("fr.axl-lvy:stockfish-multiplatform-lite:0.1.0" in app_gradle,
        "Pinned Stockfish dependency missing")
require("@scoriiu/fenshot" in read("web-recognizer/package.json"), "Fenshot dependency missing")
require('import * as ort from "onnxruntime-web/wasm"' in bridge and
        "ort.env.wasm.numThreads = 1" in bridge,
        "ONNX thread limits must target the same WASM module entry Fenshot uses")

# The launcher should start the complete session in one action and resume after
# granting overlay permission; old tutorial copy is a regression for the mobile UI.
require('"INICIAR PARA JUGAR"' in activity, "Main launcher must expose the one-button play/start action")
require("pending_start_after_overlay_permission" in activity and "onResume()" in activity,
        "Start action must resume automatically after the overlay permission settings")
require("createScreenCaptureIntent()" in activity and "EXTRA_RESULT_DATA" in activity,
        "Start flow must request system capture consent and pass its result to the capture service")
require("recognizerStartupFailure" in capture and "beginProjection(resultCode, resultData)" in capture,
        "Initial recognizer startup failure must not consume consent by terminating screen capture")
require("recognizerGeneration" in capture and "generation != recognizerGeneration" in capture and
        "loadedView !== webView" in capture,
        "Late scan/page callbacks from a destroyed recognizer must be ignored")
require("if (!full.isRecycled) full.recycle()" in capture and
        "if (!bitmap.isRecycled) bitmap.recycle()" in capture,
        "Bitmap memory must be released when pixel copy or downscaling fails")
require("ACTION_SET_PLAYER_COLOR" in capture and "setPlayerColor" in bridge and
        "waiting-player-color" in capture and "playerColorButton" in activity and "livePlayerColorButton" in overlay,
        "Player color must be explicit when visual inference is ambiguous")
require("setBoardOrientation" in bridge and "boardOrientationOverride" in bridge and
        "requireTurnConfirmation" in tracker and "ACTION_SET_BOARD_ORIENTATION" in capture and
        "boardOrientationButton" in activity and "liveBoardOrientationButton" in overlay,
        "Manual board orientation must be wired end-to-end and invalidate the previous legal history")
require("flipPlacement180" in bridge and "flipPlacement180(start)" in tests and
        "manual orientation changes invalidate the old history" in tests and
        "export function flipPlacement180" in read("web-recognizer/board-orientation.mjs"),
        "Manual board orientation must have regression coverage for mapping and safe re-synchronization")
require("if (playerColorOverride === null) playerColor = null" in bridge and
        'detectedPlayerColor = if (playerColorSelection == "auto") null else playerColorSelection' in capture,
        "Changing orientation must invalidate stale automatic player-color inference")
require("@Volatile private var lastRequestedFen: String? = null" in capture and
        "Validate again at publication time" in capture and
        "retry this exact FEN after a" in capture,
        "Engine result publication must reject stale searches and transient failures must be retryable")
require('"waiting-player-color"' in overlay and '"player-color-updated"' in overlay and
        "liveEvaluationView?.text = \"Evaluación: —\"" in overlay,
        "The overlay must clear stale engine advice when position trust or color changes")
require("Elegí Chess.com" in activity, "Launcher must explain the Android app-sharing handoff to Chess.com")
require("Primera prueba superada" not in overlay and "NATIVE OVERLAY LAB" not in overlay,
        "Overlay must not retain prototype/tutorial copy")
require('setOnClickListener { showBubble() }' in overlay,
        "Closing the expanded panel must collapse it without stopping capture")
require('panelButton("Detener sesión"' in overlay,
        "Overlay must have an explicit stop-session action")
require("requireNotNull(\n            screenProjection.createVirtualDisplay" in capture,
        "Capture startup must reject a null VirtualDisplay instead of claiming capture is active")
require(capture.find("startForeground(") < capture.find("getMediaProjection"),
        "MediaProjection foreground service must be promoted before getMediaProjection")
resize_block = capture[capture.find("private fun resizeCapture"):capture.find("private fun onImageAvailable")]
require("display.resize(oldReader.width, oldReader.height, density)" in resize_block and
        "display.setSurface(oldReader.surface)" in resize_block and
        "stopForegroundCompat()" in resize_block and "stopSelf()" in resize_block,
        "Resize handling must restore the prior surface when possible and stop only if restoration also fails")

diagnostic = read("app/src/main/java/com/chessvision/lab/SessionDiagnostics.kt")
require("SessionDiagnostics.frame" in capture and "SessionDiagnostics.submitted" in capture and "SessionDiagnostics.finished" in capture, "Capture stages must be independently counted")
require("discarded_stale_scan" in capture and "reportedFrame!=frameSequence.get()" in capture, "Late scans must not overwrite a newer frame")
require("frameMeta.rawPlacement" in bridge and "frameMeta.corners" in bridge and "scanMs:" in bridge, "Per-frame detection result and timings must be observable")
require("COPIAR INFORME COMPLETO" in activity and "SessionDiagnostics.read" in activity, "Full diagnostic report must be copyable")
require("events.size>=120" in diagnostic and "process_pss_mb" in diagnostic and "source_width" in diagnostic, "Telemetry must be bounded and include memory and capture geometry")
require("assessBoardScan(result, CONFIDENCE_MIN, CONSENSUS_CONFIDENCE_MIN).accepted" in bridge, "Repeated low-confidence frames must not bypass quality validation")
require('applicationId = "org.chessvision.diagnostics"' in app_gradle, "Maintain previous Android package ID")
# Compact v4 regression guards. These are source contracts, not device tests.
require("compactOrigin" in overlay and "compactTarget" in overlay and "refreshCompactMove()" in overlay,
        "The collapsed overlay must display both move coordinates")
require("compactMove = null" in overlay and "isNewUnanalyzedPosition" in overlay and '"engine-error", "turn-confirmation"' in overlay,
        "Compact advice must be invalidated when the position is no longer reliable")
require("lastUiUpdate?.let { renderLiveUpdate(it) }" in overlay,
        "Opening details must restore the current state")
require("val advanced=LinearLayout" in activity and "visibility=View.GONE" in activity and "advanced.addView(turnCard" in activity,
        "Advanced controls must be collapsed by default")
require(any(int(v) >= 6 for v in re.findall(r"versionCode\s*=\s*(\d+)", app_gradle)) and "CV_SIGNING_STORE" in app_gradle,
        "V5 must increase versionCode and support a persistent signing key")
require('engine.setOption("Hash", "64")' in capture and "SEARCH_TIME_MS = 1_500L" in capture and "Respuesta UCI inválida" in capture,
        "V5 engine configuration and UCI result validation must be present")
require("pendingFramePump" in capture and "pendingImage = acquired" in capture and "processCapturedImage" in capture,
        "A busy recognizer must retain the newest screen image for deferred processing")
require("PixelFormat.RGBA_8888, 3" in capture and "discardPendingFrame()" in capture,
        "Pending image lifetime must be bounded and invalidated on capture changes")
require("R.drawable.vision_studio_art" in activity and "@drawable/vision_studio_icon" in manifest_text,
        "Atelier must include original artwork and a new Android launcher icon")
require("canConfirmSinglePly(placement)" in bridge and "result.minConfidence >= 0.85" in bridge and "canConfirmSinglePly(placement)" in tracker,
        "Only high-confidence legally validated single moves may bypass duplicate frame wait")
if errors:
    print(f"STATIC AUDIT FAILED — {len(errors)} issue(s), {checks} checks executed")
    for item in errors:
        print(f" - {item}")
    sys.exit(1)
print(f"STATIC AUDIT PASSED — {checks} checks executed")
print("Note: this is a static architecture audit, not an Android build or device smoke test.")
