package com.example.data.remote

import android.util.Log
import com.example.data.model.ChartPoint
import com.example.data.model.ChartTimeframe
import com.example.data.model.StockQuote
import com.example.data.util.IdxUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "YahooFinanceService"

class YahooFinanceService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val hosts = listOf(
        "https://query1.finance.yahoo.com",
        "https://query2.finance.yahoo.com"
    )

    suspend fun fetchChartQuote(
        symbol: String,
        timeframe: ChartTimeframe = ChartTimeframe.D1,
        companyName: String = "",
        sector: String = ""
    ): Result<StockQuote> = withContext(Dispatchers.IO) {
        val encodedSymbol = URLEncoder.encode(symbol, "UTF-8")
        var lastError: Exception? = null

        for (attempt in 0 until 2) {
            val host = hosts[attempt % hosts.size]
            val url = "$host/v8/finance/chart/$encodedSymbol?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}&includePrePost=false"
            try {
                val request = Request.Builder()
                    .url(url)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    )
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("HTTP ${response.code} dari Yahoo Finance untuk $symbol")
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        throw IllegalStateException("Respons kosong dari Yahoo Finance untuk $symbol")
                    }
                    val parsed = parseChartResponse(
                        jsonBody = body,
                        requestedSymbol = symbol,
                        companyName = companyName,
                        sector = sector
                    )
                    return@withContext Result.success(parsed)
                }
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Attempt ${attempt + 1} failed for $symbol on $host: ${e.message}")
                if (attempt < 1) {
                    delay(450L * (attempt + 1)) // Exponential backoff
                }
            }
        }

        Result.failure(lastError ?: IllegalStateException("Gagal memuat data $symbol"))
    }

    private fun parseChartResponse(
        jsonBody: String,
        requestedSymbol: String,
        companyName: String,
        sector: String
    ): StockQuote {
        val root = JSONObject(jsonBody)
        val chart = root.getJSONObject("chart")
        val errorObj = chart.optJSONObject("error")
        if (errorObj != null) {
            val desc = errorObj.optString("description", "Symbol tidak ditemukan")
            throw IllegalStateException(desc)
        }

        val results = chart.optJSONArray("result")
            ?: throw IllegalStateException("Data chart tidak tersedia untuk $requestedSymbol")
        if (results.length() == 0) {
            throw IllegalStateException("Hasil kosong untuk $requestedSymbol")
        }

        val item = results.getJSONObject(0)
        val meta = item.getJSONObject("meta")

        val timestamps = item.optJSONArray("timestamp")
        val indicators = item.optJSONObject("indicators")
        val quoteArr = indicators?.optJSONArray("quote")
        val quoteObj = if (quoteArr != null && quoteArr.length() > 0) quoteArr.getJSONObject(0) else null

        val closes = quoteObj?.optJSONArray("close")
        val opens = quoteObj?.optJSONArray("open")
        val highs = quoteObj?.optJSONArray("high")
        val lows = quoteObj?.optJSONArray("low")
        val volumes = quoteObj?.optJSONArray("volume")

        val points = mutableListOf<ChartPoint>()
        if (timestamps != null && closes != null) {
            for (i in 0 until timestamps.length()) {
                val closeVal = if (!closes.isNull(i)) closes.optDouble(i, Double.NaN) else Double.NaN
                if (closeVal.isNaN() || closeVal <= 0.0) continue
                val ts = timestamps.optLong(i, 0L)
                val openVal = if (opens != null && !opens.isNull(i)) opens.optDouble(i, closeVal) else closeVal
                val highVal = if (highs != null && !highs.isNull(i)) highs.optDouble(i, closeVal) else closeVal
                val lowVal = if (lows != null && !lows.isNull(i)) lows.optDouble(i, closeVal) else closeVal
                val volVal = if (volumes != null && !volumes.isNull(i)) volumes.optLong(i, 0L) else 0L
                points.add(
                    ChartPoint(
                        timestampSec = ts,
                        close = closeVal,
                        open = if (openVal.isNaN()) closeVal else openVal,
                        high = if (highVal.isNaN()) closeVal else highVal,
                        low = if (lowVal.isNaN()) closeVal else lowVal,
                        volume = volVal
                    )
                )
            }
        }

        val lastPrice = meta.optDouble("regularMarketPrice", points.lastOrNull()?.close ?: 0.0)
        val prevClose = meta.optDouble(
            "chartPreviousClose",
            meta.optDouble("previousClose", points.firstOrNull()?.open ?: lastPrice)
        )
        val openPrice = meta.optDouble("regularMarketOpen", points.firstOrNull()?.open ?: lastPrice)
        val dayHigh = meta.optDouble("regularMarketDayHigh", points.maxOfOrNull { it.high } ?: lastPrice)
        val dayLow = meta.optDouble("regularMarketDayLow", points.minOfOrNull { it.low } ?: lastPrice)
        val metaVolume = meta.optLong("regularMarketVolume", 0L)
        val totalPointVol = points.sumOf { it.volume }
        val effectiveVolume = if (metaVolume > 0L) metaVolume else totalPointVol

        val week52High = meta.optDouble("fiftyTwoWeekHigh", 0.0)
        val week52Low = meta.optDouble("fiftyTwoWeekLow", 0.0)
        val currency = meta.optString("currency", "IDR")
        val marketTime = meta.optLong("regularMarketTime", points.lastOrNull()?.timestampSec ?: 0L)
        val shortName = meta.optString("shortName", meta.optString("longName", ""))

        val finalSymbol = meta.optString("symbol", requestedSymbol)
        val code = IdxUtils.displayCodeFromSymbol(finalSymbol)
        val resolvedName = companyName.ifBlank { shortName.ifBlank { code } }

        val valueEst = if (finalSymbol.startsWith("^")) {
            effectiveVolume.toDouble()
        } else {
            lastPrice * effectiveVolume.toDouble()
        }

        return StockQuote(
            symbol = finalSymbol,
            code = code,
            name = resolvedName,
            sector = sector,
            price = lastPrice,
            prevClose = if (prevClose > 0.0) prevClose else lastPrice,
            open = if (openPrice > 0.0) openPrice else lastPrice,
            dayHigh = if (dayHigh > 0.0) dayHigh else lastPrice,
            dayLow = if (dayLow > 0.0) dayLow else lastPrice,
            volume = effectiveVolume,
            valueEstimateIdr = valueEst,
            week52High = week52High,
            week52Low = week52Low,
            currency = currency,
            marketTimeSec = marketTime,
            points = points,
            lastUpdatedMs = System.currentTimeMillis(),
            isCached = false
        )
    }
}
