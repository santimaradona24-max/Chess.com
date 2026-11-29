package com.chessvision.lab

import org.json.JSONObject
import kotlin.math.abs

internal data class GuideMove(val from: String, val to: String, val promotion: String) {
    val label get() = "$from → $to" + when (promotion) {
        "q" -> " =D"
        "r" -> " =T"
        "b" -> " =A"
        "n" -> " =C"
        else -> ""
    }
    val spoken get() = "De $from a $to" + when (promotion) {
        "q" -> ", coroná dama"
        "r" -> ", coroná torre"
        "b" -> ", coroná alfil"
        "n" -> ", coroná caballo"
        else -> ""
    }

    companion object {
        private val uci = Regex("([a-h][1-8])([a-h][1-8])([qrbn]?)")
        fun parse(value: String): GuideMove? {
            val match = uci.matchEntire(value) ?: return null
            val (from, to, promotion) = match.destructured
            return if (from == to) null else GuideMove(from, to, promotion)
        }
    }
}

internal data class PixelArea(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
}

internal data class GuidePoint(val x: Float, val y: Float)

/** The detector and both scales share the same uncropped frame. Origins are physical screen pixels. */
internal data class GuideBoard(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val blackBelow: Boolean, val sourceWidth: Int, val sourceHeight: Int
) {
    fun viewport(candidates: List<PixelArea>) = candidates.distinct().filter {
        abs(it.width - sourceWidth) <= 1 && abs(it.height - sourceHeight) <= 1
    }.singleOrNull()

    fun point(square: String, area: PixelArea): GuidePoint {
        val file = square[0] - 'a'
        val rank = square[1] - '1'
        val column = if (blackBelow) 7 - file else file
        val row = if (blackBelow) rank else 7 - rank
        return GuidePoint(area.left + area.width * (left + (column + .5f) * (right - left) / 8),
            area.top + area.height * (top + (row + .5f) * (bottom - top) / 8))
    }

    companion object {
        fun from(event: JSONObject): GuideBoard? {
            val corners = event.optJSONObject("corners") ?: return null
            val w = event.optInt("imageWidth")
            val h = event.optInt("imageHeight")
            val sw = event.optInt("sourceWidth")
            val sh = event.optInt("sourceHeight")
            val orientation = event.optString("orientation")
            if (minOf(w, h, sw, sh) <= 0 || orientation !in setOf("black", "white")) return null
            val x0 = corners.optDouble("x0")
            val x1 = corners.optDouble("x1")
            val y0 = corners.optDouble("y0")
            val y1 = corners.optDouble("y1")
            val width = x1 - x0
            val height = y1 - y0
            if (!listOf(x0, x1, y0, y1).all { it.isFinite() } || width < 48 || height < 48 ||
                width / height !in .89..1.12 || x0 < -2 || y0 < -2 || x1 > w+2 || y1 > h+2) return null
            return GuideBoard((x0/w).toFloat(), (y0/h).toFloat(), (x1/w).toFloat(), (y1/h).toFloat(),
                orientation == "black", sw, sh)
        }
    }
}

/** One state survives view recreation. A recommendation belongs to exactly one trusted position. */
internal class MoveGuide {
    var fen = ""
        private set
    var move: GuideMove? = null
        private set
    var board: GuideBoard? = null
        private set
    var status = "Buscando…"
        private set
    var state = "starting"
        private set
    var revision = 0L
        private set
    val label get() = move?.label ?: status

    fun clear(statusText: String) {
        fen = ""; move = null; board = null; revision = 0; status = statusText
    }

    fun accept(event: JSONObject) {
        val next = event.optString("state")
        val position = event.optString("fen").takeUnless { it == "null" }.orEmpty()
        when (next) {
            "analysis-ready" -> {
                val choice = GuideMove.parse(event.optString("bestMove")) ?: return
                val id = event.optLong("request_id")
                if (position.isBlank() || position != fen || id < revision) return
                move = choice; revision = id
            }
            "position", "turn-updated" -> {
                if (position.isBlank()) { clear("Leyendo…"); return }
                if (fen != position) { clear("Calculando…"); fen = position }
                if (event.has("frameId")) board = GuideBoard.from(event)
            }
            "game-over" -> clear(when (event.optString("terminal")) {
                "checkmate" -> "Jaque mate"
                "stalemate" -> "Ahogado"
                else -> "Tablas"
            })
            "waiting-player-turn" -> clear("Turno rival")
            "waiting-player-color" -> clear("Elegí tu color")
            "resync-required", "invalid-position" -> clear("Elegí el turno")
            "engine-error" -> clear("Error de motor")
            "capture-error", "capture-resize-error", "recognizer-error", "recognizer-fatal-error", "frame-error" -> clear("Revisar sesión")
            "capture-stopped" -> clear("Finalizada")
            "no-board", "capture-content-hidden" -> clear("Sin tablero")
            "stabilizing", "uncertain", "capture-resized", "orientation-updated", "player-color-updated",
            "capture-active", "turn-confirmation", "recognizer-loading", "recognizer-ready", "recognizer-loaded", "recognizer-recovering" -> clear("Leyendo…")
            else -> return
        }
        state = next
    }
}
