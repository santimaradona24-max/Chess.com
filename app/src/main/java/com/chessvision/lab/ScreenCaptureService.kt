package com.chessvision.lab

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.util.DisplayMetrics
import android.view.WindowManager
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.webkit.WebViewAssetLoader
import fr.axl_lvy.stockfish_multiplatform.Score
import fr.axl_lvy.stockfish_multiplatform.StockfishEngine
import fr.axl_lvy.stockfish_multiplatform.getStockfish
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * User-consented, in-memory screen capture and local board analysis.
 * Frames are sampled and immediately discarded after analysis; no screenshots are saved.
 * The service never drives the chess app or injects touch events.
 */
class ScreenCaptureService : Service() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val captureBusy = AtomicBoolean(false)
    private val diagnosticTick=object:Runnable { override fun run(){ if(!serviceAlive)return; SessionDiagnostics.persist(this@ScreenCaptureService); mainHandler.postDelayed(this,1500L) } }
    private val analysisIds = AtomicLong(0L)
    private val frameSequence = AtomicLong(0L)
    private val analysisScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val analysisRequests = Channel<AnalysisRequest>(Channel.CONFLATED)
    private var analysisStarted = false
    @Volatile private var lastRequestedFen: String? = null
    @Volatile private var webViewReady = false
    @Volatile private var capturedContentVisible = true
    @Volatile private var serviceAlive = true
    @Volatile private var stockfishEngine: StockfishEngine? = null
    private val searchInProgress = AtomicBoolean(false)
    private var turnReceiverRegistered = false
    private var lastCaptureAt = 0L
    // Capture-thread owned, one replaceable pending image. Never drop the final
    // frame of an animation merely because the recognizer was busy or throttled.
    private var pendingImage: Image? = null
    private var pendingReader: ImageReader? = null
    private val pendingFramePump = object : Runnable {
        override fun run() {
            val reader = pendingReader
            val image = pendingImage ?: return
            if (!serviceAlive || !capturedContentVisible || reader !== imageReader) {
                pendingImage = null; pendingReader = null
                try { image.close() } catch (_: Exception) {}
                return
            }
            val delay = CAPTURE_INTERVAL_MS - (SystemClock.elapsedRealtime() - lastCaptureAt)
            if (!webViewReady || captureBusy.get() || delay > 0) {
                captureHandler?.postDelayed(this, if (delay > 0) delay.coerceIn(50L, 200L) else 120L)
                return
            }
            pendingImage = null; pendingReader = null
            processCapturedImage(reader ?: run { image.close(); return }, image)
        }
    }
    private fun discardPendingFrame() {
        captureHandler?.post {
            captureHandler?.removeCallbacks(pendingFramePump)
            try { pendingImage?.close() } catch (_: Exception) {}
            pendingImage = null; pendingReader = null
        }
    }
    private var currentTurn = "w"
    private var playerColorSelection = "auto"
    private var boardOrientationSelection = "auto"
    @Volatile private var detectedPlayerColor: String? = null
    private var lastWaitingFen: String? = null

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var webView: WebView? = null
    private var webViewAttached = false
    private var projectionCallbackRegistered = false
    private var recognizerRestartAttempts = 0
    private var recognizerRestartScheduled = false
    @Volatile private var recognizerGeneration = 0L
    private lateinit var windowManager: WindowManager
    private lateinit var assetLoader: WebViewAssetLoader

    private val turnReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_SET_TURN -> handleTurnChange(intent.getStringExtra(EXTRA_TURN) ?: "w")
                ACTION_SET_PLAYER_COLOR -> handlePlayerColorChange(intent.getStringExtra(EXTRA_PLAYER_COLOR) ?: "auto")
                ACTION_SET_BOARD_ORIENTATION -> handleBoardOrientationChange(intent.getStringExtra(EXTRA_BOARD_ORIENTATION) ?: "auto")
                ACTION_RETRY_RECOGNIZER -> restartRecognizer(
                    "Se solicitó reintentar el reconocedor desde el panel.",
                    userInitiated = true
                )
            }
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            mainHandler.post {
                broadcastUpdate(
                    JSONObject().put("state", "capture-stopped")
                        .put("details", "Android detuvo la sesión de captura.")
                )
                stopCaptureResources()
                stopForegroundCompat()
                stopSelf()
            }
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            // Android can report size changes for full-display or single-app capture sessions.
            // Rebuild the ImageReader surface rather than continuing with stale dimensions.
            if (width <= 0 || height <= 0) return
            mainHandler.post { resizeCapture(width, height) }
        }

        override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
            // API 34+: for single-app sharing, Android reports when the selected app is
            // no longer the visible captured content. Keep draining ImageReader frames,
            // but do not analyze an old/blank frame while the captured app is hidden.
            capturedContentVisible = isVisible
            if (!isVisible) discardPendingFrame()
            SessionDiagnostics.visibility(isVisible)
            mainHandler.post {
                if (!serviceAlive) return@post
                if (!isVisible) {
                    // Invalidate the last position immediately; otherwise the overlay could
                    // keep presenting an old suggestion while the selected app is hidden.
                    analysisIds.incrementAndGet()
                    lastRequestedFen = null
                    if (searchInProgress.get()) {
                        try { stockfishEngine?.stop() } catch (_: Exception) { }
                    }
                }
                broadcastUpdate(
                    JSONObject()
                        .put("state", if (isVisible) "capture-active" else "capture-content-hidden")
                        .put("details", if (isVisible)
                            "El contenido capturado volvió a estar visible; se reanuda la lectura."
                        else
                            "La app capturada dejó de estar visible; se pausa el análisis y se invalida la sugerencia anterior.")
                )
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        SessionDiagnostics.reset(this)
        mainHandler.post(diagnosticTick)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startCaptureThread()
        assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        // WebView creation is deferred until after startForeground() in onStartCommand.
        // Some OEM builds are strict about the foreground-service startup deadline.
        try {
            val filter = android.content.IntentFilter(ACTION_SET_TURN).apply {
                addAction(ACTION_SET_PLAYER_COLOR)
                addAction(ACTION_SET_BOARD_ORIENTATION)
                addAction(ACTION_RETRY_RECOGNIZER)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(turnReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(turnReceiver, filter)
            }
            turnReceiverRegistered = true
        } catch (_: Exception) {
            turnReceiverRegistered = false
        }
        startAnalysisConsumer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            broadcastUpdate(
                JSONObject().put("state", "capture-stopped")
                    .put("details", "Lectura detenida por el usuario.")
            )
            stopCaptureResources()
            stopForegroundCompat()
            stopSelf(startId)
            return START_NOT_STICKY
        }

        // Promote immediately: initialization of WebView/Chromium happens only after this call.
        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (error: Exception) {
            broadcastUpdate(
                JSONObject().put("state", "capture-error")
                    .put("details", "Android no permitió iniciar el servicio de captura: ${error.message ?: error.javaClass.simpleName}")
            )
            stopSelf(startId)
            return START_NOT_STICKY
        }

        currentTurn = if (intent?.getStringExtra(EXTRA_TURN) == "b") "b" else "w"
        playerColorSelection = when (intent?.getStringExtra(EXTRA_PLAYER_COLOR)) {
            "w" -> "w"
            "b" -> "b"
            else -> "auto"
        }
        boardOrientationSelection = when (intent?.getStringExtra(EXTRA_BOARD_ORIENTATION)) {
            "white" -> "white"
            "black" -> "black"
            else -> "auto"
        }
        detectedPlayerColor = if (playerColorSelection == "auto") null else playerColorSelection
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val resultData = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode == 0 || resultData == null) {
            broadcastUpdate(JSONObject().put("state", "capture-error").put("details", "Falta la autorización de captura de pantalla."))
            stopForegroundCompat()
            stopSelf(startId)
            return START_NOT_STICKY
        }

        try {
            var recognizerStartupFailure: String? = null
            if (webView == null) {
                try {
                    createRecognizerWebView()
                } catch (error: Exception) {
                    // A WebView/Chromium startup failure must not discard the user's
                    // one-time MediaProjection consent. Start capture and recover recognition
                    // independently so the foreground session can remain alive.
                    android.util.Log.e(TAG, "No se pudo crear inicialmente el WebView del reconocedor.", error)
                    recognizerStartupFailure = error.message ?: error.javaClass.simpleName
                }
            }
            beginProjection(resultCode, resultData)
            if (recognizerStartupFailure != null || webView == null || !webViewAttached) {
                restartRecognizer(
                    "No se pudo preparar la superficie de reconocimiento${recognizerStartupFailure?.let { ": $it" } ?: ""}. Se mantiene la captura y se reintentará el módulo."
                )
            }
        } catch (error: Exception) {
            // Permission/token/VirtualDisplay failures are capture failures, not OCR failures.
            android.util.Log.e(TAG, "No se pudo iniciar la proyección de pantalla.", error)
            broadcastUpdate(
                JSONObject().put("state", "capture-error")
                    .put("details", "No se pudo iniciar la captura: ${error.message ?: error.javaClass.simpleName}")
            )
            stopCaptureResources()
            stopForegroundCompat()
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceAlive = false
        mainHandler.removeCallbacks(diagnosticTick)
        SessionDiagnostics.end()
        SessionDiagnostics.event(JSONObject().put("state","service-destroyed"))
        SessionDiagnostics.persist(this,true)
        analysisIds.incrementAndGet()
        stopCaptureResources()
        analysisRequests.close()
        analysisScope.cancel()
        try { stockfishEngine?.close() } catch (_: Exception) { }
        stockfishEngine = null
        if (turnReceiverRegistered) {
            try { unregisterReceiver(turnReceiver) } catch (_: Exception) { }
            turnReceiverRegistered = false
        }
        val recognizerView = webView
        if (recognizerView != null) {
            try { recognizerView.removeJavascriptInterface("NativeBridge") } catch (_: Exception) { }
            try { recognizerView.stopLoading() } catch (_: Exception) { }
            if (webViewAttached) {
                try { windowManager.removeViewImmediate(recognizerView) } catch (_: Exception) { }
                webViewAttached = false
            }
            try { recognizerView.destroy() } catch (_: Exception) { }
        }
        webView = null
        captureThread?.quitSafely()
        captureThread = null
        captureHandler = null
        super.onDestroy()
    }

    private fun startCaptureThread() {
        val thread = HandlerThread("ChessVisionCapture", android.os.Process.THREAD_PRIORITY_BACKGROUND)
        thread.start()
        captureThread = thread
        captureHandler = Handler(thread.looper)
    }

    private fun createRecognizerWebView() {
        val view = WebView(applicationContext).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            alpha = 0f
            addJavascriptInterface(NativeBridge(recognizerGeneration), "NativeBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest): WebResourceResponse? {
                    val uri = request.url
                    if (uri.scheme == "https" && uri.host == ASSET_HOST) {
                        return addIsolationHeaders(assetLoader.shouldInterceptRequest(uri))
                    }
                    return WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArray(0).inputStream())
                }

                @Suppress("DEPRECATION")
                override fun shouldInterceptRequest(view: WebView?, url: String): WebResourceResponse? {
                    val uri = android.net.Uri.parse(url)
                    if (uri.scheme == "https" && uri.host == ASSET_HOST) {
                        return addIsolationHeaders(assetLoader.shouldInterceptRequest(uri))
                    }
                    return WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArray(0).inputStream())
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean {
                    return request.url.scheme != "https" || request.url.host != ASSET_HOST
                }

                override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                    if (view == null || view !== webView) return true
                    webViewReady = false
                    val crashed = detail?.didCrash() == true
                    android.util.Log.e(TAG, "WebView renderer exited; didCrash=$crashed")
                    mainHandler.post {
                        restartRecognizer(
                            if (crashed)
                                "Android cerró inesperadamente el proceso de reconocimiento. Se intentará reconstruirlo sin terminar la captura."
                            else
                                "Android descartó el proceso de reconocimiento. Se intentará reconstruirlo sin terminar la captura."
                        )
                    }
                    return true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    val loadedView = view ?: return
                    if (loadedView !== webView) return
                    // HTML loading alone does not prove the bundled JS/model bridge loaded.
                    // A missing bundle otherwise leaves captureBusy locked forever on the first frame.
                    loadedView.evaluateJavascript(
                        "(typeof window.ChessVision === 'object' && typeof window.ChessVision.scan === 'function')",
                    ) { result ->
                        if (result != "true") {
                            webViewReady = false
                            restartRecognizer(
                                "La página local abrió, pero el módulo de reconocimiento no se inicializó. Se reintentará cargar el paquete local de modelo/WASM."
                            )
                            return@evaluateJavascript
                        }
                        webViewReady = true
                        // The HTML/bridge can load while ONNX inference still fails.
                        // Keep the restart budget until a real scan state arrives.
                        recognizerRestartScheduled = false
                        loadedView.evaluateJavascript("window.ChessVision.setTurn(${JSONObject.quote(currentTurn)})", null)
                        loadedView.evaluateJavascript("window.ChessVision.setPlayerColor(${JSONObject.quote(playerColorSelection)})", null)
                        loadedView.evaluateJavascript("window.ChessVision.setBoardOrientation(${JSONObject.quote(boardOrientationSelection)})", null)
                        loadedView.evaluateJavascript("window.ChessVision.warmUp()", null)
                        broadcastUpdate(
                            JSONObject().put("state", "recognizer-loading")
                                .put("details", "Reconocedor local inicializado; cargando el modelo antes de aceptar posiciones.")
                        )
                    }
                }
            }
        }
        webView = view
        // Attach a transparent, non-touchable 1dp view so WebView's JS/WASM runtime has a window
        // while the main Activity is backgrounded. It does not cover or intercept the board.
        val params = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            x = 0
            y = 0
            alpha = 0f
            if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        try {
            if (android.provider.Settings.canDrawOverlays(this)) {
                windowManager.addView(view, params)
                webViewAttached = true
            }
        } catch (_: Exception) {
            webViewAttached = false
        }
        view.loadUrl("https://$ASSET_HOST/assets/recognizer.html")
    }

    /**
     * Rebuild only the local recognition WebView after renderer/model timeouts.
     * The Android screen-capture permission and VirtualDisplay remain active.
     */
    private fun restartRecognizer(reason: String, userInitiated: Boolean = false) {
        if (!serviceAlive) return
        if (userInitiated) recognizerRestartAttempts = 0
        if (recognizerRestartScheduled) return
        if (!userInitiated && recognizerRestartAttempts >= MAX_AUTOMATIC_RECOGNIZER_RESTARTS) {
            broadcastUpdate(
                JSONObject().put("state", "recognizer-error")
                    .put("details", "$reason Se agotaron los reintentos automáticos; la captura sigue activa. Abrí el panel y tocá “Reintentar reconocimiento”.")
            )
            return
        }

        recognizerRestartAttempts += 1
        recognizerGeneration += 1L
        recognizerRestartScheduled = true
        webViewReady = false
        captureBusy.set(false)
        frameSequence.incrementAndGet()
        analysisIds.incrementAndGet()
        lastRequestedFen = null
        if (searchInProgress.get()) {
            try { stockfishEngine?.stop() } catch (_: Exception) { }
        }

        val oldView = webView
        val wasAttached = webViewAttached
        webView = null
        webViewAttached = false
        if (oldView != null) {
            try { oldView.removeJavascriptInterface("NativeBridge") } catch (_: Exception) { }
            try { oldView.stopLoading() } catch (_: Exception) { }
            if (wasAttached) {
                try { windowManager.removeViewImmediate(oldView) } catch (_: Exception) { }
            }
            try { oldView.destroy() } catch (_: Exception) { }
        }

        broadcastUpdate(
            JSONObject().put("state", "recognizer-recovering")
                .put("details", "$reason Reinicio del reconocedor ${recognizerRestartAttempts}/$MAX_AUTOMATIC_RECOGNIZER_RESTARTS; la captura de pantalla permanece activa.")
        )
        val shift = (recognizerRestartAttempts - 1).coerceIn(0, 4)
        val delayMs = minOf(750L * (1L shl shift), 12000L)
        mainHandler.postDelayed({
            recognizerRestartScheduled = false
            if (!serviceAlive || webView != null) return@postDelayed
            try {
                createRecognizerWebView()
            } catch (error: Exception) {
                android.util.Log.e(TAG, "No se pudo reconstruir el reconocedor.", error)
                broadcastUpdate(
                    JSONObject().put("state", "recognizer-error")
                        .put("details", "No se pudo reconstruir el reconocedor: ${error.message ?: error.javaClass.simpleName}")
                )
            }
        }, delayMs)
    }

    /** Enable SharedArrayBuffer for ONNX Runtime's threaded WebAssembly build.
     * All recognizer assets are local and same-origin; external requests are blocked above.
     */
    private fun addIsolationHeaders(response: WebResourceResponse?): WebResourceResponse? {
        if (response == null) return null
        val headers = HashMap(response.responseHeaders ?: emptyMap())
        headers["Cross-Origin-Opener-Policy"] = "same-origin"
        headers["Cross-Origin-Embedder-Policy"] = "require-corp"
        headers["Cross-Origin-Resource-Policy"] = "same-origin"
        response.responseHeaders = headers
        return response
    }

    private fun beginProjection(resultCode: Int, data: Intent) {
        if (projection != null) return
        capturedContentVisible = true
        check(Settings.canDrawOverlays(this)) { "Se requiere permiso para la ventana flotante." }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val screenProjection = requireNotNull(manager.getMediaProjection(resultCode, data)) {
            "Android no devolvió la sesión de captura."
        }
        projection = screenProjection
        screenProjection.registerCallback(projectionCallback, mainHandler)
        projectionCallbackRegistered = true
        val (width, height, density) = screenMetrics()
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        imageReader = reader
        reader.setOnImageAvailableListener({ source -> onImageAvailable(source) }, captureHandler)
        virtualDisplay = requireNotNull(
            screenProjection.createVirtualDisplay(
                "ChessVisionLiveCapture",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                captureHandler
            )
        ) { "Android no pudo crear la superficie de captura." }
        broadcastUpdate(
            JSONObject().put("state", "capture-active")
                .put("details", "Captura activa. Se toma una muestra continua de pantalla y se descartan fotogramas antiguos.")
        )
    }

    private fun screenMetrics(): Triple<Int, Int, Int> {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        return Triple(width, height, metrics.densityDpi.coerceAtLeast(120))
    }

    private fun resizeCapture(width: Int, height: Int) {
        val display = virtualDisplay ?: return
        val oldReader = imageReader ?: return
        if (oldReader.width == width && oldReader.height == height) return
        discardPendingFrame()
        SessionDiagnostics.event(JSONObject().put("state","capture-resize").put("width",width).put("height",height))
        analysisIds.incrementAndGet()
        frameSequence.incrementAndGet()
        captureBusy.set(false)
        lastRequestedFen=null
        val density = resources.displayMetrics.densityDpi.coerceAtLeast(120)
        var replacement: ImageReader? = null
        try {
            replacement = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
            replacement.setOnImageAvailableListener({ source -> onImageAvailable(source) }, captureHandler)
            display.resize(width, height, density)
            display.setSurface(replacement.surface)
            imageReader = replacement
            try { oldReader.setOnImageAvailableListener(null, null) } catch (_: Exception) { }
            try { oldReader.close() } catch (_: Exception) { }
        } catch (error: Exception) {
            try { replacement?.close() } catch (_: Exception) { }
            android.util.Log.e(TAG, "Falló el reajuste de la superficie de captura; se intentará restaurar la superficie anterior.", error)
            try {
                // The replacement was not committed to imageReader. Restore the old
                // dimensions/surface rather than ending the user's entire capture session.
                display.resize(oldReader.width, oldReader.height, density)
                display.setSurface(oldReader.surface)
                broadcastUpdate(
                    JSONObject().put("state", "capture-active")
                        .put("details", "No se pudo aplicar el nuevo tamaño de Chess.com. Se conserva temporalmente la superficie anterior y se continúa la captura.")
                )
            } catch (rollbackError: Exception) {
                android.util.Log.e(TAG, "Tampoco se pudo restaurar la superficie de captura.", rollbackError)
                broadcastUpdate(
                    JSONObject().put("state", "capture-resize-error")
                        .put("details", "Falló el cambio de tamaño y no se pudo restaurar la superficie anterior. La captura se detendrá porque Android ya no ofrece una superficie válida.")
                )
                stopCaptureResources()
                stopForegroundCompat()
                stopSelf()
            }
        }
    }

    private fun onImageAvailable(reader: ImageReader) {
        try {
            val acquired = reader.acquireLatestImage() ?: return
            if (reader !== imageReader || !serviceAlive || !capturedContentVisible) {
                acquired.close()
                return
            }
            SessionDiagnostics.frame(acquired.width, acquired.height)
            try { pendingImage?.close() } catch (_: Exception) {}
            pendingImage = acquired
            pendingReader = reader
            captureHandler?.removeCallbacks(pendingFramePump)
            pendingFramePump.run()
        } catch (error: Exception) {
            SessionDiagnostics.count("capture_acquire_error")
        }
    }

    private fun processCapturedImage(reader: ImageReader, acquired: Image) {
        var image: Image? = acquired
        try {
            if (reader !== imageReader) { SessionDiagnostics.count("discarded_old_surface"); return }
            if (!serviceAlive || !webViewReady || !capturedContentVisible) { SessionDiagnostics.count("discarded_unavailable"); return }
            if (!Settings.canDrawOverlays(this)) {
                mainHandler.post {
                    broadcastUpdate(JSONObject().put("state", "capture-error").put("details", "Se revocó el permiso de superposición."))
                    stopCaptureResources()
                    stopForegroundCompat()
                    stopSelf()
                }
                return
            }
            val now = SystemClock.elapsedRealtime()
            if (!captureBusy.compareAndSet(false,true)) return
            lastCaptureAt = now
            val bitmap = imageToBitmap(acquired)
            val scaled = try {
                downscale(bitmap, MAX_FRAME_DIMENSION)
            } catch (error: Throwable) {
                // A failed resize must not strand the full-resolution frame in memory.
                if (!bitmap.isRecycled) bitmap.recycle()
                throw error
            }
            if (scaled !== bitmap) bitmap.recycle()
            SessionDiagnostics.submitted(scaled.width,scaled.height)
            val out = ByteArrayOutputStream()
            val jpegBytes = try {
                check(scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) { "JPEG encoding failed" }
                out.toByteArray()
            } finally {
                if (!scaled.isRecycled) scaled.recycle()
                out.close()
            }
            val base64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            val dataUrl = "data:image/jpeg;base64,$base64"
            val frameId = frameSequence.incrementAndGet()
            mainHandler.post {
                val currentWebView = webView
                if (!serviceAlive || frameSequence.get()!=frameId || !capturedContentVisible || currentWebView == null || !webViewAttached || !webViewReady) {
                    captureBusy.set(false)
                    broadcastUpdate(
                        JSONObject().put("state", "capture-error")
                            .put("details", "No se pudo mantener la superficie local de reconocimiento.")
                    )
                    return@post
                }
                try {
                    currentWebView.evaluateJavascript(
                        "window.ChessVision.scan(${JSONObject.quote(dataUrl)}, $frameId)",
                        null
                    )
                    // Fail closed if the renderer wedges or never calls the native completion hook.
                    // Do not keep a foreground capture session silently doing zero useful work.
                    mainHandler.postDelayed({
                        if (frameSequence.get() == frameId && captureBusy.compareAndSet(true, false)) {
                            SessionDiagnostics.count("recognizer_timeout")
                            android.util.Log.w(TAG, "Recognizer frame timed out after ${RECOGNIZER_FRAME_TIMEOUT_MS} ms; rebuilding WebView.")
                            restartRecognizer(
                                "El reconocedor no terminó el fotograma en ${RECOGNIZER_FRAME_TIMEOUT_MS / 1000} segundos. Se reiniciará el módulo; no se revoca el permiso de captura."
                            )
                        }
                    }, RECOGNIZER_FRAME_TIMEOUT_MS)
                } catch (error: Exception) {
                    frameSequence.incrementAndGet()
                    captureBusy.set(false)
                    broadcastUpdate(
                        JSONObject().put("state", "frame-error")
                            .put("details", "No se pudo enviar el fotograma al reconocedor: ${error.message ?: error.javaClass.simpleName}")
                    )
                }
            }
        } catch (error: Exception) {
            captureBusy.set(false)
            mainHandler.post {
                broadcastUpdate(
                    JSONObject().put("state", "frame-error")
                        .put("details", "No se pudo procesar un fotograma: ${error.message ?: error.javaClass.simpleName}")
                )
            }
        } finally {
            try { image?.close() } catch (_: Exception) { }
        }
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer: ByteBuffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        require(pixelStride == 4 && rowStride >= image.width * pixelStride) { "Formato de píxeles inesperado" }
        val paddedWidth = rowStride / pixelStride
        val full = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
        try {
            buffer.rewind()
            if (buffer.remaining().toLong() >= paddedWidth.toLong()*image.height*4L) {
                full.copyPixelsFromBuffer(buffer)
            } else {
                // Some producers omit padding after the final row.
                val pixels=IntArray(image.width*image.height)
                for(y in 0 until image.height) for(x in 0 until image.width) {
                    val p=y*rowStride+x*4
                    require(p+2 < buffer.limit()) { "Frame RGBA truncado" }
                    pixels[y*image.width+x]=android.graphics.Color.rgb(buffer.get(p).toInt() and 255,buffer.get(p+1).toInt() and 255,buffer.get(p+2).toInt() and 255)
                }
                full.setPixels(pixels,0,image.width,0,0,image.width,image.height)
            }
            // Bitmap.createBitmap may return the source bitmap unchanged when there is no row padding.
            // Never recycle that object through the temporary `full` reference.
            val cropped = if (paddedWidth == image.width) full else Bitmap.createBitmap(full, 0, 0, image.width, image.height)
            if (cropped !== full) full.recycle()
            return cropped
        } catch (error: Throwable) {
            if (!full.isRecycled) full.recycle()
            throw error
        }
    }

    private fun downscale(source: Bitmap, maxDimension: Int): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= maxDimension) return source
        val ratio = maxDimension.toFloat() / longest.toFloat()
        val width = (source.width * ratio).roundToInt().coerceAtLeast(1)
        val height = (source.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    private inner class NativeBridge(private val generation: Long) {
        @JavascriptInterface
        fun onScan(json: String) {
            mainHandler.post {
                if (generation != recognizerGeneration || !serviceAlive) return@post
                val payload = try { JSONObject(json) } catch (_: Exception) { SessionDiagnostics.count("invalid_bridge_json"); return@post }
                val reportedFrame=payload.optLong("frameId",-1L)
                if(reportedFrame>0L && (reportedFrame!=frameSequence.get() || !capturedContentVisible)){ SessionDiagnostics.count("discarded_stale_scan"); return@post }
                val state = payload.optString("state")
                val fen = payload.optString("fen").takeUnless { it == "null" } ?: ""
                val reportedSelection = payload.optString("playerColorSelection", "auto")
                playerColorSelection = when (reportedSelection) {
                    "w" -> "w"
                    "b" -> "b"
                    else -> "auto"
                }
                boardOrientationSelection = when (payload.optString("boardOrientationSelection", boardOrientationSelection)) {
                    "white" -> "white"
                    "black" -> "black"
                    else -> "auto"
                }
                val reportedColor = payload.optString("playerColor")
                if (reportedColor == "w" || reportedColor == "b") {
                    detectedPlayerColor = reportedColor
                } else if (playerColorSelection == "auto") {
                    detectedPlayerColor = null
                }
                val reportedTurn = payload.optString("turn")
                if (reportedTurn == "w" || reportedTurn == "b") currentTurn = reportedTurn
                broadcastUpdate(payload)
                if (state == "recognizer-fatal-error") {
                    restartRecognizer(
                        payload.optString("details").ifBlank { "El reconocedor reportó un error recuperable." }
                    )
                    return@post
                }
                // A loaded HTML page or JS bridge does not prove that ONNX inference works.
                // Reset the recovery budget only after a completed scan attempt, including a
                // legitimate "no board" result. Otherwise a stalled first inference could loop
                // forever because every fresh WebView resets the counter before its first scan.
                if (state in setOf(
                    "no-board", "uncertain", "stabilizing", "position", "resync-required",
                    "invalid-position", "waiting-player-turn", "waiting-player-color"
                )) {
                    recognizerRestartAttempts = 0
                }
                if (state in UNTRUSTED_STATES) {
                    // A previous analysis must not remain authoritative while the board is moving,
                    // unreadable or out of sync. Invalidate its id and interrupt the search.
                    analysisIds.incrementAndGet()
                    lastRequestedFen = null
                    if (searchInProgress.get()) {
                        try { stockfishEngine?.stop() } catch (_: Exception) { }
                    }
                }
                if (fen.isNotBlank() && state in ANALYZABLE_STATES) {
                    val turn = payload.optString("turn", currentTurn)
                    val ownColor = detectedPlayerColor

                    // Never label a move as the user's move if the player's color is unknown.
                    // Auto inference can be ambiguous in endgames or sparse-pawn positions;
                    // the user can confirm the color from the overlay.
                    if (ownColor == null) {
                        val invalidatingCurrentWork = lastRequestedFen != null || searchInProgress.get()
                        if (invalidatingCurrentWork) {
                            analysisIds.incrementAndGet()
                            lastRequestedFen = null
                            if (searchInProgress.get()) {
                                try { stockfishEngine?.stop() } catch (_: Exception) { }
                            }
                        }
                        broadcastUpdate(
                            JSONObject()
                                .put("state", "waiting-player-color")
                                .put("details", "No se pudo confirmar tu color. Elegí “blancas”, “negras” o “automático” en el panel para evitar sugerencias del bando equivocado.")
                                .put("fen", fen)
                                .put("turn", turn)
                                .put("playerColorSelection", playerColorSelection)
                        )
                        lastWaitingFen = fen
                        return@post
                    }

                    // Only recommend a move for the detected player's turn. The side to move
                    // is tracked independently from the color the player is using.
                    if (turn != ownColor) {
                        val invalidatingCurrentWork = lastRequestedFen != null || searchInProgress.get()
                        if (invalidatingCurrentWork) {
                            analysisIds.incrementAndGet()
                            lastRequestedFen = null
                            if (searchInProgress.get()) {
                                try { stockfishEngine?.stop() } catch (_: Exception) { }
                            }
                        }
                        val movingSide = if (turn == "w") "blancas" else "negras"
                        val playerSide = if (ownColor == "w") "blancas" else "negras"
                        // Position updates arrive on every stable scan. Re-emit the waiting
                        // state last so the overlay does not immediately overwrite it with
                        // a generic "position synced" message while the opponent is to move.
                        broadcastUpdate(
                            JSONObject()
                                .put("state", "waiting-player-turn")
                                .put("details", "Mueven $movingSide; la app espera tu turno con $playerSide.")
                                .put("fen", fen)
                                .put("turn", turn)
                                .put("playerColor", ownColor)
                        )
                        lastWaitingFen = fen
                        return@post
                    }

                    lastWaitingFen = null
                    if (fen != lastRequestedFen) {
                        lastRequestedFen = fen
                        val requestId = analysisIds.incrementAndGet()
                        if (searchInProgress.get()) {
                            try { stockfishEngine?.stop() } catch (_: Exception) { }
                        }
                        analysisRequests.trySend(AnalysisRequest(requestId, fen, turn))
                    }
                }
            }
        }

        @JavascriptInterface
        fun onScanFinished(frameId: Long) {
            mainHandler.post {
                // Ignore late callbacks from an old recognizer generation or frame/session.
                if (generation != recognizerGeneration) return@post
                if (frameSequence.get() == frameId) {
                    frameSequence.incrementAndGet()
                    SessionDiagnostics.finished()
                    captureBusy.set(false)
                    captureHandler?.post { captureHandler?.removeCallbacks(pendingFramePump); pendingFramePump.run() }
                }
            }
        }

        @JavascriptInterface
        fun onRecognizerLog(message: String) {
            if (generation != recognizerGeneration) return
            android.util.Log.d(TAG, message.take(500))
            SessionDiagnostics.event(JSONObject().put("state","recognizer-log").put("details",message.take(1200)))
        }
    }

    private fun startAnalysisConsumer() {
        if (analysisStarted) return
        analysisStarted = true
        analysisScope.launch {
            var engineReady = false
            for (request in analysisRequests) {
                try {
                    val engine = stockfishEngine ?: getStockfish().also { stockfishEngine=it }
                    if (!serviceAlive) break
                    if (!engineReady) {
                        engine.setOption("Threads", "1")
                        engine.setOption("Hash", "64")
                        engine.setOption("MultiPV", "1")
                        engineReady = true
                    }
                    val engineStart=SystemClock.elapsedRealtime()
                    SessionDiagnostics.event(JSONObject().put("state","engine-start").put("fen",request.fen).put("request_id",request.id))
                    engine.setPosition(fen = request.fen)
                    searchInProgress.set(true)
                    val result = try { engine.search(moveTime = SEARCH_TIME_MS) } finally { searchInProgress.set(false) }
                    if (!serviceAlive || request.id != analysisIds.get()) continue // never publish stale analysis
                    val bestMove = result.bestMove.toString().trim().lowercase()
                    val bestInfo = result.info.lastOrNull { it.score != null && it.pv?.firstOrNull()?.toString()?.lowercase() == bestMove }
                    if (bestMove != "0000" && bestMove != "(none)" && !Regex("^[a-h][1-8][a-h][1-8][qrbn]?$").matches(bestMove)) {
                        throw IllegalStateException("Respuesta UCI inválida")
                    }
                    var scoreText = "Evaluación disponible"
                    when (val score = bestInfo?.score) {
                        is Score.Cp -> {
                            val pawns = score.centipawns / 100.0
                            scoreText = String.format(java.util.Locale.US, "%+.2f peones (al turno)", pawns)
                        }
                        is Score.Mate -> scoreText = "Mate en ${score.moves} (al turno)"
                        null -> Unit
                    }
                    val pv = bestInfo?.pv?.take(8)?.joinToString(" ") ?: result.bestMove
                    mainHandler.post {
                        // The request can become stale after the worker's check but before
                        // this main-thread callback runs. Validate again at publication time.
                        if (!serviceAlive || request.id != analysisIds.get()) return@post
                        broadcastUpdate(
                            JSONObject()
                                .put("state", "analysis-ready")
                                .put("details", "Análisis local completado")
                                .put("fen", request.fen)
                                .put("turn", request.turn)
                                .put("bestMove", bestMove)
                                .put("engine_ms",SystemClock.elapsedRealtime()-engineStart)
                                .put("request_id",request.id)
                                .put("evaluation", scoreText)
                                .put("pv", pv)
                                .put("depth", bestInfo?.depth ?: 0)
                                .put("playerColor", detectedPlayerColor ?: "")
                        )
                    }
                } catch (error: Exception) {
                    if (!serviceAlive) break
                    // Stopping a superseded search can raise an engine exception. Do not
                    // present a cancellation as a real engine failure for a newer position.
                    if (request.id != analysisIds.get()) continue
                    mainHandler.post {
                        if (!serviceAlive || request.id != analysisIds.get()) return@post
                        // Allow the next stable frame to retry this exact FEN after a
                        // transient engine failure instead of treating it as completed.
                        lastRequestedFen = null
                        broadcastUpdate(
                            JSONObject().put("state", "engine-error")
                                .put("details", "Motor de ajedrez: ${error.message ?: error.javaClass.simpleName}")
                        )
                    }
                }
            }
        }
    }

    private fun broadcastUpdate(payload: JSONObject) {
        if (!serviceAlive && payload.optString("state") != "capture-stopped") return
        SessionDiagnostics.event(payload)
        SessionDiagnostics.persist(this)
        try {
            sendBroadcast(
                Intent(ACTION_LIVE_UPDATE)
                    .setPackage(packageName)
                    .putExtra(EXTRA_PAYLOAD, payload.toString())
            )
        } catch (_: Exception) { }
    }

    private fun handleTurnChange(turn: String) {
        currentTurn = if (turn == "b") "b" else "w"
        lastRequestedFen = null
        webView?.evaluateJavascript("window.ChessVision?.setTurn(${JSONObject.quote(currentTurn)})", null)
        broadcastUpdate(
            JSONObject().put("state", "turn-confirmation")
                .put("details", "Turno manual establecido; esperando una posición válida.")
                .put("turn", currentTurn)
        )
    }

    private fun handlePlayerColorChange(selection: String) {
        playerColorSelection = when (selection) {
            "w" -> "w"
            "b" -> "b"
            else -> "auto"
        }
        detectedPlayerColor = if (playerColorSelection == "auto") null else playerColorSelection
        analysisIds.incrementAndGet()
        lastRequestedFen = null
        lastWaitingFen = null
        if (searchInProgress.get()) {
            try { stockfishEngine?.stop() } catch (_: Exception) { }
        }
        webView?.evaluateJavascript(
            "window.ChessVision?.setPlayerColor(${JSONObject.quote(playerColorSelection)})",
            null
        )
        broadcastUpdate(
            JSONObject()
                .put("state", "player-color-updated")
                .put("details", when (playerColorSelection) {
                    "w" -> "Color confirmado: blancas."
                    "b" -> "Color confirmado: negras."
                    else -> "Color en automático; se esperará una inferencia fiable."
                })
                .put("playerColorSelection", playerColorSelection)
                .put("playerColor", detectedPlayerColor ?: "")
        )
    }

    private fun handleBoardOrientationChange(selection: String) {
        val normalized = when (selection) {
            "white" -> "white"
            "black" -> "black"
            else -> "auto"
        }
        if (normalized == boardOrientationSelection) return
        boardOrientationSelection = normalized
        analysisIds.incrementAndGet()
        lastRequestedFen = null
        lastWaitingFen = null
        // Automatic color inference depends on board orientation. Clear it before
        // the next scan so the prior side cannot keep driving user-specific analysis.
        detectedPlayerColor = if (playerColorSelection == "auto") null else playerColorSelection
        if (searchInProgress.get()) {
            try { stockfishEngine?.stop() } catch (_: Exception) { }
        }
        webView?.evaluateJavascript(
            "window.ChessVision?.setBoardOrientation(${JSONObject.quote(boardOrientationSelection)})",
            null
        )
        broadcastUpdate(
            JSONObject()
                .put("state", "orientation-updated")
                .put("details", when (boardOrientationSelection) {
                    "white" -> "Orientación fijada: blancas abajo. Se resincronizará la posición antes de continuar."
                    "black" -> "Orientación fijada: negras abajo. Se resincronizará la posición antes de continuar."
                    else -> "Orientación automática activada. Se resincronizará la posición antes de continuar."
                })
                .put("boardOrientationSelection", boardOrientationSelection)
                .put("playerColorSelection", playerColorSelection)
                .put("playerColor", detectedPlayerColor ?: "")
        )
    }

    private fun stopCaptureResources() {
        discardPendingFrame()
        analysisIds.incrementAndGet()
        lastRequestedFen = null
        frameSequence.incrementAndGet()
        captureBusy.set(false)
        webViewReady = false
        if (searchInProgress.get()) {
            try { stockfishEngine?.stop() } catch (_: Exception) { }
        }
        try { virtualDisplay?.release() } catch (_: Exception) { }
        virtualDisplay = null
        try { imageReader?.setOnImageAvailableListener(null, null) } catch (_: Exception) { }
        try { imageReader?.close() } catch (_: Exception) { }
        imageReader = null
        val oldProjection = projection
        projection = null
        if (oldProjection != null) {
            try {
                if (projectionCallbackRegistered) oldProjection.unregisterCallback(projectionCallback)
            } catch (_: Exception) { }
            projectionCallbackRegistered = false
            try { oldProjection.stop() } catch (_: Exception) { }
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
        else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Chess Vision · Captura", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Estado de la sesión de captura local de Chess Vision."
                setShowBadge(false)
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 21, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 22, Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Chess Vision está leyendo la pantalla")
            .setContentText("Reconocimiento local; toca Detener para finalizar.")
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Detener captura", stop)
            .build()
    }

    companion object {
        const val ACTION_STOP = "com.chessvision.lab.action.STOP_CAPTURE"
        const val ACTION_LIVE_UPDATE = "com.chessvision.lab.action.LIVE_UPDATE"
        const val ACTION_SET_TURN = "com.chessvision.lab.action.SET_TURN"
        const val ACTION_SET_PLAYER_COLOR = "com.chessvision.lab.action.SET_PLAYER_COLOR"
        const val ACTION_SET_BOARD_ORIENTATION = "com.chessvision.lab.action.SET_BOARD_ORIENTATION"
        const val ACTION_RETRY_RECOGNIZER = "com.chessvision.lab.action.RETRY_RECOGNIZER"
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
        const val EXTRA_TURN = "side_to_move"
        const val EXTRA_PLAYER_COLOR = "player_color"
        const val EXTRA_BOARD_ORIENTATION = "board_orientation"
        const val EXTRA_PAYLOAD = "live_payload"
        private const val TAG = "ChessVision"
        private const val ASSET_HOST = "appassets.androidplatform.net"
        private const val CHANNEL_ID = "chess_vision_capture"
        private const val NOTIFICATION_ID = 4108
        private const val CAPTURE_INTERVAL_MS = 450L
        private const val MAX_FRAME_DIMENSION = 1_280
        private const val JPEG_QUALITY = 85
        private const val SEARCH_TIME_MS = 1_500L
        private const val RECOGNIZER_FRAME_TIMEOUT_MS = 20_000L
        private const val MAX_AUTOMATIC_RECOGNIZER_RESTARTS = 3
        private val ANALYZABLE_STATES = setOf("position", "turn-updated")
        private val UNTRUSTED_STATES = setOf(
            "stabilizing", "uncertain", "no-board", "resync-required", "invalid-position",
            "waiting-player-color", "orientation-updated", "recognizer-error", "recognizer-recovering", "recognizer-fatal-error",
            "capture-error", "capture-resize-error", "frame-error", "capture-stopped", "capture-content-hidden"
        )
    }

    private data class AnalysisRequest(val id: Long, val fen: String, val turn: String)
}
