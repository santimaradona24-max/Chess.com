package com.chessvision.lab

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

// The probe never saves text, piece locations, positions, or user/account data.
// Only aggregate availability counts are persisted. It never feeds the engine.
private const val TARGET = "com.chess"
private const val PREF = "accessibility_probe"
private const val DURATION = 180_000L
private val squarePattern = Regex("(?i)(?<![a-z0-9])([a-h])\\s*([1-8])(?![a-z0-9])")
private val piecePattern = Regex("(?i)\\b(king|queen|rook|bishop|knight|pawn|rey|reina|dama|torre|alfil|caballo|pe[oó]n|empty|vac[ií]a|vac[ií]o|libre)\\b|[♔♕♖♗♘♙♚♛♜♝♞♟]")

class BoardAccessibilityProbe : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences(PREF, Context.MODE_PRIVATE) }
    private var lastRead = 0L
    private val tick = object : Runnable {
        override fun run() {
            sample()
            handler.postDelayed(this, 800L)
        }
    }
    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs.edit().putBoolean("connected", true).apply()
        handler.removeCallbacks(tick)
        handler.post(tick)
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.packageName?.toString() == TARGET) sample()
    }
    override fun onInterrupt() {}
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        prefs.edit().putBoolean("connected", false).apply()
        super.onDestroy()
    }
    private fun sample() {
        val now = SystemClock.elapsedRealtime()
        val deadline = prefs.getLong("deadline", 0L)
        if (deadline <= now || deadline - now > DURATION || now - lastRead < 600L) return
        lastRead = now
        val root = try { rootInActiveWindow } catch (_: Exception) { null } ?: return
        if (root.packageName?.toString() != TARGET) {
            root.recycle()
            return
        }
        val squares = HashSet<String>()
        val described = HashSet<String>()
        var nodes = 0
        var labeled = 0
        var truncated = false
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 40 || nodes >= 1024) { truncated = true; return }
            nodes++
            if (node.isVisibleToUser) {
                val labels = listOfNotNull(node.text?.toString(), node.contentDescription?.toString())
                if (labels.any { it.isNotBlank() }) labeled++
                for (label in labels) {
                    // Never retain node text. Avoid treating move lists or long
                    // concatenated descriptions as individual squares.
                    if (label.length > 100) continue
                    val matches = squarePattern.findAll(label).toList()
                    if (matches.size == 1) {
                        val match = matches[0]
                        val coord = match.groupValues[1].lowercase(Locale.ROOT) + match.groupValues[2]
                        squares.add(coord)
                        if (piecePattern.containsMatchIn(label)) described.add(coord)
                    }
                }
            }
            for (i in 0 until node.childCount.coerceAtMost(1024)) {
                if (nodes >= 1024) { truncated = true; break }
                val child = try { node.getChild(i) } catch (_: Exception) { null } ?: continue
                try { visit(child, depth + 1) } finally { child.recycle() }
            }
        }
        try { visit(root, 0) } catch (_: Exception) { return } finally { root.recycle() }
        prefs.edit()
            .putInt("samples", prefs.getInt("samples", 0) + 1)
            .putInt("nodes", maxOf(nodes, prefs.getInt("nodes", 0)))
            .putInt("labels", maxOf(labeled, prefs.getInt("labels", 0)))
            .putInt("squares", maxOf(squares.size, prefs.getInt("squares", 0)))
            .putInt("described", maxOf(described.size, prefs.getInt("described", 0)))
            .putBoolean("truncated", truncated || prefs.getBoolean("truncated", false))
            .apply()
    }
}

class AccessibilityProbeActivity : Activity() {
    private val prefs by lazy { getSharedPreferences(PREF, Context.MODE_PRIVATE) }
    private lateinit var report: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 800L)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 36, 24, 36)
            setBackgroundColor(Color.rgb(13,27,39))
        }
        val scroll = ScrollView(this).apply { addView(body) }
        fun label(s: String, size: Float) = TextView(this).apply {
            text = s; textSize = size; setTextColor(Color.rgb(234,242,233))
            setPadding(0, 12, 0, 12)
        }
        body.addView(label("VISION / PRUEBA DE ACCESIBILIDAD", 23f))
        body.addView(label("Habilitá el servicio, volvé aquí y tocá Iniciar. Abrí un tablero de práctica en Chess.com. Después regresá para ver el resultado. Solo se cuentan nodos; no se guardan imágenes ni posiciones.", 15f))
        fun button(s: String, action: () -> Unit) {
            body.addView(Button(this).apply { text = s; setOnClickListener { action() } })
        }
        button("Habilitar servicio") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        button("Iniciar prueba (3 min)") {
            if (!prefs.getBoolean("connected", false)) {
                android.widget.Toast.makeText(this, "Activá el servicio primero", android.widget.Toast.LENGTH_LONG).show()
            } else {
                prefs.edit().putLong("deadline", SystemClock.elapsedRealtime() + DURATION)
                    .putInt("samples",0).putInt("nodes",0).putInt("labels",0).putInt("squares",0)
                    .putInt("described",0).putBoolean("truncated",false).apply()
                packageManager.getLaunchIntentForPackage(TARGET)?.let { startActivity(it) }
                render()
            }
        }
        button("Finalizar prueba") { prefs.edit().putLong("deadline",0L).apply(); render() }
        report = label("", 17f)
        body.addView(report)
        button("Copiar resultado") {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Diagnóstico de accesibilidad", report.text))
        }
        button("Volver") { finish() }
        setContentView(scroll)
    }
    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(refresh)
        handler.post(refresh)
    }
    override fun onPause() { handler.removeCallbacks(refresh); super.onPause() }
    private fun render() {
        val active = prefs.getBoolean("connected", false)
        val remaining = (prefs.getLong("deadline",0L) - SystemClock.elapsedRealtime()).coerceIn(0L,DURATION)
        val samples = prefs.getInt("samples",0)
        val count = prefs.getInt("squares",0)
        val described = prefs.getInt("described",0)
        val outcome = when {
            samples == 0 -> "Sin muestras de Chess.com."
            count == 64 && described == 64 -> "Se observaron las 64 coordenadas con descripciones. Falta validar su significado."
            count > 0 -> "Acceso semántico parcial; no confirma una posición completa."
            else -> "No se observaron coordenadas individuales en los nodos disponibles."
        }
        report.text = "Servicio: ${if (active) "activo" else "desactivado"}\nPrueba: ${if (remaining > 0) "${remaining / 1000} s restantes" else "detenida"}\nMuestras: $samples\nMáximo de nodos: ${prefs.getInt("nodes",0)}\nMáximo de nodos con etiqueta: ${prefs.getInt("labels",0)}\nCoordenadas distintas: $count/64\nCoordenadas con descripción: $described/64\nRecorrido limitado: ${prefs.getBoolean("truncated",false)}\n\n$outcome"
    }
}
