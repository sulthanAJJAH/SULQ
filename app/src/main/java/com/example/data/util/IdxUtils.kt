package com.example.data.util

import com.example.data.model.FeeBreakdown
import com.example.data.model.MarketStatusInfo
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

object IdxUtils {

    val WIB_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")
    private val ID_LOCALE = Locale.forLanguageTag("id-ID")

    const val BUY_FEE_RATE = 0.0015   // 0.15%
    const val SELL_FEE_RATE = 0.0025  // 0.25%
    const val SHARES_PER_LOT = 100

    private val integerFormat = DecimalFormat("#,##0", DecimalFormatSymbols(ID_LOCALE))
    private val decimal2Format = DecimalFormat("#,##0.00", DecimalFormatSymbols(ID_LOCALE))
    private val percentFormat = DecimalFormat("0.00", DecimalFormatSymbols(ID_LOCALE))

    fun getCurrentMarketStatus(nowMs: Long = System.currentTimeMillis()): MarketStatusInfo {
        val cal = Calendar.getInstance(WIB_ZONE).apply { timeInMillis = nowMs }
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val isWeekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        val isFriday = dayOfWeek == Calendar.FRIDAY

        // IDX regular trading hours in WIB (Asia/Jakarta):
        // Mon-Thu: 08:45-09:00 Pre-open, 09:00-12:00 Session I, 12:00-13:30 Break, 13:30-16:00 Session II, 16:00-16:15 Post-close
        // Friday:  08:45-09:00 Pre-open, 09:00-11:30 Session I, 11:30-14:00 Break, 14:00-16:00 Session II, 16:00-16:15 Post-close
        val session1End = if (isFriday) 11 * 60 + 30 else 12 * 60
        val session2Start = if (isFriday) 14 * 60 else 13 * 60 + 30

        val isOpen: Boolean
        val sessionLabel: String
        val badgeText: String

        when {
            isWeekend -> {
                isOpen = false
                sessionLabel = "Akhir Pekan (BEI Tutup)"
                badgeText = "MARKET CLOSED"
            }
            minuteOfDay in (8 * 60 + 45) until (9 * 60) -> {
                isOpen = false
                sessionLabel = "Pra-Pembukaan (08:45–09:00)"
                badgeText = "PRE-OPEN"
            }
            minuteOfDay in (9 * 60) until session1End -> {
                isOpen = true
                sessionLabel = "Sesi I Berlangsung"
                badgeText = "MARKET OPEN"
            }
            minuteOfDay in session1End until session2Start -> {
                isOpen = false
                sessionLabel = "Istirahat Siang"
                badgeText = "ISTIRAHAT"
            }
            minuteOfDay in session2Start until (16 * 60) -> {
                isOpen = true
                sessionLabel = "Sesi II Berlangsung"
                badgeText = "MARKET OPEN"
            }
            minuteOfDay in (16 * 60) until (16 * 60 + 15) -> {
                isOpen = true
                sessionLabel = "Pasca-Penutupan (16:00–16:15)"
                badgeText = "MARKET OPEN"
            }
            else -> {
                isOpen = false
                sessionLabel = "Di Luar Jam Bursa (09:00–16:15 WIB)"
                badgeText = "MARKET CLOSED"
            }
        }

        // BSJP: Entry 15:30–15:55, Jual 09:00–09:30
        val isBsjpEntry = !isWeekend && minuteOfDay in (15 * 60 + 30)..(15 * 60 + 55)
        val isBsjpExit = !isWeekend && minuteOfDay in (9 * 60)..(9 * 60 + 30)
        val bsjpStatus = when {
            isBsjpEntry -> "JENDELA ENTRY AKTIF (15:30–15:55)"
            isBsjpExit -> "JENDELA JUAL PAGI AKTIF (09:00–09:30)"
            else -> "Standby • Entry 15:30–15:55 | Jual 09:00–09:30"
        }

        // BPJS: Entry 09:05–09:45, Jual 15:30–15:55
        val isBpjsEntry = !isWeekend && minuteOfDay in (9 * 60 + 5)..(9 * 60 + 45)
        val isBpjsExit = !isWeekend && minuteOfDay in (15 * 60 + 30)..(15 * 60 + 55)
        val bpjsStatus = when {
            isBpjsEntry -> "JENDELA ENTRY PAGI AKTIF (09:05–09:45)"
            isBpjsExit -> "JENDELA JUAL SORE AKTIF (15:30–15:55)"
            else -> "Standby • Entry 09:05–09:45 | Jual 15:30–15:55"
        }

        val clockFmt = SimpleDateFormat("HH:mm:ss 'WIB'", ID_LOCALE).apply { timeZone = WIB_ZONE }
        val dateFmt = SimpleDateFormat("EEE, dd MMM yyyy", ID_LOCALE).apply { timeZone = WIB_ZONE }
        val dateObj = Date(nowMs)

        return MarketStatusInfo(
            isOpen = isOpen,
            sessionLabel = sessionLabel,
            badgeText = badgeText,
            wibClockText = clockFmt.format(dateObj),
            wibDateText = dateFmt.format(dateObj),
            bsjpWindowStatus = bsjpStatus,
            isBsjpEntryActive = isBsjpEntry,
            isBsjpExitActive = isBsjpExit,
            bpjsWindowStatus = bpjsStatus,
            isBpjsEntryActive = isBpjsEntry,
            isBpjsExitActive = isBpjsExit
        )
    }

    /** BEI tick size rules (Fraksi Harga BEI) */
    fun tickSize(price: Double): Double = when {
        price < 200.0 -> 1.0
        price < 500.0 -> 2.0
        price < 2000.0 -> 5.0
        price < 5000.0 -> 10.0
        else -> 25.0
    }

    fun roundToTick(price: Double, roundUp: Boolean = false): Double {
        if (price <= 0.0) return 0.0
        val tick = tickSize(price)
        return if (roundUp) {
            ceil(price / tick) * tick
        } else {
            floor(price / tick) * tick
        }
    }

    /** BEI Symmetric Auto Rejection Limits (ARA / ARB) */
    fun calculateAraArb(prevClose: Double): Pair<Double, Double> {
        if (prevClose <= 0.0) return 0.0 to 0.0
        val limitPct = when {
            prevClose <= 200.0 -> 0.35
            prevClose <= 5000.0 -> 0.25
            else -> 0.20
        }
        val rawAra = prevClose * (1.0 + limitPct)
        val rawArb = prevClose * (1.0 - limitPct)
        val ara = roundToTick(rawAra, roundUp = false) // ARA cannot exceed max %
        val arb = roundToTick(rawArb, roundUp = true).coerceAtLeast(50.0) // Floor Rp50 (regular board)
        return ara to arb
    }

    /** Exact BEI fee calculation: Buy 0.15%, Sell 0.25% */
    fun calculateFeeBreakdown(buyPrice: Double, sellPrice: Double, lots: Int): FeeBreakdown {
        val safeLots = lots.coerceAtLeast(1)
        val shares = safeLots * SHARES_PER_LOT
        val grossBuy = buyPrice * shares
        val buyFee = grossBuy * BUY_FEE_RATE
        val totalBuyCost = grossBuy + buyFee

        val grossSell = sellPrice * shares
        val sellFee = grossSell * SELL_FEE_RATE
        val netSellProceeds = grossSell - sellFee

        val netProfitIdr = netSellProceeds - totalBuyCost
        val netProfitPercent = if (totalBuyCost > 0.0) (netProfitIdr / totalBuyCost) * 100.0 else 0.0

        // Breakeven price: P_sell * (1 - 0.0025) = P_buy * (1 + 0.0015)
        val rawBreakeven = buyPrice * (1.0 + BUY_FEE_RATE) / (1.0 - SELL_FEE_RATE)
        val breakeven = roundToTick(rawBreakeven, roundUp = true)

        return FeeBreakdown(
            buyPrice = buyPrice,
            sellPrice = sellPrice,
            lots = safeLots,
            grossBuy = grossBuy,
            buyFee = buyFee,
            totalBuyCost = totalBuyCost,
            grossSell = grossSell,
            sellFee = sellFee,
            netSellProceeds = netSellProceeds,
            netProfitIdr = netProfitIdr,
            netProfitPercent = netProfitPercent,
            breakevenPrice = breakeven
        )
    }

    fun formatStockPrice(price: Double, isIndex: Boolean = false): String {
        return if (isIndex) decimal2Format.format(price) else integerFormat.format(price.roundToLong())
    }

    fun formatRupiah(amount: Double): String {
        val prefix = if (amount < 0) "-Rp" else "Rp"
        return "$prefix${integerFormat.format(kotlin.math.abs(amount).roundToLong())}"
    }

    fun formatSignedChange(change: Double, isIndex: Boolean = false): String {
        val sign = if (change > 0) "+" else if (change < 0) "-" else ""
        val absVal = kotlin.math.abs(change)
        val body = if (isIndex) decimal2Format.format(absVal) else integerFormat.format(absVal.roundToLong())
        return "$sign$body"
    }

    fun formatSignedPercent(pct: Double): String {
        val sign = if (pct > 0) "+" else if (pct < 0) "-" else ""
        return "$sign${percentFormat.format(kotlin.math.abs(pct))}%"
    }

    fun formatCompactVolume(shares: Long): String {
        val lots = shares / SHARES_PER_LOT
        return formatCompactNumber(lots.toDouble()) + " lot"
    }

    fun formatCompactValueIdr(valueIdr: Double): String {
        return when {
            valueIdr >= 1_000_000_000_000.0 -> "Rp${decimal2Format.format(valueIdr / 1_000_000_000_000.0)} T"
            valueIdr >= 1_000_000_000.0 -> "Rp${decimal2Format.format(valueIdr / 1_000_000_000.0)} M"
            valueIdr >= 1_000_000.0 -> "Rp${decimal2Format.format(valueIdr / 1_000_000.0)} Jt"
            else -> formatRupiah(valueIdr)
        }
    }

    fun formatCompactNumber(value: Double): String {
        return when {
            value >= 1_000_000_000.0 -> "${decimal2Format.format(value / 1_000_000_000.0)}B"
            value >= 1_000_000.0 -> "${decimal2Format.format(value / 1_000_000.0)}M"
            value >= 1_000.0 -> "${decimal2Format.format(value / 1_000.0)}K"
            else -> integerFormat.format(value.roundToLong())
        }
    }

    fun formatTimestampWib(epochSec: Long, includeDate: Boolean = false): String {
        if (epochSec <= 0L) return "--:-- WIB"
        val pattern = if (includeDate) "dd MMM HH:mm 'WIB'" else "HH:mm 'WIB'"
        val fmt = SimpleDateFormat(pattern, ID_LOCALE).apply { timeZone = WIB_ZONE }
        return fmt.format(Date(epochSec * 1000L))
    }

    fun nowWibTimeShort(): String {
        val fmt = SimpleDateFormat("HH:mm 'WIB'", ID_LOCALE).apply { timeZone = WIB_ZONE }
        return fmt.format(Date())
    }

    fun nowWibDateTime(): String {
        val fmt = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", ID_LOCALE).apply { timeZone = WIB_ZONE }
        return fmt.format(Date())
    }

    fun normalizeIdxSymbol(input: String): String {
        val cleaned = input.trim().uppercase(Locale.US)
        return when {
            cleaned.startsWith("^") -> cleaned
            cleaned == "IHSG" || cleaned == "COMPOSITE" || cleaned == "IDX:COMPOSITE" -> "^JKSE"
            cleaned == "LQ45" -> "^JKLQ45"
            cleaned.endsWith(".JK") -> cleaned
            else -> "$cleaned.JK"
        }
    }

    fun displayCodeFromSymbol(symbol: String): String {
        return when (symbol.uppercase(Locale.US)) {
            "^JKSE" -> "IHSG"
            "^JKLQ45" -> "LQ45"
            else -> symbol.uppercase(Locale.US).removeSuffix(".JK")
        }
    }
}
