package com.example.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class IdxStockMaster(
    val code: String,
    val name: String,
    val sector: String,
    val isLq45: Boolean = false
)

enum class ChartTimeframe(
    val label: String,
    val yahooRange: String,
    val yahooInterval: String
) {
    D1("1D", "1d", "5m"),
    W1("1W", "5d", "15m"),
    M1("1M", "1mo", "1d"),
    M3("3M", "3mo", "1d"),
    YTD("YTD", "ytd", "1d"),
    Y1("1Y", "1y", "1wk")
}

@Immutable
data class ChartPoint(
    val timestampSec: Long,
    val close: Double,
    val open: Double = close,
    val high: Double = close,
    val low: Double = close,
    val volume: Long = 0L
)

@Immutable
data class StockQuote(
    val symbol: String,            // e.g. BBCA.JK or ^JKSE
    val code: String,              // e.g. BBCA or IHSG
    val name: String,
    val sector: String = "",
    val price: Double,
    val prevClose: Double,
    val open: Double,
    val dayHigh: Double,
    val dayLow: Double,
    val volume: Long,
    val valueEstimateIdr: Double,  // approx price * volume
    val week52High: Double = 0.0,
    val week52Low: Double = 0.0,
    val currency: String = "IDR",
    val marketTimeSec: Long = 0L,
    val points: List<ChartPoint> = emptyList(),
    val lastUpdatedMs: Long = 0L,
    val isCached: Boolean = false
) {
    val change: Double get() = price - prevClose
    val changePercent: Double get() = if (prevClose > 0.0) ((price - prevClose) / prevClose) * 100.0 else 0.0
    val isPositive: Boolean get() = change >= 0.0
    val isIndex: Boolean get() = symbol.startsWith("^")
}

@Immutable
data class MarketStatusInfo(
    val isOpen: Boolean,
    val sessionLabel: String,
    val badgeText: String,
    val wibClockText: String,
    val wibDateText: String,
    val bsjpWindowStatus: String,
    val isBsjpEntryActive: Boolean,
    val isBsjpExitActive: Boolean,
    val bpjsWindowStatus: String,
    val isBpjsEntryActive: Boolean,
    val isBpjsExitActive: Boolean
)

enum class ScreenerMode(val title: String, val subtitle: String) {
    BSJP("BSJP", "Beli Sore Jual Pagi"),
    BPJS("BPJS", "Beli Pagi Jual Sore")
}

@Immutable
data class FeeBreakdown(
    val buyPrice: Double,
    val sellPrice: Double,
    val lots: Int,
    val grossBuy: Double,
    val buyFee: Double,            // 0.15%
    val totalBuyCost: Double,
    val grossSell: Double,
    val sellFee: Double,           // 0.25%
    val netSellProceeds: Double,
    val netProfitIdr: Double,
    val netProfitPercent: Double,
    val breakevenPrice: Double
)

@Immutable
data class ScreenerSignal(
    val quote: StockQuote,
    val mode: ScreenerMode,
    val score: Int,                // 0..100
    val signalTag: String,         // Strong / Watch / Speculative
    val entryLow: Double,
    val entryHigh: Double,
    val targetPrice: Double,
    val cutLossPrice: Double,      // gap-down protection
    val riskReward: Double,
    val intradayPositionPct: Double, // (price - low) / (high - low)
    val rangeVolatilityPct: Double,
    val estimatedFeeBreakdown: FeeBreakdown,
    val rationale: String
)

@Immutable
data class FlowSummaryItem(
    val quote: StockQuote,
    val pressureScore: Double,     // -100 (Distribusi) .. +100 (Akumulasi)
    val flowLabel: String,         // Akumulasi Kuat / Akumulasi / Netral / Distribusi
    val vwapEstimate: Double,
    val buyVolumeEstPct: Int
)

@Immutable
data class NewsArticle(
    val id: String,
    val title: String,
    val source: String,
    val link: String,
    val pubDateRaw: String,
    val pubTimeWib: String,
    val relativeTimeLabel: String,
    val pubEpochMs: Long,
    val summary: String,
    val thumbnailUrl: String?
)

@Immutable
data class AiStructuredAnalysis(
    val code: String,
    val verdict: String,           // BUY ON WEAKNESS / SPECULATIVE BUY / HOLD / WAIT & SEE
    val confidenceScore: Int,
    val strategyFit: String,       // BSJP / BPJS / SWING
    val entryArea: String,
    val targetArea: String,
    val cutLossMorning: String,
    val gapDownRiskNote: String,
    val feeNetEstimate: String,
    val summaryPoints: List<String>,
    val riskWarning: String,
    val generatedAtWib: String
)

@Immutable
data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampWib: String,
    val isStreaming: Boolean = false,
    val isError: Boolean = false
)

sealed interface AiPanelState {
    data object Idle : AiPanelState
    data object Loading : AiPanelState
    data class Success(val analysis: AiStructuredAnalysis) : AiPanelState
    data class Error(val message: String) : AiPanelState
}

enum class WalletTxType(val label: String) {
    DEPOSIT("Deposit"),
    WITHDRAW("Withdraw"),
    EIPO_ORDER("e-IPO Lock"),
    EIPO_REFUND("e-IPO Refund")
}

@Immutable
data class WalletTransaction(
    val id: String,
    val type: WalletTxType,
    val amountIdr: Double,
    val note: String,
    val timestampWib: String
)

@Immutable
data class WalletState(
    val tradingBalanceIdr: Double = 100_000_000.0,
    val equityValueIdr: Double = 100_000_000.0,
    val isTemporarilyLocked: Boolean = false,
    val transactions: List<WalletTransaction> = emptyList()
)

@Immutable
data class EipoTimelineStep(
    val title: String,
    val subtitle: String,
    val dateLabel: String,
    val isDone: Boolean,
    val isCurrent: Boolean
)

@Immutable
data class EipoOrder(
    val orderId: String,
    val ticker: String,
    val companyName: String,
    val statusBadge: String,       // CONFIRMED / ALLOTTED / COMPLETED
    val allocationType: String,    // Pool / Fixed
    val lotOrdered: Int,
    val warrantBonusLots: Int,
    val pricePerShare: Double,
    val orderValueIdr: Double,
    val isCompleted: Boolean,
    val timeline: List<EipoTimelineStep>
)

sealed interface DataLoadState<out T> {
    data object Loading : DataLoadState<Nothing>
    data class Success<T>(val data: T, val isFromCache: Boolean = false) : DataLoadState<T>
    data class Error(val message: String) : DataLoadState<Nothing>
}
