package com.chessvision.lab

import android.app.Activity
import android.app.ActivityManager
import android.media.projection.MediaProjectionManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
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
import org.json.JSONObject
import android.graphics.drawable.GradientDrawable

class MainActivity : Activity() {
    private lateinit var permissionValue: TextView
    private lateinit var permissionDetail: TextView
    private lateinit var runtimeValue: TextView
    private lateinit var runtimeDetail: TextView
    private lateinit var captureValue: TextView
    private lateinit var captureDetail: TextView
    private lateinit var turnButton: TextView
    private var selectedTurn = "w"
    private var captureReceiverRegistered = false
    private val captureReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ScreenCaptureService.ACTION_LIVE_UPDATE) return
            val raw = intent.getStringExtra(ScreenCaptureService.EXTRA_PAYLOAD) ?: return
            val data = try { JSONObject(raw) } catch (_: Exception) { return }
            val state = data.optString("state", "")
            val details = data.optString("details", "")
            if (::captureValue.isInitialized) {
                captureValue.text = when (state) {
                    "capture-active" -> "Captura activa"
                    "capture-content-hidden" -> "App capturada oculta"
                    "recognizer-loading" -> "Cargando reconocimiento local"
                    "recognizer-ready" -> "Reconocedor listo"
                    "analysis-ready" -> "Stockfish analizó la posición"
                    "position" -> "Tablero detectado y sincronizado"
                    "uncertain" -> "Lectura visual dudosa"
                    "resync-required" -> "Hace falta confirmar el turno"
                    "capture-stopped" -> "Lectura detenida"
                    "engine-error", "recognizer-error", "recognizer-fatal-error", "capture-error", "capture-resize-error", "frame-error" -> "Se produjo un error"
                    else -> state.replace('-', ' ').ifBlank { "Lectura en curso" }.replaceFirstChar { it.uppercase() }
                }
                captureValue.setTextColor(if (state in setOf("capture-active", "recognizer-ready", "position", "analysis-ready")) color("#8CE6C4") else if (state.contains("error") || state in setOf("uncertain", "resync-required")) color("#FFD28A") else color("#F1F6F7"))
                captureDetail.text = details.ifBlank { "Los fotogramas se procesan en memoria y no se guardan en disco." }
                if (data.has("bestMove")) {
                    captureDetail.text = "Mejor jugada: ${data.optString("bestMove")} · ${data.optString("evaluation")}\n${data.optString("pv")}"
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(11, 18, 24)
        window.navigationBarColor = Color.rgb(11, 18, 24)
        window.decorView.systemUiVisibility = 0
        selectedTurn = getSharedPreferences("chess_vision", MODE_PRIVATE).getString("side_to_move", "w") ?: "w"
        setContentView(buildScreen())
        try {
            val filter = IntentFilter(ScreenCaptureService.ACTION_LIVE_UPDATE)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(captureReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else {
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
        if (::permissionValue.isInitialized) refreshStatus()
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
            setBackgroundColor(color("#0B1218"))
            isVerticalScrollBarEnabled = false
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(34))
        }
        scroll.addView(content, FrameLayout.LayoutParams(-1, -2))

        val eyebrow = label("CHESS VISION  /  NATIVE LAB", 11f, color("#8CE6C4"), true).apply {
            letterSpacing = 0.13f
        }
        content.addView(eyebrow, marginParams(-1, -2, 0, 6, 0, 18))

        content.addView(label("Probemos la\nventana flotante", 31f, color("#F1F6F7"), true),
            marginParams(-1, -2, 0, 0, 0, 12))
        content.addView(label(
            "Primera versión nativa para comprobar el comportamiento real de una capa flotante sobre otras aplicaciones.",
            15f, color("#A7B8C0"), false
        ), marginParams(-1, -2, 0, 0, 0, 22))

        val permissionCard = card()
        permissionCard.addView(label("PERMISO DE SUPERPOSICIÓN", 11f, color("#91A4AD"), true),
            marginParams(-1, -2, 0, 0, 0, 8))
        permissionValue = label("Comprobando…", 17f, color("#F1F6F7"), true)
        permissionCard.addView(permissionValue, marginParams(-1, -2, 0, 0, 0, 4))
        permissionDetail = label("Android requiere autorización para dibujar la burbuja sobre otras apps.",
            13f, color("#A7B8C0"), false)
        permissionCard.addView(permissionDetail, marginParams(-1, -2, 0, 0, 0, 0))
        content.addView(permissionCard, marginParams(-1, -2, 0, 0, 0, 12))

        val runtimeCard = card()
        runtimeCard.addView(label("ESTADO DE LA PRUEBA", 11f, color("#91A4AD"), true),
            marginParams(-1, -2, 0, 0, 0, 8))
        runtimeValue = label("Aún no iniciada", 17f, color("#F1F6F7"), true)
        runtimeCard.addView(runtimeValue, marginParams(-1, -2, 0, 0, 0, 4))
        runtimeDetail = label("La app todavía no está mostrando una ventana flotante.",
            13f, color("#A7B8C0"), false)
        runtimeCard.addView(runtimeDetail, marginParams(-1, -2, 0, 0, 0, 0))
        content.addView(runtimeCard, marginParams(-1, -2, 0, 0, 0, 22))

        content.addView(actionButton("1   Conceder permiso de superposición", primary = false) {
            openOverlaySettings()
        }, marginParams(-1, dp(52), 0, 0, 0, 9))

        content.addView(actionButton("2   Iniciar burbuja flotante", primary = true) {
            startOverlay()
        }, marginParams(-1, dp(54), 0, 0, 0, 9))

        val turnCard = card()
        turnCard.addView(label("AL COMENZAR A LEER EL TABLERO", 10f, color("#91A4AD"), true),
            marginParams(-1, -2, 0, 0, 0, 7))
        turnButton = actionButton(turnDescription(), primary = false) {
            selectedTurn = if (selectedTurn == "w") "b" else "w"
            getSharedPreferences("chess_vision", MODE_PRIVATE).edit().putString("side_to_move", selectedTurn).apply()
            turnButton.text = turnDescription()
        }
        turnCard.addView(turnButton, marginParams(-1, dp(44), 0, 0, 0, 0))
        turnCard.addView(label("Se usa al capturar una posición por primera vez o al volver a sincronizar.",
            12f, color("#A7B8C0"), false), marginParams(-1, -2, 0, 8, 0, 0))
        content.addView(turnCard, marginParams(-1, -2, 0, 0, 0, 12))

        content.addView(actionButton("3   Iniciar lectura de pantalla", primary = true) {
            requestScreenCapture()
        }, marginParams(-1, dp(54), 0, 0, 0, 9))

        content.addView(actionButton("Detener lectura de pantalla", primary = false) {
            stopService(Intent(this, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP))
            Toast.makeText(this, "Lectura detenida", Toast.LENGTH_SHORT).show()
            window.decorView.postDelayed({ refreshStatus() }, 250)
        }, marginParams(-1, dp(48), 0, 0, 0, 9))

        content.addView(actionButton("Detener todas las ventanas", primary = false) {
            stopService(Intent(this, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP))
            stopService(Intent(this, FloatingOverlayService::class.java).setAction(FloatingOverlayService.ACTION_STOP))
            Toast.makeText(this, "Chess Vision detenido", Toast.LENGTH_SHORT).show()
            window.decorView.postDelayed({ refreshStatus() }, 300)
        }, marginParams(-1, dp(48), 0, 0, 0, 22))

        val captureCard = card()
        captureCard.addView(label("LECTURA Y ANÁLISIS", 11f, color("#8CE6C4"), true),
            marginParams(-1, -2, 0, 0, 0, 8))
        captureValue = label("Lectura no iniciada", 16f, color("#F1F6F7"), true)
        captureCard.addView(captureValue, marginParams(-1, -2, 0, 0, 0, 5))
        captureDetail = label("La captura requiere autorización de Android. El reconocimiento y Stockfish están diseñados para funcionar localmente.",
            12f, color("#A7B8C0"), false)
        captureCard.addView(captureDetail, marginParams(-1, -2, 0, 0, 0, 0))
        content.addView(captureCard, marginParams(-1, -2, 0, 0, 0, 12))

        val infoCard = card()
        infoCard.addView(label("QUÉ HACE ESTE PROTOTIPO", 11f, color("#8CE6C4"), true),
            marginParams(-1, -2, 0, 0, 0, 12))
        infoCard.addView(label("• Burbuja nativa y panel flotante\n• Captura de pantalla con autorización explícita\n• Reconocimiento local con confianza por casilla\n• Validación de cambios mediante jugadas legales\n• Stockfish local con resultado ligado a la posición detectada",
            14f, color("#D4DFE2"), false), marginParams(-1, -2, 0, 0, 0, 12))
        infoCard.addView(label(
            "La captura no se guarda en disco. Si el tablero es ambiguo o la sincronización se pierde, la app lo informa en vez de inventar una posición.",
            12f, color("#A7B8C0"), false
        ), marginParams(-1, -2, 0, 0, 0, 0))
        content.addView(infoCard, marginParams(-1, -2, 0, 0, 0, 12))

        content.addView(label("CHESS VISION LAB  ·  v0.2.0-dev  ·  ANDROID", 10f, color("#627780"), true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.08f
        }, marginParams(-1, -2, 0, 18, 0, 0))

        return scroll
    }

    private fun refreshStatus() {
        val granted = Settings.canDrawOverlays(this)
        permissionValue.text = if (granted) "Permiso concedido" else "Permiso pendiente"
        permissionValue.setTextColor(if (granted) color("#8CE6C4") else color("#FFD28A"))
        permissionDetail.text = if (granted) {
            "Android permite mostrar la ventana encima de otras aplicaciones."
        } else {
            "Abrí los ajustes de Android, habilitá “Permitir mostrar sobre otras apps” y volvé aquí."
        }

        val running = isOverlayServiceRunning()
        runtimeValue.text = if (running) "Superposición activa" else "Aún no iniciada"
        runtimeValue.setTextColor(if (running) color("#8CE6C4") else color("#F1F6F7"))
        runtimeDetail.text = if (running) {
            "La burbuja debería seguir visible al cambiar a otra aplicación."
        } else {
            "Iniciá la prueba y luego cambiá a otra aplicación para comprobar la superposición."
        }
        if (::captureValue.isInitialized && !isCaptureServiceRunning()) {
            captureValue.text = "Lectura no iniciada"
            captureValue.setTextColor(color("#F1F6F7"))
            captureDetail.text = "Concedé la superposición y tocá Iniciar lectura de pantalla. Android pedirá permiso para compartir la pantalla."
        } else if (::captureValue.isInitialized && isCaptureServiceRunning() && captureValue.text.toString() == "Lectura no iniciada") {
            captureValue.text = "Captura activa"
            captureValue.setTextColor(color("#8CE6C4"))
            captureDetail.text = "Volvé a la app de ajedrez; la pantalla se muestrea continuamente y los fotogramas antiguos se descartan."
        }
    }

    private fun isOverlayServiceRunning(): Boolean {
        val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        @Suppress("DEPRECATION")
        return manager.getRunningServices(Int.MAX_VALUE).any {
            it.service.className == FloatingOverlayService::class.java.name
        }
    }

    private fun isCaptureServiceRunning(): Boolean {
        val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        @Suppress("DEPRECATION")
        return manager.getRunningServices(Int.MAX_VALUE).any {
            it.service.className == ScreenCaptureService::class.java.name
        }
    }

    private fun turnDescription(): String = if (selectedTurn == "w") "Turno inicial: blancas ♙" else "Turno inicial: negras ♟"

    private fun requestScreenCapture() {
        if (isCaptureServiceRunning()) {
            Toast.makeText(this, "La lectura de pantalla ya está activa", Toast.LENGTH_SHORT).show()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Primero concedé el permiso de superposición", Toast.LENGTH_LONG).show()
            openOverlaySettings()
            return
        }
        startOverlay()
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_SCREEN_CAPTURE)
        } catch (error: Exception) {
            Toast.makeText(this, "No se pudo solicitar la captura: ${error.localizedMessage ?: "error del sistema"}", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Activity result API retained for broad Android compatibility in this prototype")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SCREEN_CAPTURE) return
        if (resultCode != Activity.RESULT_OK || data == null) {
            if (::captureValue.isInitialized) {
                captureValue.text = "Captura cancelada"
                captureValue.setTextColor(color("#FFD28A"))
                captureDetail.text = "Android no concedió acceso a la pantalla. Podés volver a intentarlo cuando quieras."
            }
            return
        }
        try {
            val service = Intent(this, ScreenCaptureService::class.java)
                .putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                .putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
                .putExtra(ScreenCaptureService.EXTRA_TURN, selectedTurn)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service) else startService(service)
            captureValue.text = "Iniciando lectura local…"
            captureValue.setTextColor(color("#8CE6C4"))
            captureDetail.text = "Volvé al tablero. La posición aparece cuando dos lecturas consecutivas coincidan y sean confiables."
        } catch (error: Exception) {
            captureValue.text = "No se pudo iniciar"
            captureValue.setTextColor(color("#FFD28A"))
            captureDetail.text = error.localizedMessage ?: "Android rechazó el inicio de la sesión."
        }
    }

    private fun openOverlaySettings() {
        if (Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "El permiso ya está concedido", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
    }

    private fun startOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Primero concedé el permiso de superposición", Toast.LENGTH_LONG).show()
            openOverlaySettings()
            return
        }
        try {
            val intent = Intent(this, FloatingOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
            window.decorView.postDelayed({ refreshStatus() }, 500)
        } catch (exception: Exception) {
            Toast.makeText(this, "No se pudo iniciar la prueba: ${exception.localizedMessage ?: "error del sistema"}", Toast.LENGTH_LONG).show()
            refreshStatus()
        }
    }

    companion object {
        private const val REQUEST_SCREEN_CAPTURE = 7401
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = rounded("#142029", dp(18), "#263943", dp(1))
    }

    private fun actionButton(text: String, primary: Boolean, action: () -> Unit): TextView = TextView(this).apply {
        this.text = text
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        setTextColor(if (primary) color("#0B1218") else color("#EAF2F3"))
        background = rounded(if (primary) "#8CE6C4" else "#1A2932", dp(16), if (primary) "#8CE6C4" else "#344954", dp(1))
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
        LinearLayout.LayoutParams(width, height).apply {
            setMargins(dp(left), dp(top), dp(right), dp(bottom))
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
    private fun color(hex: String): Int = Color.parseColor(hex)
}
