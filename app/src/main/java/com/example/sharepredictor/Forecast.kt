package com.example.sharepredictor

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Statistical forecasting helpers. These estimate a trend and a probable range;
 * they cannot know the future. Treat every output as an educated guess.
 */
object Forecast {

    class Result(
        val path: DoubleArray,   // expected price for day 1..h
        val lower: DoubleArray,  // ~95% lower bound
        val upper: DoubleArray,  // ~95% upper bound
        val dailyVol: Double     // std-dev of daily log returns
    )

    /** Holt's linear (double exponential) smoothing; returns final level and trend. */
    private fun holt(x: List<Double>, alpha: Double, beta: Double): Pair<Double, Double> {
        var level = x[0]
        var trend = x[1] - x[0]
        for (i in 1 until x.size) {
            val prevLevel = level
            level = alpha * x[i] + (1 - alpha) * (level + trend)
            trend = beta * (level - prevLevel) + (1 - beta) * trend
        }
        return Pair(level, trend)
    }

    /** Least-squares line through the points; returns slope and intercept. */
    private fun regression(y: List<Double>): Pair<Double, Double> {
        val n = y.size
        val mx = (n - 1) / 2.0
        val my = y.average()
        var num = 0.0
        var den = 0.0
        for (i in 0 until n) {
            num += (i - mx) * (y[i] - my)
            den += (i - mx) * (i - mx)
        }
        val slope = if (den == 0.0) 0.0 else num / den
        return Pair(slope, my - slope * mx)
    }

    fun volatility(prices: List<Double>, window: Int = 60): Double {
        val p = prices.takeLast(window + 1)
        if (p.size < 3) return 0.0
        val r = (1 until p.size).map { ln(p[it] / p[it - 1]) }
        val m = r.average()
        return sqrt(r.sumOf { (it - m) * (it - m) } / (r.size - 1))
    }

    /** Blend of Holt smoothing and a 60-day regression on log prices. */
    fun predict(prices: List<Double>, h: Int): Result {
        val logs = prices.map { ln(it) }
        val (level, trend) = holt(logs, 0.3, 0.05)
        val window = logs.takeLast(min(60, logs.size))
        val (slope, intercept) = regression(window)
        val last = window.size - 1
        val vol = volatility(prices)
        val path = DoubleArray(h)
        val lower = DoubleArray(h)
        val upper = DoubleArray(h)
        for (k in 1..h) {
            val holtF = level + k * trend
            val regF = intercept + slope * (last + k)
            val mid = 0.5 * holtF + 0.5 * regF
            val band = 1.96 * vol * sqrt(k.toDouble())
            path[k - 1] = exp(mid)
            lower[k - 1] = exp(mid - band)
            upper[k - 1] = exp(mid + band)
        }
        return Result(path, lower, upper, vol)
    }

    fun sma(p: List<Double>, n: Int): Double? =
        if (p.size < n) null else p.takeLast(n).average()

    /** Wilder's RSI. */
    fun rsi(p: List<Double>, n: Int = 14): Double? {
        if (p.size <= n) return null
        var gain = 0.0
        var loss = 0.0
        for (i in 1..n) {
            val d = p[i] - p[i - 1]
            if (d > 0) gain += d else loss -= d
        }
        gain /= n; loss /= n
        for (i in n + 1 until p.size) {
            val d = p[i] - p[i - 1]
            gain = (gain * (n - 1) + max(d, 0.0)) / n
            loss = (loss * (n - 1) + max(-d, 0.0)) / n
        }
        if (loss == 0.0) return 100.0
        return 100 - 100 / (1 + gain / loss)
    }

    /**
     * Honest self-check: replay the model on past data and count how often it
     * got the up/down direction right h days ahead. Returns (hits, tests).
     */
    fun backtest(prices: List<Double>, h: Int, tests: Int = 150): Pair<Int, Int> {
        var hits = 0
        var total = 0
        val start = max(120, prices.size - h - tests)
        for (t in start until prices.size - h) {
            val hist = prices.subList(0, t + 1)
            val f = predict(hist, h).path[h - 1]
            val now = prices[t]
            val actual = prices[t + h]
            if ((f > now) == (actual > now)) hits++
            total++
        }
        return Pair(hits, total)
    }
}
