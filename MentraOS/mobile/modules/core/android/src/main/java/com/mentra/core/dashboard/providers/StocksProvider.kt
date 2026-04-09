package com.mentra.core.dashboard.providers

import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Fetches stock quotes from Finnhub's free API.
 * Free tier: 60 API calls/minute with a free API key.
 * https://finnhub.io/
 *
 * API key is stored in settings and plugged in by the user later.
 * Without a key, returns empty data gracefully.
 */
class StocksProvider {

    data class StockQuote(
        val symbol: String,
        val currentPrice: Double,
        val change: Double,
        val changePercent: Double
    )

    private val cache = ConcurrentHashMap<String, Pair<Long, StockQuote>>()
    private val CACHE_DURATION_MS = 5 * 60 * 1000L

    fun getQuotes(symbols: List<String>): List<StockQuote> {
        val apiKey = getApiKey()
        if (apiKey.isBlank()) {
            return symbols.map { StockQuote(it, 0.0, 0.0, 0.0) }
        }

        return symbols.mapNotNull { symbol ->
            getQuote(symbol, apiKey)
        }
    }

    fun formatForDisplay(quotes: List<StockQuote>): List<String> {
        return quotes.map { q ->
            val priceStr = if (q.currentPrice > 0) "$${String.format("%.1f", q.currentPrice)}" else "--"
            val arrow = if (q.change > 0) "^" else if (q.change < 0) "v" else "="
            val pctStr = if (q.currentPrice > 0) "${String.format("%.1f", q.changePercent)}%" else ""
            "${q.symbol} $priceStr $arrow$pctStr"
        }
    }

    private fun getQuote(symbol: String, apiKey: String): StockQuote? {
        val now = System.currentTimeMillis()
        val cached = cache[symbol]
        if (cached != null && (now - cached.first) < CACHE_DURATION_MS) {
            return cached.second
        }

        return try {
            val quote = fetchQuote(symbol, apiKey) ?: return cached?.second
            cache[symbol] = Pair(now, quote)
            quote
        } catch (e: Exception) {
            Bridge.log("StocksProvider: Error fetching $symbol: ${e.message}")
            cached?.second
        }
    }

    private fun fetchQuote(symbol: String, apiKey: String): StockQuote? {
        val urlStr = "https://finnhub.io/api/v1/quote?symbol=$symbol&token=$apiKey"
        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 10000
        conn.readTimeout = 10000

        return try {
            if (conn.responseCode != 200) {
                Bridge.log("StocksProvider: HTTP ${conn.responseCode} for $symbol")
                return null
            }

            val reader = BufferedReader(InputStreamReader(conn.inputStream))
            val response = reader.readText()
            reader.close()

            val json = JSONObject(response)
            val current = json.optDouble("c", 0.0)
            val change = json.optDouble("d", 0.0)
            val changePct = json.optDouble("dp", 0.0)

            if (current == 0.0) return null

            StockQuote(
                symbol = symbol,
                currentPrice = current,
                change = change,
                changePercent = changePct
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun getApiKey(): String {
        val stored = (GlassesStore.get("core", "dashboard_finnhub_key") as? String) ?: ""
        if (stored.isNotBlank()) return stored
        return BuildConfig.FINNHUB_KEY
    }

    private object BuildConfig {
        const val FINNHUB_KEY = "d722d59r01qjeeefks4gd722d59r01qjeeefks50"
    }
}
