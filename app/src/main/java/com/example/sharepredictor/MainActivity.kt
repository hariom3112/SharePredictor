package com.example.sharepredictor

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private lateinit var input: EditText
    private lateinit var exchange: Spinner
    private lateinit var horizon: Spinner
    private lateinit var status: TextView
    private lateinit var chart: ChartView
    private lateinit var result: TextView
    private val ui = Handler(Looper.getMainLooper())
    private val horizons = intArrayOf(5, 10, 20, 30)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }

        root.addView(TextView(this).apply {
            text = "Enter an NSE/BSE symbol (RELIANCE, TCS, HDFCBANK) or an index (NIFTY, SENSEX, BANKNIFTY)."
            textSize = 14f
        })

        input = EditText(this).apply {
            hint = "Symbol"
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { _, _, _ -> predictNow(); true }
        }
        root.addView(input)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        exchange = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, listOf("NSE", "BSE"))
        }
        horizon = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item,
                horizons.map { "$it trading days" })
            setSelection(1)
        }
        row.addView(exchange, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(horizon, LinearLayout.LayoutParams(0, -2, 1.4f))
        root.addView(row)

        root.addView(Button(this).apply {
            text = "Predict"
            setOnClickListener { predictNow() }
        })

        status = TextView(this).apply { setPadding(0, dp(8), 0, dp(8)); textSize = 15f }
        root.addView(status)

        chart = ChartView(this)
        root.addView(chart, LinearLayout.LayoutParams(-1, dp(260)))

        result = TextView(this).apply {
            textSize = 15f
            setPadding(0, dp(12), 0, dp(12))
            setTextIsSelectable(true)
        }
        root.addView(result)

        root.addView(TextView(this).apply {
            text = "⚠ This is a statistical estimate based only on past prices. It cannot foresee news, " +
                "results or market shocks and is not investment advice. Data: Yahoo Finance (may be delayed)."
            textSize = 12f
            setTextColor(Color.GRAY)
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun resolve(raw: String, bse: Boolean): String {
        val s = raw.trim().uppercase()
        return when (s.replace(" ", "")) {
            "NIFTY", "NIFTY50" -> "^NSEI"
            "SENSEX" -> "^BSESN"
            "BANKNIFTY", "NIFTYBANK" -> "^NSEBANK"
            "NIFTYIT" -> "^CNXIT"
            else -> if (s.startsWith("^") || s.contains(".")) s else s + if (bse) ".BO" else ".NS"
        }
    }

    private class Series(val name: String, val currency: String, val closes: List<Double>)

    private fun fetch(symbol: String): Series {
        val url = URL("https://query1.finance.yahoo.com/v8/finance/chart/" +
            URLEncoder.encode(symbol, "UTF-8") + "?range=2y&interval=1d")
        val c = url.openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
        c.connectTimeout = 15000
        c.readTimeout = 15000
        try {
            if (c.responseCode == 404) throw Exception("Symbol not found. Check spelling or exchange.")
            if (c.responseCode != 200) throw Exception("Server error ${c.responseCode}. Try again later.")
            val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val r = json.getJSONObject("chart").getJSONArray("result").getJSONObject(0)
            val meta = r.getJSONObject("meta")
            val raw = r.getJSONObject("indicators").getJSONArray("quote")
                .getJSONObject(0).getJSONArray("close")
            val closes = ArrayList<Double>()
            for (i in 0 until raw.length()) if (!raw.isNull(i)) closes.add(raw.getDouble(i))
            val name = meta.optString("longName", meta.optString("shortName", symbol))
            return Series(name, meta.optString("currency", "INR"), closes)
        } finally {
            c.disconnect()
        }
    }

    private fun predictNow() {
        val raw = input.text.toString()
        if (raw.isBlank()) { status.text = "Please enter a symbol."; return }
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(input.windowToken, 0)
        val symbol = resolve(raw, exchange.selectedItemPosition == 1)
        val h = horizons[horizon.selectedItemPosition]
        status.text = "Loading $symbol…"
        result.text = ""
        thread {
            try {
                val s = fetch(symbol)
                if (s.closes.size < 150) throw Exception("Not enough price history for $symbol.")
                val f = Forecast.predict(s.closes, h)
                val (hits, tests) = Forecast.backtest(s.closes, h)
                val text = report(s, f, h, hits, tests)
                ui.post {
                    status.text = "${s.name} ($symbol)"
                    status.setTypeface(null, Typeface.BOLD)
                    chart.setData(s.closes, f)
                    result.text = text
                }
            } catch (e: Exception) {
                ui.post { status.text = "Error: ${e.message ?: "network problem"}" }
            }
        }
    }

    private fun report(s: Series, f: Forecast.Result, h: Int, hits: Int, tests: Int): String {
        val p = s.closes
        val last = p.last()
        val target = f.path.last()
        val change = (target / last - 1) * 100
        val cur = if (s.currency == "INR") "₹" else s.currency + " "
        val sma20 = Forecast.sma(p, 20)
        val sma50 = Forecast.sma(p, 50)
        val sma200 = Forecast.sma(p, 200)
        val rsi = Forecast.rsi(p)

        var score = 0
        if (change > 1) score++ else if (change < -1) score--
        if (sma20 != null && sma50 != null) { if (sma20 > sma50) score++ else score-- }
        if (sma200 != null) { if (last > sma200) score++ else score-- }
        if (rsi != null) { if (rsi > 70) score-- else if (rsi < 30) score++ }
        val outlook = when {
            score >= 2 -> "Bullish 📈"
            score <= -2 -> "Bearish 📉"
            else -> "Neutral ↔"
        }
        val acc = if (tests > 0) hits * 100 / tests else 0

        fun m(v: Double) = String.format("%s%,.2f", cur, v)
        return buildString {
            appendLine("Last close: ${m(last)}")
            appendLine("Expected in $h trading days: ${m(target)} (${String.format("%+.2f", change)}%)")
            appendLine("Likely range (95%): ${m(f.lower.last())} – ${m(f.upper.last())}")
            appendLine()
            appendLine("Overall outlook: $outlook")
            appendLine()
            appendLine("Indicators")
            sma20?.let { appendLine("• 20-day avg: ${m(it)}") }
            sma50?.let { appendLine("• 50-day avg: ${m(it)}") }
            sma200?.let { appendLine("• 200-day avg: ${m(it)} (price ${if (last > it) "above" else "below"})") }
            rsi?.let {
                val tag = when { it > 70 -> "overbought"; it < 30 -> "oversold"; else -> "normal" }
                appendLine("• RSI(14): ${String.format("%.1f", it)} ($tag)")
            }
            appendLine("• Daily volatility: ${String.format("%.2f", f.dailyVol * 100)}%")
            appendLine()
            appendLine("Model track record: direction correct $acc% of the time over the last $tests tests " +
                "($h-day horizon). Around 50% means it's no better than a coin flip for this share.")
        }
    }
}
