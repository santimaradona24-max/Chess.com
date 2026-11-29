package com.chessvision.lab

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

/** Capture drains its queue while the timed trajectory is visible on full-display sharing. */
internal object GuidePulse {
    @Volatile private var active = false
    @Volatile private var clearAfter = 0L
    fun start() { active = true }
    fun end() { clearAfter = SystemClock.elapsedRealtime() + 180; active = false }
    fun coversFrame() = active || SystemClock.elapsedRealtime() < clearAfter
}

internal class TrajectoryView(context: Context, private val start: GuidePoint, private val end: GuidePoint,
                              private val cell: Float) : View(context) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val origin = IntArray(2)

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(origin)
        canvas.save()
        canvas.translate(-origin[0].toFloat(), -origin[1].toFloat())
        val dx = end.x-start.x; val dy = end.y-start.y
        val length = hypot(dx,dy)
        if (length > 1) {
            val ux = dx/length; val uy = dy/length
            val head = min(cell*.31f, length*.28f)
            val radius = cell*.13f
            val baseX = end.x - ux*head; val baseY = end.y - uy*head
            for (outline in listOf(true,false)) {
                pen.color = if (outline) 0xff312414.toInt() else 0xffffcb65.toInt()
                pen.style = Paint.Style.STROKE; pen.strokeWidth = cell*(if (outline) .115f else .069f)
                canvas.drawCircle(start.x,start.y,radius,pen)
                canvas.drawLine(start.x+ux*radius,start.y+uy*radius,baseX,baseY,pen)
                path.reset(); path.moveTo(end.x,end.y)
                path.lineTo(baseX-uy*head*.61f,baseY+ux*head*.61f)
                path.lineTo(baseX+uy*head*.61f,baseY-ux*head*.61f); path.close()
                pen.style = if (outline) Paint.Style.FILL_AND_STROKE else Paint.Style.FILL
                pen.strokeWidth = cell*.055f; canvas.drawPath(path,pen)
            }
        }
        canvas.restore()
    }
}
