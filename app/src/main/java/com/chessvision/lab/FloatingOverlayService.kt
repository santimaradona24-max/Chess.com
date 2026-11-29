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
    private val guide = MoveGuide()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("chess_vision", MODE_PRIVATE) }
    private var moveLabel: TextView? = null
    private var arrow: View? = null
    private val endPulse = Runnable { removeArrow() }
    private var livePlayerColorSelection = "auto"

    private var liveReceiverRegistered = false

    private val liveUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ScreenCaptureService.ACTION_LIVE_UPDATE) return
            val raw = intent.getStringExtra(ScreenCaptureService.EXTRA_PAYLOAD) ?: return
            val data = try { JSONObject(raw) } catch (_: Exception) { return }
            renderLiveUpdate(data)
        }
    }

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
            stopOverlay()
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
        closeOverlayViews()
        guide.clear("Leyendo…")
        if (Settings.canDrawOverlays(this)) showBubble() else stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        closeOverlayViews()
        runCatching { appOpsManager?.stopWatchingMode(overlayPermissionWatcher) }
        if (liveReceiverRegistered) runCatching { unregisterReceiver(liveUpdateReceiver) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun overlayParams(w: Int, h: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.LEFT }

    private fun addWindow(view: View, params: WindowManager.LayoutParams): Boolean {
        return try { windowManager.addView(view, params); true }
        catch (_: RuntimeException) { false }
    }

    private fun badgeSize(): Int = dp(if (resources.configuration.fontScale > 1.2f) 158 else 136)

    private fun showBubble() {
        removePanelOnly()
        if (bubbleView != null || !Settings.canDrawOverlays(this)) return
        val w = badgeSize().coerceAtMost(resources.displayMetrics.widthPixels)
        val h = dp(44)
        val chip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(3), dp(7), dp(3))
            background = AmberStyle.enamel(this@FloatingOverlayService, 22)
            elevation = dp(3).toFloat()
            isClickable = true; isFocusable = true
        }
        val crest = android.widget.ImageView(this).apply {
            setImageResource(R.drawable.knight_medallion)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        chip.addView(crest, LinearLayout.LayoutParams(dp(29), dp(29)))
        moveLabel = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(color("#FFF2D4"))
            typeface = resources.getFont(R.font.amber_display)
            setSingleLine(true); includeFontPadding = false
            setAutoSizeTextTypeUniformWithConfiguration(10, 19, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        chip.addView(moveLabel, LinearLayout.LayoutParams(0, -1, 1f))
        val params = overlayParams(w, h)
        val maxX = (resources.displayMetrics.widthPixels - w).coerceAtLeast(0)
        val maxY = (resources.displayMetrics.heightPixels - h).coerceAtLeast(0)
        val slot = resources.configuration.orientation
        params.x = (prefs.getFloat("chip_x_$slot", .96f) * maxX).toInt()
        params.y = (prefs.getFloat("chip_y_$slot", .025f) * maxY).toInt()
        if (!addWindow(chip, params)) { stopSelf(); return }
        bubbleView = chip; bubbleParams = params
        chip.setOnClickListener {
            if (guide.move != null) showTrajectory(true) else showPanel()
        }
        chip.setOnLongClickListener { showPanel(); true }
        setupDrag(chip, params, maxX, maxY, slot)
        renderBadge()
    }

    private fun setupDrag(chip: View, params: WindowManager.LayoutParams, maxX: Int, maxY: Int, slot: Int) {
        val slop = android.view.ViewConfiguration.get(this).scaledTouchSlop
        var x = 0f; var y = 0f; var px = 0; var py = 0; var dragged = false; var held = false
        val longPress = Runnable { if (chip.isAttachedToWindow) { held = true; chip.performLongClick() } }
        chip.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x = event.rawX; y = event.rawY; px = params.x; py = params.y
                    dragged = false; held = false
                    handler.postDelayed(longPress, android.view.ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - x; val dy = event.rawY - y
                    if (!held && (abs(dx) > slop || abs(dy) > slop)) {
                        dragged = true; handler.removeCallbacks(longPress)
                        params.x = (px + dx.toInt()).coerceIn(0, maxX)
                        params.y = (py + dy.toInt()).coerceIn(0, maxY)
                        if (chip.isAttachedToWindow) runCatching { windowManager.updateViewLayout(chip, params) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPress)
                    if (dragged) prefs.edit().putFloat("chip_x_$slot", params.x / maxX.coerceAtLeast(1).toFloat())
                        .putFloat("chip_y_$slot", params.y / maxY.coerceAtLeast(1).toFloat()).apply()
                    else if (!held && event.actionMasked == MotionEvent.ACTION_UP) chip.performClick()
                }
            }
            true
        }
    }

    private fun showPanel() {
        if (!Settings.canDrawOverlays(this)) return
        val anchor = bubbleParams ?: panelParams ?: return
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(5), dp(6), dp(5))
            background = AmberStyle.enamel(this@FloatingOverlayService, 15)
        }
        fun action(title: String, run: () -> Unit) {
            val item = TextView(this).apply {
                text = title; typeface = resources.getFont(R.font.amber_text); textSize = 14f; setTextColor(color("#FFF2D4")); gravity = Gravity.CENTER
                isFocusable = true; setOnClickListener { run() }
            }
            panel.addView(item, LinearLayout.LayoutParams(-1, dp(38)))
        }
        action("Volver a la jugada") { showBubble() }
        when (guide.state) {
            "resync-required", "invalid-position" -> {
                action("Mueven blancas") { requestTurn("w"); showBubble() }
                action("Mueven negras") { requestTurn("b"); showBubble() }
            }
            "recognizer-error", "recognizer-recovering", "recognizer-fatal-error", "frame-error" ->
                action("Reintentar lectura") {
                    sendBroadcast(Intent(ScreenCaptureService.ACTION_RETRY_RECOGNIZER).setPackage(packageName)); showBubble()
                }
            else -> {
                action("Mi color · " + when (livePlayerColorSelection) { "w" -> "Blancas"; "b" -> "Negras"; else -> "Auto" }) {
                    val next = when (livePlayerColorSelection) { "auto" -> "w"; "w" -> "b"; else -> "auto" }
                    livePlayerColorSelection = next
                    prefs.edit().putString("player_color_selection", next).apply()
                    sendBroadcast(Intent(ScreenCaptureService.ACTION_SET_PLAYER_COLOR).setPackage(packageName)
                        .putExtra(ScreenCaptureService.EXTRA_PLAYER_COLOR, next))
                    showPanel()
                }
            }
        }
        action("Ajustes de la sesión") {
            showBubble()
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        action("Detener sesión") { stopOverlay() }
        val w = min(dp(188), resources.displayMetrics.widthPixels)
        val h = min(dp(10 + panel.childCount * 38), resources.displayMetrics.heightPixels)
        val params = overlayParams(w, h).also {
            it.x = anchor.x.coerceIn(0, (resources.displayMetrics.widthPixels-w).coerceAtLeast(0))
            it.y = anchor.y.coerceIn(0, (resources.displayMetrics.heightPixels-h).coerceAtLeast(0))
        }
        removeArrow()
        if (!addWindow(panel, params)) return
        removePanelOnly(); removeBubbleOnly()
        panelView = panel; panelParams = params
    }

    private fun requestTurn(turn: String) {
        prefs.edit().putString("side_to_move", turn).apply()
        sendBroadcast(Intent(ScreenCaptureService.ACTION_SET_TURN).setPackage(packageName)
            .putExtra(ScreenCaptureService.EXTRA_TURN, turn))
    }

    private fun stopOverlay() {
        stopService(Intent(this, ScreenCaptureService::class.java))
        closeOverlayViews(); stopForegroundCompat(); stopSelf()
    }

    private fun renderBadge() {
        if (moveLabel?.text?.toString() != guide.label) moveLabel?.text = guide.label
        bubbleView?.contentDescription = guide.move?.spoken ?: guide.label
    }

    private fun renderLiveUpdate(data: JSONObject) {
        val before = guide.move
        val oldBoard = guide.board
        guide.accept(data)
        if (data.has("playerColorSelection")) livePlayerColorSelection = data.optString("playerColorSelection", "auto")
        if (before != guide.move || oldBoard != guide.board) removeArrow()
        renderBadge()
        if (guide.move != null && guide.move != before && prefs.getBoolean("automatic_arrow", false) && panelView == null) showTrajectory(false)
        if (data.optString("state") == "capture-stopped") { closeOverlayViews(); stopForegroundCompat(); stopSelf() }
    }

    private fun viewports(): List<PixelArea> {
        if (Build.VERSION.SDK_INT >= 30) {
            val metrics = windowManager.maximumWindowMetrics
            val bounds = metrics.bounds
            val full = PixelArea(bounds.left, bounds.top, bounds.right, bounds.bottom)
            val types = android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout()
            val candidates = mutableListOf(full)
            for (ins in listOf(metrics.windowInsets.getInsets(types), metrics.windowInsets.getInsetsIgnoringVisibility(types))) {
                for (top in listOf(0, ins.top)) for (bottom in listOf(0, ins.bottom)) {
                    for (left in listOf(0, ins.left)) for (right in listOf(0, ins.right)) {
                        candidates += PixelArea(full.left+left, full.top+top, full.right-right, full.bottom-bottom)
                    }
                }
            }
            return candidates
        }
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        return listOf(PixelArea(0, 0, metrics.widthPixels, metrics.heightPixels))
    }

    private fun showTrajectory(manual: Boolean) {
        val choice = guide.move ?: return
        val board = guide.board
        val area = board?.viewport(viewports())
        if (board == null || area == null) {
            if (manual) Toast.makeText(this, "Usá las casillas de la ficha en esta vista.", Toast.LENGTH_SHORT).show()
            return
        }
        if (arrow != null) return
        val from = board.point(choice.from, area); val to = board.point(choice.to, area)
        val view = TrajectoryView(this, from, to, area.width * (board.right-board.left)/8f)
        val params = overlayParams(-1,-1).apply {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            val limit = if (Build.VERSION.SDK_INT >= 31)
                getSystemService(android.hardware.input.InputManager::class.java).maximumObscuringOpacityForTouch else .8f
            alpha = min(.68f, limit * .9f)
        }
        GuidePulse.start()
        if (!addWindow(view, params)) { GuidePulse.end(); return }
        arrow = view
        handler.postDelayed(endPulse, 900)
    }

    private fun removeArrow() {
        val existing = arrow ?: return
        handler.removeCallbacks(endPulse)
        runCatching { windowManager.removeViewImmediate(existing) }
        arrow = null
        GuidePulse.end()
    }

    private fun closeOverlayViews() { removeArrow(); removePanelOnly(); removeBubbleOnly() }
    private fun removePanelOnly() {
        panelView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        panelView = null; panelParams = null
    }
    private fun removeBubbleOnly() {
        bubbleView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        bubbleView = null; bubbleParams = null; moveLabel = null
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
                "Chess Vision Ámbar",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Indica cuándo la guía de jugadas está activa."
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
            .setSmallIcon(R.drawable.ic_guide_notification)
            .setContentTitle("Guía de Chess Vision activa")
            .setContentText("Tocá la jugada para ver su recorrido.")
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
