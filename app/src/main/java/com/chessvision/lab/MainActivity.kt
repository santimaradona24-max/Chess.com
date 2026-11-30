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
            renderCaptureState(state, details, data.optString("bestMove"), data.optString("evaluation"))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(13, 27, 39)
        window.navigationBarColor = Color.rgb(13, 27, 39)
        window.decorView.systemUiVisibility = 0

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
            statusDetail.text = "Activá “Mostrar sobre otras aplicaciones” y volvé a tocar Iniciar."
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
            isFillViewport = true
            setBackgroundColor(color("#0D1B27"))
            isVerticalScrollBarEnabled = false
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(18), dp(18), dp(22))
        }
        scroll.addView(content, FrameLayout.LayoutParams(-1, -2))

        val masthead = LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
        }
        masthead.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.vision_studio_icon)
            scaleType=android.widget.ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(54),dp(54)))
        val brand=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(12),0,0,0)
        }
        brand.addView(label("VISION",25f,color("#EAF2E9"),true).apply {
            typeface=Typeface.create("sans-serif-black",Typeface.NORMAL); letterSpacing=0.16f
        })
        brand.addView(label("CHESS ATELIER  /  05",10f,color("#74B8AC"),true).apply { letterSpacing=0.10f })
        masthead.addView(brand,LinearLayout.LayoutParams(0,-2,1f))
        content.addView(masthead,marginParams(-1,-2,0,0,0,dp(22)))

        val hero = LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            background=rounded("#142B38",dp(25),"#315A63",dp(1))
            clipToOutline=true
        }
        hero.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.vision_studio_art)
            scaleType=android.widget.ImageView.ScaleType.CENTER_CROP
            contentDescription="Ilustración de un caballo dorado sobre un tablero isométrico"
        },LinearLayout.LayoutParams(-1,dp(208)))
        val heroBody=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; setPadding(dp(20),dp(17),dp(20),dp(20))
        }
        heroBody.addView(label("01  /  ENTRENAMIENTO",10f,color("#74B8AC"),true).apply { letterSpacing=0.12f })
        heroBody.addView(label("Entrá al tablero.",30f,color("#EAF2E9"),true).apply {
            typeface=Typeface.create("serif",Typeface.BOLD)
        },marginParams(-1,-2,0,dp(4),0,dp(7)))
        heroBody.addView(label("Practicá con bots. Una jugada a la vez.",13f,color("#B7CBCD"),false),marginParams(-1,-2,0,0,0,dp(17)))
        primaryButton=actionButton("INICIAR PARA JUGAR",true) { onPrimaryAction() }
        heroBody.addView(primaryButton,marginParams(-1,dp(60),0,0,0,0))
        hero.addView(heroBody)
        content.addView(hero,marginParams(-1,-2,0,0,0,dp(17)))

        val statusCard=card()
        statusCard.addView(label("02  /  ESTADO",10f,color("#74B8AC"),true))
        statusValue=label("Listo para iniciar",18f,color("#EAF2E9"),true)
        statusCard.addView(statusValue,marginParams(-1,-2,0,dp(6),0,dp(4)))
        statusDetail=label("Activá una sesión para comenzar.",12f,color("#B7CBCD"),false)
        statusCard.addView(statusDetail)
        content.addView(statusCard,marginParams(-1,-2,0,0,0,dp(12)))

        content.addView(actionButton("PROBAR ACCESIBILIDAD",false) {
            startActivity(Intent(this, AccessibilityProbeActivity::class.java))
        },marginParams(-1,dp(48),0,0,0,dp(12)))

        val advanced=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; visibility=View.GONE }
        val advancedButton=actionButton("03  /  Ajustes y diagnóstico  +",false) {
            advanced.visibility=if(advanced.visibility==View.VISIBLE) View.GONE else View.VISIBLE
        }
        content.addView(advancedButton,marginParams(-1,dp(48),0,0,0,dp(10)))
        content.addView(advanced,marginParams(-1,-2,0,0,0,0))
        val turnCard = card()
        turnCard.addView(label("TURNO ACTUAL (si entrás a mitad de partida)", 10f, color("#9FB9C0"), true),
            marginParams(-1, -2, 0, 0, 0, 7))
        sideButton = actionButton(turnDescription(), primary = false) {
            selectedTurn = if (selectedTurn == "w") "b" else "w"
            prefs.edit().putString(KEY_SIDE_TO_MOVE, selectedTurn).apply()
            sideButton.text = turnDescription()
            if (isCaptureServiceRunning()) requestTurn(selectedTurn)
        }
        turnCard.addView(sideButton, marginParams(-1, dp(44), 0, 0, 0, 7))
        turnCard.addView(label(
            "Este selector no indica tu color. En la posición inicial empiezan blancas automáticamente; el color que jugás se infiere por la orientación del tablero.",
            11f, color("#9FB9C0"), false
        ), marginParams(-1, -2, 0, 0, 0, 0))
        advanced.addView(turnCard, marginParams(-1, -2, 0, 0, 0, 12))

        val colorCard = card()
        colorCard.addView(label("TU COLOR EN LA PARTIDA", 10f, color("#9FB9C0"), true),
            marginParams(-1, -2, 0, 0, 0, 7))
        playerColorButton = actionButton(playerColorDescription(), primary = false) {
            selectedPlayerColor = when (selectedPlayerColor) {
                "auto" -> "w"
                "w" -> "b"
                else -> "auto"
            }
            prefs.edit().putString(KEY_PLAYER_COLOR, selectedPlayerColor).apply()
            playerColorButton.text = playerColorDescription()
            if (isCaptureServiceRunning()) requestPlayerColor(selectedPlayerColor)
        }
        colorCard.addView(playerColorButton, marginParams(-1, dp(44), 0, 0, 0, 7))
        colorCard.addView(label(
            "Automático usa la orientación cuando hay señales suficientes. Si el color no puede inferirse, el análisis espera tu confirmación en vez de mostrar jugadas del rival.",
            11f, color("#9FB9C0"), false
        ), marginParams(-1, -2, 0, 0, 0, 0))
        advanced.addView(colorCard, marginParams(-1, -2, 0, 0, 0, 12))

        val orientationCard = card()
        orientationCard.addView(label("ORIENTACIÓN DEL TABLERO", 10f, color("#9FB9C0"), true),
            marginParams(-1, -2, 0, 0, 0, 7))
        boardOrientationButton = actionButton(boardOrientationDescription(), primary = false) {
            selectedBoardOrientation = when (selectedBoardOrientation) {
                "auto" -> "white"
                "white" -> "black"
                else -> "auto"
            }
            prefs.edit().putString(KEY_BOARD_ORIENTATION, selectedBoardOrientation).apply()
            boardOrientationButton.text = boardOrientationDescription()
            if (isCaptureServiceRunning()) requestBoardOrientation(selectedBoardOrientation)
        }
        orientationCard.addView(boardOrientationButton, marginParams(-1, dp(44), 0, 0, 0, 7))
        orientationCard.addView(label(
            "Automático estima la orientación por los peones. Si jugás con el tablero girado o quedan pocos peones, fijá “blancas abajo” o “negras abajo”. Cambiarlo durante la partida obliga a resincronizar el turno.",
            11f, color("#9FB9C0"), false
        ), marginParams(-1, -2, 0, 0, 0, 0))
        advanced.addView(orientationCard, marginParams(-1, -2, 0, 0, 0, 18))

        advanced.addView(label(
            "En el selector de Android elegí Chess.com si aparece como aplicación individual. Android puede abrirla automáticamente; si solo ofrece pantalla completa, cambiá a Chess.com sin detener la sesión.",
            12f, color("#9FB9C0"), false
        ), marginParams(-1, -2, 0, 0, 0, 15))

        advanced.addView(actionButton("COPIAR INFORME COMPLETO", primary=false) {
            val report=SessionDiagnostics.read(this)
            val clipboard=getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Chess Vision diagnóstico",report))
            android.widget.Toast.makeText(this,"Informe copiado",android.widget.Toast.LENGTH_SHORT).show()
        },marginParams(-1,dp(48),0,0,0,10))
        advanced.addView(actionButton("VER DIAGNÓSTICO", primary=false) {
            val report=SessionDiagnostics.read(this)
            val tv=TextView(this).apply { text=report;setTextIsSelectable(true);textSize=12f;setPadding(dp(16),dp(12),dp(16),dp(12)) }
            val view=ScrollView(this).apply {addView(tv)}
            android.app.AlertDialog.Builder(this).setTitle("Informe de sesión").setView(view).setPositiveButton("Cerrar",null).show()
        },marginParams(-1,dp(48),0,0,0,10))
        advanced.addView(label("La lectura se procesa en el dispositivo; no se guardan capturas.", 11f, color("#9FB9C0"), false).apply {
            gravity = Gravity.CENTER
        }, marginParams(-1, -2, 0, 0, 0, 0))

        return scroll
    }

    private fun onPrimaryAction() {
        if (captureRequestInFlight || startingCaptureFlow) return
        if (isCaptureServiceRunning()) {
            stopSession()
            return
        }
        if (prefs.getBoolean("bot_use_confirmed", false)) preparePermissions() else confirmSession()
    }

    private fun confirmSession() {
        android.app.AlertDialog.Builder(this).setTitle("Asistencia en partidas permitidas")
            .setMessage("Usá el análisis en partidas contra bots o modalidades que permitan motores externos.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Continuar"){_,_->prefs.edit().putBoolean("bot_use_confirmed",true).apply();preparePermissions()}.show()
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
            setStatus("Captura cancelada", "No se inició ninguna sesión. Podés volver a tocar Iniciar cuando estés listo.")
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
            statusDetail.text = "La burbuja queda activa mientras Android mantiene el permiso de captura."
            primaryButton.text = "DETENER SESIÓN"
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
        setStatus("Sesión detenida", "Tocá Iniciar para preparar otra partida.")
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
            renderCaptureState(state, details, "", "")
        } else if (!Settings.canDrawOverlays(this)) {
            setStatus("Permiso de superposición pendiente", "Tocá Iniciar una vez para abrir los permisos. Al volver, se solicitará la captura.")
        } else {
            setStatus("Listo para iniciar", "Tocá Iniciar para pedir el permiso de Android y preparar la burbuja.")
        }
        updatePrimaryButton()
        if (::sideButton.isInitialized) sideButton.text = turnDescription()
        if (::playerColorButton.isInitialized) playerColorButton.text = playerColorDescription()
        if (::boardOrientationButton.isInitialized) boardOrientationButton.text = boardOrientationDescription()
    }

    private fun renderCaptureState(state: String, details: String, bestMove: String, evaluation: String) {
        val title = when (state) {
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
            if (state in setOf("capture-active", "recognizer-ready", "position", "analysis-ready")) color("#74B8AC")
            else if (state.contains("error") || state == "recognizer-recovering" || state in setOf("uncertain", "no-board", "resync-required", "invalid-position", "waiting-player-color", "orientation-updated")) color("#F0BB83")
            else color("#EAF2E9")
        )
        val moveDetail = if (bestMove.isNotBlank()) "Mejor jugada: $bestMove" + if (evaluation.isNotBlank()) " · $evaluation" else "" else ""
        statusDetail.text = moveDetail.ifBlank {
            details.ifBlank { "La sesión está activa. La lectura se detiene si Android revoca el permiso." }
        }
        updatePrimaryButton()
    }

    private fun setStatus(title: String, detail: String) {
        if (!::statusValue.isInitialized) return
        statusValue.text = title
        statusValue.setTextColor(color("#EAF2E9"))
        statusDetail.text = detail
    }

    private fun updatePrimaryButton() {
        if (!::primaryButton.isInitialized) return
        primaryButton.text = if (isCaptureServiceRunning() || captureRequestInFlight || startingCaptureFlow) {
            "DETENER SESIÓN"
        } else {
            "INICIAR PARA JUGAR"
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

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = rounded("#142B38", dp(23), "#315A63", dp(1))
    }

    private fun actionButton(text: String, primary: Boolean, action: () -> Unit): TextView = TextView(this).apply {
        this.text = text
        textSize = if (primary) 15f else 13f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        setTextColor(if (primary) color("#0D1B27") else color("#EAF2E9"))
        background = rounded(if (primary) "#74B8AC" else "#193644", dp(16), if (primary) "#74B8AC" else "#426D75", dp(1))
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
    }

    private fun label(text: String, size: Float, textColor: Int, bold: Boolean): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(textColor)
        typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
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
