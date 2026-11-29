package com.chessvision.lab

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.content.pm.ServiceInfo
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.min

/**
 * User-started native overlay. Receives state and analysis events from ScreenCaptureService;
 * window rendering stays independent from capture and engine work.
 */
class FloatingOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var bubbleView: View? = null
    private var panelView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var appOpsManager: AppOpsManager? = null
    private var panelWasVisibleBeforeConfigurationChange = false
    private var liveStateView: TextView? = null
    private var liveDetailView: TextView? = null
    private var liveMoveView: TextView? = null
    private var liveEvaluationView: TextView? = null
    private var livePvView: TextView? = null
    private var liveFenView: TextView? = null
    private var liveConfidenceView: TextView? = null
    private var turnButtonsContainer: LinearLayout? = null
    private var resyncHintView: TextView? = null
    private var recognizerRetryButton: TextView? = null
    private var livePlayerColorButton: TextView? = null
    private var livePlayerColorSelection = "auto"
    private var liveBoardOrientationButton: TextView? = null
    private var liveBoardOrientationSelection = "auto"
    private var liveReceiverRegistered = false
    private var lastAnalyzedFen: String? = null
    private var compactMove: String? = null
    private var compactStatus = "BUSCANDO TABLERO"
    private var compactOrigin: TextView? = null
    private var compactTarget: TextView? = null
    private var compactCaption: TextView? = null
    private var lastUiUpdate: JSONObject? = null
    private var lastBubbleX: Int? = null
    private var lastBubbleY: Int? = null

    private val liveUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ScreenCaptureService.ACTION_LIVE_UPDATE) return
            val raw = intent.getStringExtra(ScreenCaptureService.EXTRA_PAYLOAD) ?: return
            val data = try { JSONObject(raw) } catch (_: Exception) { return }
            renderLiveUpdate(data)
        }
    }

    private var bubbleDownRawX = 0f
    private var bubbleDownRawY = 0f
    private var bubbleStartX = 0
    private var bubbleStartY = 0
    private var bubbleMoved = false

    private var panelDownRawX = 0f
    private var panelDownRawY = 0f
    private var panelStartX = 0
    private var panelStartY = 0
    private var panelMoved = false

    private val overlayPermissionWatcher = AppOpsManager.OnOpChangedListener { _, changedPackage ->
        if (changedPackage == packageName || changedPackage == null) {
            if (!Settings.canDrawOverlays(this)) {
                android.os.Handler(mainLooper).post {
                    closeOverlayViews()
                    stopForegroundCompat()
                    stopSelf()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        try {
            val filter = IntentFilter(ScreenCaptureService.ACTION_LIVE_UPDATE)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(liveUpdateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(liveUpdateReceiver, filter)
            }
            liveReceiverRegistered = true
        } catch (_: Exception) {
            liveReceiverRegistered = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            appOpsManager = getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            try {
                appOpsManager?.startWatchingMode(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                    packageName,
                    overlayPermissionWatcher
                )
            } catch (_: Exception) {
                // The overlay itself is guarded before every add/update operation as a fallback.
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            closeOverlayViews()
            stopForegroundCompat()
            stopSelf(startId)
            return START_NOT_STICKY
        }

        // A visible notification and an explicit, user-initiated foreground service make
        // the lifetime of the floating utility understandable to Android and the user.
        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            closeOverlayViews()
            stopForegroundCompat()
            stopSelf(startId)
            return START_NOT_STICKY
        }

        if (bubbleView == null && panelView == null) showBubble()
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        panelWasVisibleBeforeConfigurationChange = panelView != null
        closeOverlayViews()
        if (Settings.canDrawOverlays(this)) {
            if (panelWasVisibleBeforeConfigurationChange) showPanel() else showBubble()
        } else {
            stopForegroundCompat()
            stopSelf()
        }
    }

    override fun onDestroy() {
        closeOverlayViews()
        try {
            appOpsManager?.stopWatchingMode(overlayPermissionWatcher)
        } catch (_: Exception) {
            // Watcher may not have registered on this OEM build.
        }
        appOpsManager = null
        if (liveReceiverRegistered) {
            try { unregisterReceiver(liveUpdateReceiver) } catch (_: Exception) { }
            liveReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun showBubble() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        removePanelOnly()
        if (bubbleView != null) return

        val bubbleWidth = dp(144)
        val bubbleHeight = dp(60)
        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(color("#362747"),color("#191421"))).apply {
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1),color("#D9AD69"))
            }
            elevation = dp(8).toFloat()
            isClickable = true
            isFocusable = false
        }
        val moves = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        compactOrigin = text("—", 20f, "#FFF1D6", true).apply {
            gravity = Gravity.CENTER
            background = rounded("#514063", dp(9))
            includeFontPadding = false
        }
        compactTarget = text("—", 20f, "#20182B", true).apply {
            gravity = Gravity.CENTER
            background = rounded("#E6BA76", dp(9))
            includeFontPadding = false
        }
        moves.addView(compactOrigin, linearParams(dp(46),dp(31)))
        moves.addView(text("→",17f,"#E6BA76",true).apply { gravity=Gravity.CENTER },linearParams(dp(23),dp(31)))
        moves.addView(compactTarget,linearParams(dp(54),dp(31)))
        bubble.addView(moves,linearParams(-1,dp(31)))
        compactCaption = text(compactStatus,9f,"#D2C3D8",true).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            includeFontPadding = false
        }
        bubble.addView(compactCaption,linearParams(-1,dp(15),top=dp(3)))
        val params = WindowManager.LayoutParams(
            bubbleWidth, bubbleHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = lastBubbleX ?: (resources.displayMetrics.widthPixels - bubbleWidth - dp(8)).coerceAtLeast(0)
            y = lastBubbleY ?: dp(80)
        }
        clampParams(params,bubble)
        bubble.setOnTouchListener { view, event -> handleBubbleTouch(view, event) }
        try {
            windowManager.addView(bubble, params)
            bubbleView = bubble
            bubbleParams = params
            refreshCompactMove()
            panelView = null
            panelParams = null
        } catch (_: WindowManager.BadTokenException) {
            stopSelf()
        } catch (_: SecurityException) {
            stopSelf()
        } catch (_: IllegalStateException) {
            stopSelf()
        }
    }

    private fun showPanel() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        removeBubbleOnly()
        if (panelView != null) return

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(12), dp(15), dp(13))
            background = rounded("#21192E", dp(20), "#8C7050", dp(1))
            elevation = dp(16).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = text("♞  VISION STUDIO", 14f, "#FFF1D6", true).apply {
            typeface = Typeface.create("serif", Typeface.BOLD)
            letterSpacing = 0.04f
        }
        val subtitle = text("ANÁLISIS LOCAL", 9f, "#E6BA76", true).apply {
            letterSpacing = 0.10f
        }
        titleColumn.addView(title)
        titleColumn.addView(subtitle, linearParams(-1, -2, top = dp(2)))
        header.addView(titleColumn, LinearLayout.LayoutParams(0, dp(43), 1f))

        val close = text("×", 27f, "#FFF1D6", false).apply {
            gravity = Gravity.CENTER
            background = rounded("#3C2E4D", dp(11))
            isClickable = true
            isFocusable = true
            contentDescription = "Contraer el panel a la burbuja"
            setOnClickListener { showBubble() }
        }
        header.addView(close, linearParams(dp(40), dp(40), left = dp(8)))
        root.addView(header, linearParams(-1, dp(44)))
        header.setOnTouchListener { _, event -> handlePanelDrag(event) }
        titleColumn.setOnTouchListener { _, event -> handlePanelDrag(event) }
        title.setOnTouchListener { _, event -> handlePanelDrag(event) }

        val separator = View(this).apply { setBackgroundColor(color("#66506F")) }
        root.addView(separator, linearParams(-1, dp(1), top = dp(8), bottom = dp(12)))

        val scroll = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(body, FrameLayout.LayoutParams(-1, -2))

        val status = text("●  CHESS VISION EN VIVO", 10f, "#E6BA76", true).apply {
            letterSpacing = 0.03f
            background = rounded("#45334F", dp(9))
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        body.addView(status, linearParams(-2, -2, bottom = dp(13)))

        body.addView(text("JUGADA Y EVALUACIÓN", 9f, "#B8A7C6", true),
            linearParams(-1, -2, bottom = dp(7)))

        val readCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), dp(11), dp(11), dp(11))
            background = rounded("#302540", dp(13), "#66506F", dp(1))
        }
        readCard.addView(text("ESTADO DEL TABLERO", 9f, "#B8A7C6", true),
            linearParams(-1, -2, bottom = dp(5)))
        liveStateView = text("Lectura no iniciada", 13f, "#E6BA76", true)
        readCard.addView(liveStateView, linearParams(-1, -2, bottom = dp(4)))
        liveDetailView = text("Concedé el permiso y comenzá la captura desde la aplicación.", 11f, "#D2C3D8", false)
        readCard.addView(liveDetailView, linearParams(-1, -2, bottom = dp(8)))
        liveMoveView = text("Mejor jugada: —", 16f, "#FFF1D6", true)
        readCard.addView(liveMoveView, linearParams(-1, -2, bottom = dp(4)))
        liveEvaluationView = text("Evaluación: —", 12f, "#E6BA76", true)
        readCard.addView(liveEvaluationView, linearParams(-1, -2, bottom = dp(4)))
        livePvView = text("Variante: —", 11f, "#D2C3D8", false)
        readCard.addView(livePvView, linearParams(-1, -2, bottom = dp(4)))
        body.addView(readCard, linearParams(-1, -2, bottom = dp(10)))

        livePlayerColorButton = panelButton(playerColorDescription(), primary = false) {
            cyclePlayerColor()
        }
        body.addView(livePlayerColorButton, linearParams(-1, dp(40), bottom = dp(8)))

        liveBoardOrientationButton = panelButton(boardOrientationDescription(), primary = false) {
            cycleBoardOrientation()
        }
        body.addView(liveBoardOrientationButton, linearParams(-1, dp(40), bottom = dp(8)))

        val turnButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        turnButtons.addView(panelButton("Mueven blancas", primary = false) { requestTurn("w") },
            LinearLayout.LayoutParams(0, dp(39), 1f).apply { rightMargin = dp(4) })
        turnButtons.addView(panelButton("Mueven negras", primary = false) { requestTurn("b") },
            LinearLayout.LayoutParams(0, dp(39), 1f).apply { leftMargin = dp(4) })
        turnButtons.visibility = View.GONE
        turnButtonsContainer = turnButtons
        body.addView(turnButtons, linearParams(-1, dp(42), bottom = dp(4)))

        resyncHintView = text("La lectura perdió sincronización. Elegí quién mueve para volver a validar la posición.", 10f, "#FFBE84", false)
        resyncHintView?.visibility = View.GONE
        body.addView(resyncHintView, linearParams(-1, -2, bottom = dp(8)))

        recognizerRetryButton = panelButton("Reintentar reconocimiento", primary = true) {
            requestRecognizerRetry()
        }.apply { visibility = View.GONE }
        body.addView(recognizerRetryButton, linearParams(-1, dp(40), bottom = dp(8)))

        body.addView(panelButton("Detener sesión", primary = false) { stopOverlay() },
            linearParams(-1, dp(40), bottom = dp(2)))
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val screenWidth = resources.displayMetrics.widthPixels
        val screenHeight = resources.displayMetrics.heightPixels
        val overlayWidth = min(dp(248), (screenWidth - dp(20)).coerceAtLeast(dp(220)))
        val overlayHeight = min(dp(250), (screenHeight - dp(72)).coerceAtLeast(dp(220)))
        val params = WindowManager.LayoutParams(
            overlayWidth,
            overlayHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenWidth - overlayWidth - dp(12)).coerceAtLeast(dp(8))
            y = (screenHeight - overlayHeight - dp(72)).coerceAtLeast(dp(48))
        }

        try {
            windowManager.addView(root, params)
            panelView = root
            panelParams = params
            bubbleView = null
            bubbleParams = null
            clampParams(params, root)
            windowManager.updateViewLayout(root, params)
            lastUiUpdate?.let { renderLiveUpdate(it) }
        } catch (_: WindowManager.BadTokenException) {
            stopSelf()
        } catch (_: SecurityException) {
            stopSelf()
        } catch (_: IllegalStateException) {
            stopSelf()
        }
    }

    private fun handleBubbleTouch(view: View, event: MotionEvent): Boolean {
        val params = bubbleParams ?: return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                bubbleDownRawX = event.rawX
                bubbleDownRawY = event.rawY
                bubbleStartX = params.x
                bubbleStartY = params.y
                bubbleMoved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - bubbleDownRawX
                val dy = event.rawY - bubbleDownRawY
                if (abs(dx) > dp(5) || abs(dy) > dp(5)) bubbleMoved = true
                if (bubbleMoved) {
                    params.x = bubbleStartX + dx.toInt()
                    params.y = bubbleStartY + dy.toInt()
                    clampParams(params, view)
                    safeUpdate(view, params)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    lastBubbleX=params.x; lastBubbleY=params.y
                    if (!bubbleMoved) showPanel()
                }
                return true
            }
        }
        return true
    }

    private fun handlePanelDrag(event: MotionEvent): Boolean {
        val view = panelView ?: return true
        val params = panelParams ?: return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                panelDownRawX = event.rawX
                panelDownRawY = event.rawY
                panelStartX = params.x
                panelStartY = params.y
                panelMoved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - panelDownRawX
                val dy = event.rawY - panelDownRawY
                if (abs(dx) > dp(5) || abs(dy) > dp(5)) panelMoved = true
                if (panelMoved) {
                    params.x = panelStartX + dx.toInt()
                    params.y = panelStartY + dy.toInt()
                    clampParams(params, view)
                    safeUpdate(view, params)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
        }
        return true
    }

    private fun clampParams(params: WindowManager.LayoutParams, view: View) {
        val displayWidth = resources.displayMetrics.widthPixels
        val displayHeight = resources.displayMetrics.heightPixels
        val viewWidth = if (view.width > 0) view.width else params.width.coerceAtLeast(0)
        val viewHeight = if (view.height > 0) view.height else params.height.coerceAtLeast(0)
        params.x = params.x.coerceIn(0, (displayWidth - viewWidth).coerceAtLeast(0))
        params.y = params.y.coerceIn(dp(24), (displayHeight - viewHeight - dp(24)).coerceAtLeast(dp(24)))
    }

    private fun safeUpdate(view: View, params: WindowManager.LayoutParams) {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Exception) {
            closeOverlayViews()
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun panelButton(title: String, primary: Boolean, action: () -> Unit): TextView =
        text(title, 12f, if (primary) "#15111F" else "#FFF1D6", true).apply {
            gravity = Gravity.CENTER
            background = rounded(
                if (primary) "#E6BA76" else "#302540",
                dp(12),
                if (primary) "#E6BA76" else "#765B80",
                dp(1)
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }

    private fun text(value: String, size: Float, hex: String, bold: Boolean): TextView = TextView(this).apply {
        this.text = value
        textSize = size
        setTextColor(color(hex))
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        includeFontPadding = true
        setLineSpacing(dp(2).toFloat(), 1f)
    }

    private fun rounded(fill: String, radius: Int, stroke: String? = null, strokeWidth: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius.toFloat()
            setColor(color(fill))
            if (stroke != null && strokeWidth > 0) setStroke(strokeWidth, color(stroke))
        }

    private fun linearParams(
        width: Int,
        height: Int,
        left: Int = 0,
        top: Int = 0,
        right: Int = 0,
        bottom: Int = 0
    ): LinearLayout.LayoutParams = LinearLayout.LayoutParams(width, height).apply {
        setMargins(left, top, right, bottom)
    }

    private fun stopOverlay() {
        try { stopService(Intent(this, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP)) } catch (_: Exception) { }
        closeOverlayViews()
        stopForegroundCompat()
        stopSelf()
    }

    private fun requestTurn(turn: String) {
        val intent = Intent(ScreenCaptureService.ACTION_SET_TURN)
            .setPackage(packageName)
            .putExtra(ScreenCaptureService.EXTRA_TURN, turn)
        sendBroadcast(intent)
    }

    private fun requestRecognizerRetry() {
        sendBroadcast(
            Intent(ScreenCaptureService.ACTION_RETRY_RECOGNIZER)
                .setPackage(packageName)
        )
    }

    private fun cyclePlayerColor() {
        livePlayerColorSelection = when (livePlayerColorSelection) {
            "auto" -> "w"
            "w" -> "b"
            else -> "auto"
        }
        livePlayerColorButton?.text = playerColorDescription()
        sendBroadcast(
            Intent(ScreenCaptureService.ACTION_SET_PLAYER_COLOR)
                .setPackage(packageName)
                .putExtra(ScreenCaptureService.EXTRA_PLAYER_COLOR, livePlayerColorSelection)
        )
    }

    private fun playerColorDescription(): String = when (livePlayerColorSelection) {
        "w" -> "Tu color: blancas ♙ · tocar para cambiar"
        "b" -> "Tu color: negras ♟ · tocar para cambiar"
        else -> "Tu color: automático · tocar para cambiar"
    }

    private fun cycleBoardOrientation() {
        liveBoardOrientationSelection = when (liveBoardOrientationSelection) {
            "auto" -> "white"
            "white" -> "black"
            else -> "auto"
        }
        liveBoardOrientationButton?.text = boardOrientationDescription()
        sendBroadcast(
            Intent(ScreenCaptureService.ACTION_SET_BOARD_ORIENTATION)
                .setPackage(packageName)
                .putExtra(ScreenCaptureService.EXTRA_BOARD_ORIENTATION, liveBoardOrientationSelection)
        )
    }

    private fun boardOrientationDescription(): String = when (liveBoardOrientationSelection) {
        "white" -> "Tablero: blancas abajo · tocar para cambiar"
        "black" -> "Tablero: negras abajo · tocar para cambiar"
        else -> "Tablero: orientación automática · tocar para cambiar"
    }

    private fun renderLiveUpdate(data: JSONObject) {
        val state = data.optString("state", "unknown")
        val details = data.optString("details", "")
        val selection = data.optString("playerColorSelection", livePlayerColorSelection)
        livePlayerColorSelection = when (selection) {
            "w" -> "w"
            "b" -> "b"
            else -> "auto"
        }
        livePlayerColorButton?.text = playerColorDescription()
        val reportedOrientation = data.optString("boardOrientationSelection", liveBoardOrientationSelection)
        liveBoardOrientationSelection = when (reportedOrientation) {
            "white" -> "white"
            "black" -> "black"
            else -> "auto"
        }
        liveBoardOrientationButton?.text = boardOrientationDescription()
        val incomingFen = data.optString("fen", "")
        val isNewUnanalyzedPosition =
            state in setOf("position", "turn-updated") && incomingFen.isNotBlank() && incomingFen != lastAnalyzedFen
        if (state == "analysis-ready" && incomingFen.isNotBlank()) {
            lastAnalyzedFen = incomingFen
        }
        if (state in setOf("stabilizing", "uncertain", "no-board", "resync-required", "invalid-position",
                "waiting-player-turn", "waiting-player-color", "engine-error", "turn-confirmation", "player-color-updated", "orientation-updated", "recognizer-error", "recognizer-recovering", "recognizer-fatal-error", "capture-error",
                "capture-resize-error", "frame-error", "capture-stopped", "capture-content-hidden")) {
            lastAnalyzedFen = null
        }
        val validMove = data.optString("bestMove").trim().lowercase()
        val movePattern = Regex("^[a-h][1-8][a-h][1-8][qrbn]?$")
        if (state == "analysis-ready") {
            compactMove = validMove.takeIf { movePattern.matches(it) }
            compactStatus = if (compactMove != null) "TU JUGADA" else "SIN JUGADA"
        } else if (state != "position" || isNewUnanalyzedPosition || compactMove == null) {
            compactMove = null
            compactStatus = when (state) {
                "waiting-player-turn" -> "TURNO RIVAL"
                "waiting-player-color" -> "CONFIRMÁ COLOR"
                "resync-required", "turn-confirmation", "invalid-position" -> "SINCRONIZAR"
                "position", "turn-updated" -> "CALCULANDO"
                "capture-stopped" -> "DETENIDO"
                "capture-content-hidden" -> "EN PAUSA"
                else -> if (state.contains("error")) "REVISAR" else "LEYENDO TABLERO"
            }
        }
        if (!(state == "position" && !isNewUnanalyzedPosition && compactMove != null)) {
            lastUiUpdate = JSONObject(data.toString())
        }
        refreshCompactMove()
        val stateLabel = when (state) {
            "capture-active" -> "CAPTURA ACTIVA"
            "capture-content-hidden" -> "APP CAPTURADA OCULTA"
            "recognizer-loaded", "recognizer-loading" -> "CARGANDO RECONOCIMIENTO"
            "recognizer-ready" -> "RECONOCEDOR LISTO"
            "recognizer-recovering" -> "RECUPERANDO RECONOCIMIENTO"
            "stabilizing" -> "CONFIRMANDO TABLERO"
            "position" -> "POSICIÓN SINCRONIZADA"
            "turn-updated", "turn-confirmation" -> "TURNO CONFIRMADO"
            "analysis-ready" -> "STOCKFISH · ANÁLISIS LISTO"
            "waiting-player-turn" -> "ESPERANDO TU TURNO"
            "waiting-player-color" -> "CONFIRMÁ TU COLOR"
            "player-color-updated" -> "COLOR DEL JUGADOR ACTUALIZADO"
            "orientation-updated" -> "ORIENTACIÓN CAMBIADA · RESINCRONIZÁ"
            "uncertain" -> "LECTURA INCIERTA"
            "no-board" -> "BUSCANDO TABLERO"
            "resync-required" -> "HACE FALTA SINCRONIZAR"
            "invalid-position" -> "POSICIÓN NO VÁLIDA"
            "engine-error", "recognizer-error", "recognizer-fatal-error", "capture-error", "capture-resize-error", "frame-error" -> "ERROR DE MÓDULO"
            "capture-stopped" -> "CAPTURA DETENIDA"
            else -> state.uppercase()
        }
        liveStateView?.text = stateLabel
        val needsResync = state == "resync-required" || state == "invalid-position"
        turnButtonsContainer?.visibility = if (needsResync) View.VISIBLE else View.GONE
        resyncHintView?.visibility = if (needsResync) View.VISIBLE else View.GONE
        liveStateView?.setTextColor(if (state in setOf("analysis-ready", "position", "turn-updated", "player-color-updated", "capture-active", "recognizer-ready")) color("#E6BA76") else if (state.contains("error") || state == "recognizer-recovering" || state in setOf("uncertain", "resync-required", "invalid-position", "waiting-player-color", "orientation-updated")) color("#FFBE84") else color("#FFF1D6"))
        recognizerRetryButton?.visibility = if (state in setOf("recognizer-error", "recognizer-recovering", "recognizer-fatal-error", "frame-error")) View.VISIBLE else View.GONE
        if (details.isNotBlank()) liveDetailView?.text = details

        if (isNewUnanalyzedPosition || state in setOf("stabilizing", "uncertain", "no-board", "resync-required", "invalid-position", "waiting-player-turn", "waiting-player-color", "engine-error", "turn-confirmation", "player-color-updated", "orientation-updated", "recognizer-error", "recognizer-recovering", "recognizer-fatal-error", "capture-error", "capture-resize-error", "frame-error", "capture-stopped", "capture-content-hidden")) {
            liveMoveView?.text = "Mejor jugada: —"
            liveEvaluationView?.text = "Evaluación: —"
            livePvView?.text = "Variante: —"
        }
        if (state == "analysis-ready" && movePattern.matches(validMove)) {
            liveMoveView?.text = "Mejor jugada: ${formatUciMove(data.optString("bestMove", "—"))}"
            liveEvaluationView?.text = "Evaluación: ${data.optString("evaluation", "—")}"
            livePvView?.text = "Variante: ${formatVariation(data.optString("pv", "—"))} · profundidad ${data.optInt("depth", 0)}"
        }
        if (data.has("meanConfidence")) {
            val confidence = (data.optDouble("meanConfidence", 0.0) * 100.0).coerceIn(0.0, 100.0)
            val minimum = (data.optDouble("minConfidence", 0.0) * 100.0).coerceIn(0.0, 100.0)
            liveConfidenceView?.text = "Confianza visual: ${confidence.toInt()}% media · ${minimum.toInt()}% mínima"
        }
        val fen = data.optString("fen", "")
        if (fen.isNotBlank()) {
            val placement = fen.substringBefore(' ')
            val movingSide = if (data.optString("turn") == "b") "negras" else "blancas"
            val playerSide = when (data.optString("playerColor")) {
                "w" -> "blancas"
                "b" -> "negras"
                else -> "detectando"
            }
            liveFenView?.text = "Turno: $movingSide · vos: $playerSide · piezas: ${placement.count { it.isLetter() }}"
        } else if (state == "resync-required") {
            liveFenView?.text = "Posición no confiable: confirma el turno para resincronizar."
            liveMoveView?.text = "Mejor jugada: esperando resincronización"
        } else if (state == "capture-content-hidden") {
            liveFenView?.text = "La app compartida no está visible; esperando que vuelva."
        }
        if (state == "capture-stopped") {
            liveMoveView?.text = "Mejor jugada: —"
            liveEvaluationView?.text = "Evaluación: —"
            livePvView?.text = "Variante: —"
        }
    }

    private fun refreshCompactMove() {
        val move = compactMove
        compactOrigin?.text = move?.take(2) ?: "—"
        compactTarget?.text = if (move == null) "—" else move.substring(2,4) +
            (if (move.length == 5) "=" + move.last().uppercaseChar() else "")
        compactTarget?.textSize = if (move?.length == 5) 13f else 20f
        compactCaption?.text = compactStatus
        bubbleView?.contentDescription = if (move == null) compactStatus else "Mover " + formatUciMove(move)
    }

    private fun formatUciMove(raw: String): String {
        val move = raw.trim()
        val match = Regex("^([a-h][1-8])([a-h][1-8])([qrbnQRBN]?)$").matchEntire(move) ?: return move
        val promotion = match.groupValues[3].let { if (it.isEmpty()) "" else "=${it.uppercase()}" }
        return "${match.groupValues[1]} → ${match.groupValues[2]}$promotion"
    }

    private fun formatVariation(raw: String): String =
        raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(8).joinToString(" · ") { formatUciMove(it) }

    private fun closeOverlayViews() {
        removePanelOnly()
        removeBubbleOnly()
    }

    private fun removePanelOnly() {
        val existing = panelView
        panelView = null
        panelParams = null
        if (existing != null) {
            try {
                windowManager.removeView(existing)
            } catch (_: Exception) {
                // The OS may already have removed an overlay after a permission change.
            }
        }
    }

    private fun removeBubbleOnly() {
        val existing = bubbleView
        bubbleView = null
        bubbleParams = null
        compactOrigin = null; compactTarget = null; compactCaption = null
        if (existing != null) {
            try {
                windowManager.removeView(existing)
            } catch (_: Exception) {
                // The OS may already have removed an overlay after a permission change.
            }
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Chess Vision Lab",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Indica cuándo la ventana flotante de prueba está activa."
                setShowBadge(false)
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPendingIntent = PendingIntent.getActivity(
            this, 1, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, FloatingOverlayService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this, 2, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Chess Vision Lab está activa")
            .setContentText("La burbuja flotante de prueba está en ejecución.")
            .setContentIntent(openPendingIntent)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Detener", stopPendingIntent)
            .build()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
    private fun color(hex: String): Int = Color.parseColor(hex)

    companion object {
        const val ACTION_STOP = "com.chessvision.lab.action.STOP_OVERLAY"
        private const val CHANNEL_ID = "chess_vision_overlay_lab"
        private const val NOTIFICATION_ID = 4107
    }
}
