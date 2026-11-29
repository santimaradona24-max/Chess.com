package com.chessvision.lab

import android.app.Activity
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.graphics.drawable.GradientDrawable
import org.json.JSONObject

/**
 * One-button session launcher.
 *
 * Consent is always requested through Android. On Android versions that support
 * app-only capture, selecting Chess.com can launch Chess.com directly while the
 * foreground capture and overlay services remain alive.
 */
class MainActivity : Activity() {
    private lateinit var statusValue: TextView
    private lateinit var statusDetail: TextView
    private lateinit var primaryButton: TextView
    private lateinit var sideButton: TextView
    private lateinit var playerColorButton: TextView
    private lateinit var boardOrientationButton: TextView

    private var selectedTurn = "w"
    private var selectedPlayerColor = "auto"
    private var selectedBoardOrientation = "auto"
    private var captureReceiverRegistered = false
    private var captureRequestInFlight = false
    private var startingCaptureFlow = false

    private val prefs by lazy { getSharedPreferences(PREFS_NAME, MODE_PRIVATE) }

    private val captureReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ScreenCaptureService.ACTION_LIVE_UPDATE) return
            val raw = intent.getStringExtra(ScreenCaptureService.EXTRA_PAYLOAD) ?: return
            val data = try { JSONObject(raw) } catch (_: Exception) { return }
            val state = data.optString("state", "unknown")
            val details = data.optString("details", "")
            val reportedColorSelection = data.optString("playerColorSelection")
            if (reportedColorSelection in setOf("auto", "w", "b")) {
                selectedPlayerColor = reportedColorSelection
                prefs.edit().putString(KEY_PLAYER_COLOR, selectedPlayerColor).apply()
                if (::playerColorButton.isInitialized) {
                    playerColorButton.text = playerColorDescription()
                }
            }
            val reportedOrientation = data.optString("boardOrientationSelection")
            if (reportedOrientation in setOf("auto", "white", "black")) {
                selectedBoardOrientation = reportedOrientation
                prefs.edit().putString(KEY_BOARD_ORIENTATION, selectedBoardOrientation).apply()
                if (::boardOrientationButton.isInitialized) {
                    boardOrientationButton.text = boardOrientationDescription()
                }
            }
            prefs.edit()
                .putString(KEY_LAST_STATE, state)
                .putString(KEY_LAST_DETAILS, details)
                .apply()
            renderCaptureState(state, details, data.optString("bestMove"))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(57, 34, 41)
        window.navigationBarColor = Color.rgb(57, 34, 41)
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        else @Suppress("DEPRECATION") run { window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION }

        selectedTurn = prefs.getString(KEY_SIDE_TO_MOVE, "w") ?: "w"
        selectedPlayerColor = prefs.getString(KEY_PLAYER_COLOR, "auto") ?: "auto"
        selectedBoardOrientation = prefs.getString(KEY_BOARD_ORIENTATION, "auto") ?: "auto"
        setContentView(buildScreen())
        try {
            val filter = IntentFilter(ScreenCaptureService.ACTION_LIVE_UPDATE)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(captureReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(captureReceiver, filter)
            }
            captureReceiverRegistered = true
        } catch (_: Exception) {
            captureReceiverRegistered = false
        }
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        if (!::statusValue.isInitialized) return

        // Returning from Android's overlay settings completes the original Start
        // action automatically, so the user does not have to hunt for Start again.
        if (prefs.getBoolean(KEY_PENDING_START, false)) {
            prefs.edit().remove(KEY_PENDING_START).apply()
            if (Settings.canDrawOverlays(this)) {
                statusValue.text = "Preparando Chess.com"
                statusDetail.text = "Android abrirá el selector de captura. Elegí Chess.com para seguir jugando."
                window.decorView.post { startCaptureFlow() }
                return
            }
            statusValue.text = "Falta el permiso de superposición"
            statusDetail.text = "Activá “Mostrar sobre otras aplicaciones” y volvé a tocar Activar."
            updatePrimaryButton()
            return
        }
        refreshStatus()
    }

    override fun onDestroy() {
        if (captureReceiverRegistered) {
            try { unregisterReceiver(captureReceiver) } catch (_: Exception) { }
            captureReceiverRegistered = false
        }
        super.onDestroy()
    }

    private fun buildScreen(): View {
        val scroll = ScrollView(this).apply {
            isFillViewport = true; setBackgroundColor(color("#F5ECDC"))
            isVerticalScrollBarEnabled = false
        }
        scroll.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
        val canvas = FrameLayout(this)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        val maxWidth = minOf(resources.displayMetrics.widthPixels, dp(548))
        canvas.addView(sheet, FrameLayout.LayoutParams(maxWidth, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        scroll.addView(canvas)
        val cover = FrameLayout(this).apply {
            background = rounded("#302027", dp(18)); clipToOutline = true
        }
        cover.addView(AmberCrest(this), FrameLayout.LayoutParams(-1, -1))
        val masthead = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(17), 0, dp(9), 0)
        }
        masthead.addView(label("CHESS VISION", 13f, color("#F0CF98"), false).apply { letterSpacing = .15f })
        masthead.addView(label("Ámbar", 47f, color("#FFF1D9"), true))
        cover.addView(masthead, FrameLayout.LayoutParams(-2, -1))
        sheet.addView(cover, marginParams(-1, dp(132), 0, 0, 0, 17))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(15))
            background = rounded("#FFF9EF", dp(14), "#D3BDA3", dp(1))
        }
        statusValue = label("Listo para jugar", 23f, color("#34202A"), true)
        statusDetail = label("", 15f, color("#6C5249"), false)
        card.addView(statusValue); card.addView(statusDetail, marginParams(-1, -2, 0, 3, 0, 0))
        primaryButton = actionButton("Activar guía", true) { onPrimaryAction() }
        card.addView(primaryButton, marginParams(-1, dp(52), 0, dp(14), 0, 0))
        sheet.addView(card, marginParams(-1, -2, 0, 0, 0, dp(16)))

        fun section(title: String, body: LinearLayout) {
            val toggle = actionButton("$title   ＋", false) {}
            toggle.setOnClickListener {
                val open = body.visibility != View.VISIBLE
                body.visibility = if (open) View.VISIBLE else View.GONE
                toggle.text = if (open) "$title   −" else "$title   ＋"
            }
            sheet.addView(toggle, marginParams(-1, dp(46), 0, 0, 0, dp(6)))
            body.visibility = View.GONE
            sheet.addView(body, marginParams(-1, -2, 0, 0, 0, dp(8)))
        }
        val settings = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun option(title: String, callback: (TextView) -> Unit): TextView {
            val button = actionButton(title, false) {}
            button.setOnClickListener { callback(button) }
            settings.addView(button, marginParams(-1, dp(46), 0, 0, 0, dp(4)))
            return button
        }
        fun arrowLabel() = if (prefs.getBoolean("automatic_arrow", false)) "Flecha · En cada jugada" else "Flecha · Al tocar la ficha"
        option(arrowLabel()) { button ->
            prefs.edit().putBoolean("automatic_arrow", !prefs.getBoolean("automatic_arrow", false)).apply()
            button.text = arrowLabel()
        }
        playerColorButton = option(playerColorDescription()) {
            selectedPlayerColor = when(selectedPlayerColor) { "auto" -> "w"; "w" -> "b"; else -> "auto" }
            prefs.edit().putString(KEY_PLAYER_COLOR, selectedPlayerColor).apply(); it.text = playerColorDescription()
            if (isCaptureServiceRunning()) requestPlayerColor(selectedPlayerColor)
        }
        boardOrientationButton = option(boardOrientationDescription()) {
            selectedBoardOrientation = when(selectedBoardOrientation) { "auto" -> "white"; "white" -> "black"; else -> "auto" }
            prefs.edit().putString(KEY_BOARD_ORIENTATION, selectedBoardOrientation).apply(); it.text = boardOrientationDescription()
            if (isCaptureServiceRunning()) requestBoardOrientation(selectedBoardOrientation)
        }
        sideButton = option(turnDescription()) {
            selectedTurn = if (selectedTurn == "w") "b" else "w"
            prefs.edit().putString(KEY_SIDE_TO_MOVE, selectedTurn).apply(); it.text = turnDescription()
            if (isCaptureServiceRunning()) requestTurn(selectedTurn)
        }
        section("Ajustes de partida", settings)

        val reports = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        reports.addView(actionButton("Ver informe", false) {
            val report = TextView(this).apply {
                text = SessionDiagnostics.read(this@MainActivity); setTextIsSelectable(true); textSize = 12f
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }
            android.app.AlertDialog.Builder(this).setTitle("Informe de sesión")
                .setView(ScrollView(this).apply { addView(report) }).setPositiveButton("Cerrar", null).show()
        }, marginParams(-1, dp(46), 0, 0, 0, dp(4)))
        reports.addView(actionButton("Copiar informe completo", false) {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Chess Vision", SessionDiagnostics.read(this)))
            Toast.makeText(this, "Informe copiado", Toast.LENGTH_SHORT).show()
        }, marginParams(-1, dp(46), 0, 0, 0, 0))
        section("Diagnóstico", reports)
        return scroll
    }

    private fun onPrimaryAction() {
        if (captureRequestInFlight || startingCaptureFlow) return
        if (isCaptureServiceRunning()) {
            stopSession()
            return
        }
        preparePermissions()
    }

    private fun preparePermissions() {
        if (!Settings.canDrawOverlays(this)) {
            prefs.edit().putBoolean(KEY_PENDING_START, true).apply()
            try {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                )
            } catch (_: Exception) {
                prefs.edit().remove(KEY_PENDING_START).apply()
                setStatus("No se pudieron abrir los permisos", "Abrí los ajustes de Android y habilitá el permiso de superposición manualmente.")
            }
            return
        }
        startCaptureFlow()
    }

    private fun startCaptureFlow() {
        if (captureRequestInFlight || startingCaptureFlow) return
        if (isCaptureServiceRunning()) {
            refreshStatus()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            onPrimaryAction()
            return
        }

        startingCaptureFlow = true
        statusValue.text = "Solicitando permiso de captura"
        statusDetail.text = "Confirmá la solicitud de Android. Si elegís Chess.com, el sistema la abrirá para jugar."
        updatePrimaryButton()
        try {
            if (!isOverlayServiceRunning()) {
                val overlayIntent = Intent(this, FloatingOverlayService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(overlayIntent)
                else startService(overlayIntent)
            }
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            captureRequestInFlight = true
            startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_SCREEN_CAPTURE)
        } catch (error: Exception) {
            startingCaptureFlow = false
            captureRequestInFlight = false
            try { stopService(Intent(this, FloatingOverlayService::class.java).setAction(FloatingOverlayService.ACTION_STOP)) } catch (_: Exception) { }
            setStatus("No se pudo iniciar la captura", error.message ?: error.javaClass.simpleName)
            updatePrimaryButton()
        }
    }

    @Deprecated("MediaProjection result is retained for compatibility with the Android system picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SCREEN_CAPTURE) return
        captureRequestInFlight = false
        startingCaptureFlow = false

        if (resultCode != Activity.RESULT_OK || data == null) {
            try { stopService(Intent(this, FloatingOverlayService::class.java).setAction(FloatingOverlayService.ACTION_STOP)) } catch (_: Exception) { }
            setStatus("Captura cancelada", "No se inició ninguna sesión. Podés volver a tocar Activar cuando estés listo.")
            updatePrimaryButton()
            return
        }

        try {
            val service = Intent(this, ScreenCaptureService::class.java)
                .putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                .putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
                .putExtra(ScreenCaptureService.EXTRA_TURN, selectedTurn)
                .putExtra(ScreenCaptureService.EXTRA_PLAYER_COLOR, selectedPlayerColor)
                .putExtra(ScreenCaptureService.EXTRA_BOARD_ORIENTATION, selectedBoardOrientation)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service)
            else startService(service)

            statusValue.text = "Conectando con Chess.com"
            statusDetail.text = "La jugada aparece directamente en la ficha."
            primaryButton.text = "Detener sesión"
        } catch (error: Exception) {
            try { stopService(Intent(this, FloatingOverlayService::class.java).setAction(FloatingOverlayService.ACTION_STOP)) } catch (_: Exception) { }
            setStatus("No se pudo iniciar la sesión", error.message ?: error.javaClass.simpleName)
            updatePrimaryButton()
        }
    }

    private fun stopSession() {
        try { stopService(Intent(this, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP)) } catch (_: Exception) { }
        try { stopService(Intent(this, FloatingOverlayService::class.java).setAction(FloatingOverlayService.ACTION_STOP)) } catch (_: Exception) { }
        prefs.edit()
            .putString(KEY_LAST_STATE, "capture-stopped")
            .putString(KEY_LAST_DETAILS, "Sesión detenida por el usuario.")
            .apply()
        setStatus("Sesión detenida", "Tocá Activar para preparar otra partida.")
        updatePrimaryButton()
    }

    private fun requestTurn(turn: String) {
        sendBroadcast(
            Intent(ScreenCaptureService.ACTION_SET_TURN)
                .setPackage(packageName)
                .putExtra(ScreenCaptureService.EXTRA_TURN, turn)
        )
    }

    private fun requestPlayerColor(selection: String) {
        sendBroadcast(
            Intent(ScreenCaptureService.ACTION_SET_PLAYER_COLOR)
                .setPackage(packageName)
                .putExtra(ScreenCaptureService.EXTRA_PLAYER_COLOR, selection)
        )
    }

    private fun playerColorDescription(): String = when (selectedPlayerColor) {
        "w" -> "Juego con blancas ♙"
        "b" -> "Juego con negras ♟"
        else -> "Color propio: automático"
    }

    private fun requestBoardOrientation(selection: String) {
        sendBroadcast(
            Intent(ScreenCaptureService.ACTION_SET_BOARD_ORIENTATION)
                .setPackage(packageName)
                .putExtra(ScreenCaptureService.EXTRA_BOARD_ORIENTATION, selection)
        )
    }

    private fun boardOrientationDescription(): String = when (selectedBoardOrientation) {
        "white" -> "Orientación: blancas abajo"
        "black" -> "Orientación: negras abajo"
        else -> "Orientación: automática"
    }

    private fun refreshStatus() {
        if (!::statusValue.isInitialized) return
        if (isCaptureServiceRunning()) {
            val state = prefs.getString(KEY_LAST_STATE, "capture-active") ?: "capture-active"
            val details = prefs.getString(KEY_LAST_DETAILS, "") ?: ""
            renderCaptureState(state, details, "")
        } else if (!Settings.canDrawOverlays(this)) {
            setStatus("Listo para jugar", "Activá la guía para tu partida contra un bot.")
        } else {
            setStatus("Listo para jugar", "Elegí Chess.com cuando Android te pida compartir pantalla.")
        }
        updatePrimaryButton()
        if (::sideButton.isInitialized) sideButton.text = turnDescription()
        if (::playerColorButton.isInitialized) playerColorButton.text = playerColorDescription()
        if (::boardOrientationButton.isInitialized) boardOrientationButton.text = boardOrientationDescription()
    }

    private fun renderCaptureState(state: String, details: String, bestMove: String) {
        val title = when (state) {
            "game-over" -> "Partida terminada"
            "capture-resized" -> "Ajustando la lectura"
            "capture-active" -> "Captura activa"
            "capture-content-hidden" -> "Esperando Chess.com"
            "recognizer-loaded", "recognizer-loading" -> "Preparando reconocedor"
            "recognizer-ready" -> "Reconocedor listo"
            "recognizer-recovering" -> "Recuperando reconocedor"
            "stabilizing" -> "Leyendo el tablero"
            "position" -> "Tablero sincronizado"
            "analysis-ready" -> "Análisis listo"
            "waiting-player-turn" -> "Esperando tu turno"
            "waiting-player-color" -> "Esperando confirmación de tu color"
            "player-color-updated" -> "Color del jugador actualizado"
            "orientation-updated" -> "Orientación cambiada; resincronizá turno"
            "uncertain", "no-board" -> "Buscando un tablero claro"
            "resync-required", "turn-confirmation" -> "Hace falta sincronizar"
            "invalid-position" -> "Posición no válida"
            "capture-stopped" -> "Captura detenida"
            "engine-error", "recognizer-error", "recognizer-fatal-error", "capture-error", "capture-resize-error", "frame-error" -> "Error de captura o análisis"
            else -> state.replace('-', ' ').ifBlank { "Preparando sesión" }.replaceFirstChar { it.uppercase() }
        }
        statusValue.text = title
        statusValue.setTextColor(
            if (state in setOf("capture-active", "recognizer-ready", "position", "analysis-ready")) color("#315B4B")
            else if (state.contains("error") || state == "recognizer-recovering" || state in setOf("uncertain", "no-board", "resync-required", "invalid-position", "waiting-player-color", "orientation-updated")) color("#854526")
            else color("#432A30")
        )
        val moveDetail = GuideMove.parse(bestMove)?.spoken.orEmpty()
        statusDetail.text = moveDetail.ifBlank {
            details.ifBlank { "La sesión está activa. La lectura se detiene si Android revoca el permiso." }
        }
        updatePrimaryButton()
    }

    private fun setStatus(title: String, detail: String) {
        if (!::statusValue.isInitialized) return
        statusValue.text = title
        statusValue.setTextColor(color("#432A30"))
        statusDetail.text = detail
    }

    private fun updatePrimaryButton() {
        if (!::primaryButton.isInitialized) return
        primaryButton.text = if (isCaptureServiceRunning() || captureRequestInFlight || startingCaptureFlow) {
            "Detener sesión"
        } else {
            "Activar guía"
        }
    }

    private fun isOverlayServiceRunning(): Boolean = isServiceRunning(FloatingOverlayService::class.java.name)
    private fun isCaptureServiceRunning(): Boolean = isServiceRunning(ScreenCaptureService::class.java.name)

    @Suppress("DEPRECATION")
    private fun isServiceRunning(className: String): Boolean {
        val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return manager.getRunningServices(Int.MAX_VALUE).any { it.service.className == className }
    }

    private fun turnDescription(): String = if (selectedTurn == "w") "Mueven blancas ♙" else "Mueven negras ♟"

    private fun actionButton(text: String, primary: Boolean, action: () -> Unit): TextView = TextView(this).apply {
        this.text = text
        textSize = if (primary) 19f else 16f
        typeface = resources.getFont(if (primary) R.font.amber_display else R.font.amber_text)
        gravity = if (primary) Gravity.CENTER else Gravity.CENTER_VERTICAL or Gravity.START
        setPadding(dp(15), 0, dp(12), 0)
        setTextColor(color(if (primary) "#FFF2D4" else "#4B312B"))
        val base = if (primary) AmberStyle.enamel(this@MainActivity, 12)
            else rounded("#F1E5D3", dp(9), "#D1B99A", dp(1))
        background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x306D4834), base, null)
        isClickable = true; isFocusable = true
        setOnClickListener { action() }
    }

    private fun label(text: String, size: Float, textColor: Int, bold: Boolean): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(textColor)
        typeface = resources.getFont(if (bold) R.font.amber_display else R.font.amber_text)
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

    private fun marginParams(width: Int, height: Int, left: Int, top: Int, right: Int, bottom: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(width, height).apply { setMargins(left, top, right, bottom) }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
    private fun color(hex: String): Int = Color.parseColor(hex)

    companion object {
        private const val REQUEST_SCREEN_CAPTURE = 7401
        private const val PREFS_NAME = "chess_vision"
        private const val KEY_SIDE_TO_MOVE = "side_to_move"
        private const val KEY_PLAYER_COLOR = "player_color_selection"
        private const val KEY_BOARD_ORIENTATION = "board_orientation_selection"
        private const val KEY_PENDING_START = "pending_start_after_overlay_permission"
        private const val KEY_LAST_STATE = "last_capture_state"
        private const val KEY_LAST_DETAILS = "last_capture_details"
    }
}
