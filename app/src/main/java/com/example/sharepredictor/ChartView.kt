package com.example.sharepredictor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** Simple price chart: history line, forecast dashed line, shaded range. */
class ChartView(context: Context) : View(context) {

    private var history: List<Double> = emptyList()
    private var forecast: Forecast.Result? = null
    private val d = resources.displayMetrics.density

    private val histPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(25, 118, 210); strokeWidth = 2 * d; style = Paint.Style.STROKE
    }
    private val fcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(230, 110, 0); strokeWidth = 2 * d; style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(8 * d, 5 * d), 0f)
    }
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(50, 230, 110, 0); style = Paint.Style.FILL
    }
    private val gridPaint = Paint().apply { color = Color.rgb(225, 225, 225); strokeWidth = d }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.DKGRAY; textSize = 11 * d
    }

    fun setData(prices: List<Double>, f: Forecast.Result) {
        history = prices.takeLast(120)
        forecast = f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val f = forecast ?: return
        if (history.size < 2) return
        val all = history + f.lower.toList() + f.upper.toList()
        val lo = all.min()
        val hi = all.max()
        val left = 4 * d
        val right = width - 52 * d
        val top = 8 * d
        val bottom = height - 8 * d
        val n = history.size + f.path.size
        fun x(i: Int) = left + (right - left) * i / (n - 1).toFloat()
        fun y(v: Double) = (bottom - (bottom - top) * ((v - lo) / (hi - lo))).toFloat()

        for (g in 0..4) {
            val v = lo + (hi - lo) * g / 4
            val yy = y(v)
            canvas.drawLine(left, yy, right, yy, gridPaint)
            canvas.drawText(String.format("%.1f", v), right + 4 * d, yy + 4 * d, textPaint)
        }

        val startIdx = history.size - 1
        val band = Path().apply {
            moveTo(x(startIdx), y(history.last()))
            for (k in f.upper.indices) lineTo(x(startIdx + k + 1), y(f.upper[k]))
            for (k in f.lower.indices.reversed()) lineTo(x(startIdx + k + 1), y(f.lower[k]))
            close()
        }
        canvas.drawPath(band, bandPaint)

        val hp = Path()
        history.forEachIndexed { i, v -> if (i == 0) hp.moveTo(x(i), y(v)) else hp.lineTo(x(i), y(v)) }
        canvas.drawPath(hp, histPaint)

        val fp = Path().apply {
            moveTo(x(startIdx), y(history.last()))
            for (k in f.path.indices) lineTo(x(startIdx + k + 1), y(f.path[k]))
        }
        canvas.drawPath(fp, fcPaint)
    }
}
