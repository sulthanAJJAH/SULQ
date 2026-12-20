package com.example.data.repository

import com.example.data.local.SulqStorage
import com.example.data.model.ChartTimeframe
import com.example.data.model.FlowSummaryItem
import com.example.data.model.IdxStockMaster
import com.example.data.model.ScreenerMode
import com.example.data.model.ScreenerSignal
import com.example.data.model.StockQuote
import com.example.data.remote.YahooFinanceService
import com.example.data.util.IdxUtils
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.abs
import kotlin.math.roundToInt

class MarketRepository(
    private val yahooService: YahooFinanceService,
    private val storage: SulqStorage
) {

    private var universeCache: List<IdxStockMaster> = emptyList()

    suspend fun getUniverse(): List<IdxStockMaster> {
        if (universeCache.isEmpty()) {
            universeCache = storage.loadUniverse()
        }
        return universeCache
    }

    suspend fun lookupMaster(code: String): IdxStockMaster? {
        val clean = IdxUtils.displayCodeFromSymbol(code)
        return getUniverse().firstOrNull { it.code.equals(clean, ignoreCase = true) }
    }

    suspend fun fetchIndex(
        symbol: String,
        timeframe: ChartTimeframe
    ): Result<StockQuote> {
        val name = when (symbol) {
            "^JKSE" -> "Indeks Harga Saham Gabungan"
            "^JKLQ45" -> "Indeks LQ45 BEI"
            else -> symbol
        }
        return yahooService.fetchChartQuote(
            symbol = symbol,
            timeframe = timeframe,
            companyName = name,
            sector = "Indeks BEI"
        )
    }

    suspend fun fetchStockQuote(
        codeOrSymbol: String,
        timeframe: ChartTimeframe = ChartTimeframe.D1
    ): Result<StockQuote> {
        val symbol = IdxUtils.normalizeIdxSymbol(codeOrSymbol)
        val master = lookupMaster(symbol)
        return yahooService.fetchChartQuote(
            symbol = symbol,
            timeframe = timeframe,
            companyName = master?.name.orEmpty(),
            sector = master?.sector.orEmpty()
        )
    }

    suspend fun fetchBatchQuotes(codes: List<String>): Map<String, StockQuote> = coroutineScope {
        val semaphore = Semaphore(4)
        val results = codes.distinct().map { code ->
            async {
                semaphore.withPermit {
                    fetchStockQuote(code, ChartTimeframe.D1).getOrNull()
                }
            }
        }.awaitAll()

        val map = LinkedHashMap<String, StockQuote>()
        results.filterNotNull().forEach { map[it.symbol] = it }
        map
    }

    suspend fun loadCachedQuotes(): Map<String, StockQuote> = storage.loadCachedQuotes()
    suspend fun saveCachedQuotes(quotes: Collection<StockQuote>) = storage.cacheQuotes(quotes)
    suspend fun loadWatchlist(): List<String> = storage.loadWatchlist()
    suspend fun saveWatchlist(codes: List<String>) = storage.saveWatchlist(codes)

    /**
     * Computes live BSJP (Beli Sore Jual Pagi) or BPJS (Beli Pagi Jual Sore) signals
     * strictly from real Yahoo Finance intraday OHLCV quotes.
     */
    fun computeScreenerSignals(
        quotes: Collection<StockQuote>,
        mode: ScreenerMode,
        defaultLots: Int = 10
    ): List<ScreenerSignal> {
        return quotes
            .filter { !it.isIndex && it.price > 0.0 && it.prevClose > 0.0 }
            .map { q ->
                val range = (q.dayHigh - q.dayLow).coerceAtLeast(IdxUtils.tickSize(q.price))
                val intradayPos = ((q.price - q.dayLow) / range).coerceIn(0.0, 1.0) * 100.0
                val volatilityPct = (range / q.prevClose) * 100.0
                val changePct = q.changePercent
                val valueBillions = q.valueEstimateIdr / 1_000_000_000.0
                val liquidityScore = (valueBillions / 150.0).coerceIn(0.0, 1.0) * 25.0

                val score: Int
                val entryLow: Double
                val entryHigh: Double
                val target: Double
                val cutLoss: Double
                val rationale: String

                if (mode == ScreenerMode.BSJP) {
                    // BSJP favors strong afternoon close near high, moderate-high green momentum, liquid value
                    val momentumPart = when {
                        changePct in 0.8..7.5 -> 30.0
                        changePct in 0.0..0.8 -> 18.0
                        changePct > 7.5 -> 20.0 // chasing risk
                        else -> 8.0
                    }
                    val closeStrength = (intradayPos / 100.0) * 35.0
                    val volBonus = (volatilityPct.coerceIn(1.0, 8.0) / 8.0) * 10.0
                    score = (momentumPart + closeStrength + liquidityScore + volBonus).roundToInt().coerceIn(20, 98)

                    entryLow = IdxUtils.roundToTick(q.price * 0.992, roundUp = false)
                    entryHigh = IdxUtils.roundToTick(q.price, roundUp = false)
                    target = IdxUtils.roundToTick(q.price * 1.028, roundUp = true)
                    // Tight gap-down protection for morning open
                    cutLoss = IdxUtils.roundToTick(q.price * 0.975, roundUp = false)
                    rationale = buildString {
                        append("Posisi harga di ${intradayPos.roundToInt()}% range harian")
                        if (intradayPos >= 70) append(" (dekat high, minat beli sore terjaga)")
                        else append(" (pantau konfirmasi close 15:50 WIB)")
                        append(". Nilai ${IdxUtils.formatCompactValueIdr(q.valueEstimateIdr)}.")
                    }
                } else {
                    // BPJS favors early dip/rebound or breakout opening momentum with healthy intraday range
                    val reboundPart = when {
                        changePct in -1.5..4.5 -> 28.0
                        changePct > 4.5 -> 18.0
                        else -> 12.0
                    }
                    val rangePart = (volatilityPct.coerceIn(1.2, 6.5) / 6.5) * 32.0
                    val positionPart = if (intradayPos in 25.0..75.0) 15.0 else 8.0
                    score = (reboundPart + rangePart + positionPart + liquidityScore).roundToInt().coerceIn(20, 96)

                    entryLow = IdxUtils.roundToTick(maxOf(q.dayLow, q.price * 0.988), roundUp = false)
                    entryHigh = IdxUtils.roundToTick(q.price * 1.004, roundUp = true)
                    target = IdxUtils.roundToTick(q.price * 1.032, roundUp = true)
                    cutLoss = IdxUtils.roundToTick(q.price * 0.978, roundUp = false)
                    rationale = "Volatilitas intraday ${"%.2f".format(volatilityPct)}% " +
                        "dengan estimasi likuiditas ${IdxUtils.formatCompactValueIdr(q.valueEstimateIdr)}. " +
                        "Fokus area pullback sesi I."
                }

                val midEntry = (entryLow + entryHigh) / 2.0
                val feeBreakdown = IdxUtils.calculateFeeBreakdown(
                    buyPrice = midEntry,
                    sellPrice = target,
                    lots = defaultLots
                )
                val risk = (midEntry - cutLoss).coerceAtLeast(IdxUtils.tickSize(midEntry))
                val reward = (target - midEntry).coerceAtLeast(0.0)
                val rr = reward / risk

                val signalTag = when {
                    score >= 76 -> "Strong Signal"
                    score >= 60 -> "Watchlist"
                    else -> "Speculative"
                }

                ScreenerSignal(
                    quote = q,
                    mode = mode,
                    score = score,
                    signalTag = signalTag,
                    entryLow = entryLow,
                    entryHigh = entryHigh,
                    targetPrice = target,
                    cutLossPrice = cutLoss,
                    riskReward = rr,
                    intradayPositionPct = intradayPos,
                    rangeVolatilityPct = volatilityPct,
                    estimatedFeeBreakdown = feeBreakdown,
                    rationale = rationale
                )
            }
            .sortedByDescending { it.score }
    }

    /**
     * Derives transparent intraday accumulation/distribution flow estimate from LIVE OHLCV deltas.
     * Note: Real IDX broker codes require licensed IDX data feeds; this metric reflects intraday buying/selling pressure.
     */
    fun computeFlowItems(quotes: Collection<StockQuote>): List<FlowSummaryItem> {
        return quotes
            .filter { !it.isIndex && it.price > 0.0 }
            .map { q ->
                var upVol = 0L
                var downVol = 0L
                var pvSum = 0.0
                var volSum = 0L

                val pts = q.points
                for (i in pts.indices) {
                    val p = pts[i]
                    val prev = if (i > 0) pts[i - 1].close else q.prevClose
                    val typical = (p.high + p.low + p.close) / 3.0
                    pvSum += typical * p.volume
                    volSum += p.volume
                    if (p.close >= prev) upVol += p.volume else downVol += p.volume
                }

                val vwapEst = if (volSum > 0L) pvSum / volSum else (q.open + q.dayHigh + q.dayLow + q.price) / 4.0
                val totalDirVol = (upVol + downVol).coerceAtLeast(1L)
                val buyRatio = upVol.toDouble() / totalDirVol.toDouble()

                // Combine candle position & directional volume delta
                val range = (q.dayHigh - q.dayLow).coerceAtLeast(IdxUtils.tickSize(q.price))
                val closePos = ((q.price - q.dayLow) / range).coerceIn(0.0, 1.0)
                val blendedBuyPct = if (upVol + downVol > 0L) {
                    ((buyRatio * 0.65) + (closePos * 0.35))
                } else {
                    closePos
                }.coerceIn(0.05, 0.95)

                val pressureScore = ((blendedBuyPct - 0.5) * 200.0).coerceIn(-100.0, 100.0)
                val label = when {
                    pressureScore >= 38.0 -> "Akumulasi Kuat"
                    pressureScore >= 12.0 -> "Akumulasi"
                    pressureScore <= -38.0 -> "Distribusi Kuat"
                    pressureScore <= -12.0 -> "Distribusi"
                    else -> "Netral"
                }

                FlowSummaryItem(
                    quote = q,
                    pressureScore = pressureScore,
                    flowLabel = label,
                    vwapEstimate = vwapEst,
                    buyVolumeEstPct = (blendedBuyPct * 100.0).roundToInt()
                )
            }
            .sortedByDescending { abs(it.pressureScore) }
    }
}
