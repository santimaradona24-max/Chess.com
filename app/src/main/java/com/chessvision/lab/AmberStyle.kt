package com.chessvision.lab

import android.content.Context
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.View

internal object AmberStyle {
    fun enamel(context: Context, corner: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(88,50,40), Color.rgb(56,31,33), Color.rgb(34,25,30))).apply {
            cornerRadius = corner * context.resources.displayMetrics.density
            setStroke(context.resources.displayMetrics.density.toInt().coerceAtLeast(1), Color.rgb(178,130,79))
        }
}

/** Printed board detail and a die-stamped knight, shared with the compact guide. */
internal class AmberCrest(context: Context): View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knight = context.getDrawable(R.drawable.knight_medallion)
    override fun onDraw(canvas: Canvas) {
        val cell = width / 8f
        paint.color = 0xff43272c.toInt()
        canvas.drawColor(0xff302027.toInt())
        for (row in 0..3) for (col in 0..7) if ((row + col) % 2 == 0) {
            canvas.drawRect(col*cell, row*cell, (col+1)*cell, (row+1)*cell, paint)
        }
        val size = (minOf(width,height)*.86f).toInt()
        val left = width - size - (width * .065f).toInt()
        val top = (height-size)/2
        knight?.setBounds(left, top, left+size, top+size)
        knight?.draw(canvas)
    }
}
