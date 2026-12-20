package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.R
import com.example.data.model.ChartPoint
import com.example.data.model.EipoOrder
import com.example.data.model.EipoTimelineStep
import com.example.data.model.IdxStockMaster
import com.example.data.model.StockQuote
import com.example.data.model.WalletState
import com.example.data.model.WalletTransaction
import com.example.data.model.WalletTxType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.sulqDataStore by preferencesDataStore(name = "sulq_terminal_store")

class SulqStorage(private val context: Context) {

    private object Keys {
        val WATCHLIST = stringPreferencesKey("watchlist_symbols")
        val QUOTES_CACHE = stringPreferencesKey("quotes_cache_json")
        val WALLET_BALANCE = doublePreferencesKey("wallet_balance_idr")
        val WALLET_EQUITY = doublePreferencesKey("wallet_equity_idr")
        val ACCOUNT_LOCKED = booleanPreferencesKey("account_temp_locked")
        val WALLET_TXS = stringPreferencesKey("wallet_transactions_json")
        val EIPO_ORDERS = stringPreferencesKey("eipo_orders_json")
    }

    companion object {
        val DEFAULT_WATCHLIST = listOf(
            "BBCA", "BBRI", "BMRI", "TLKM", "ASII", "AMMN",
            "ADRO", "PTBA", "INCO", "ANTM", "BRIS", "ICBP"
        )
        const val DEFAULT_BALANCE_IDR = 100_000_000.0
    }

    suspend fun loadUniverse(): List<IdxStockMaster> = withContext(Dispatchers.IO) {
        try {
            val raw = context.resources.openRawResource(R.raw.idx_universe)
                .bufferedReader().use { it.readText() }
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        IdxStockMaster(
                            code = obj.getString("code"),
                            name = obj.getString("name"),
                            sector = obj.optString("sector", "BEI"),
                            isLq45 = obj.optBoolean("isLq45", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            DEFAULT_WATCHLIST.map { IdxStockMaster(it, it, "BEI", true) }
        }
    }

    suspend fun loadWatchlist(): List<String> {
        val prefs = context.sulqDataStore.data.first()
        val raw = prefs[Keys.WATCHLIST]
        if (raw.isNullOrBlank()) return DEFAULT_WATCHLIST
        return try {
            val arr = JSONArray(raw)
            val items = (0 until arr.length()).mapNotNull {
                arr.optString(it).takeIf { s -> s.isNotBlank() }
            }
            if (items.isEmpty()) DEFAULT_WATCHLIST else items
        } catch (_: Exception) {
            DEFAULT_WATCHLIST
        }
    }

    suspend fun saveWatchlist(codes: List<String>) {
        val arr = JSONArray()
        codes.distinct().forEach { arr.put(it.uppercase()) }
        context.sulqDataStore.edit { it[Keys.WATCHLIST] = arr.toString() }
    }

    suspend fun cacheQuotes(quotes: Collection<StockQuote>) {
        val arr = JSONArray()
        quotes.forEach { q ->
            val obj = JSONObject().apply {
                put("symbol", q.symbol)
                put("code", q.code)
                put("name", q.name)
                put("sector", q.sector)
                put("price", q.price)
                put("prevClose", q.prevClose)
                put("open", q.open)
                put("dayHigh", q.dayHigh)
                put("dayLow", q.dayLow)
                put("volume", q.volume)
                put("valueEstimateIdr", q.valueEstimateIdr)
                put("week52High", q.week52High)
                put("week52Low", q.week52Low)
                put("currency", q.currency)
                put("marketTimeSec", q.marketTimeSec)
                put("lastUpdatedMs", q.lastUpdatedMs)
                val pts = JSONArray()
                q.points.takeLast(100).forEach { p ->
                    pts.put(
                        JSONObject().apply {
                            put("t", p.timestampSec)
                            put("c", p.close)
                            put("v", p.volume)
                        }
                    )
                }
                put("points", pts)
            }
            arr.put(obj)
        }
        context.sulqDataStore.edit { it[Keys.QUOTES_CACHE] = arr.toString() }
    }

    suspend fun loadCachedQuotes(): Map<String, StockQuote> {
        val prefs = context.sulqDataStore.data.first()
        val raw = prefs[Keys.QUOTES_CACHE] ?: return emptyMap()
        return try {
            val arr = JSONArray(raw)
            val result = LinkedHashMap<String, StockQuote>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val ptsArr = obj.optJSONArray("points")
                val points = mutableListOf<ChartPoint>()
                if (ptsArr != null) {
                    for (j in 0 until ptsArr.length()) {
                        val p = ptsArr.getJSONObject(j)
                        points.add(
                            ChartPoint(
                                timestampSec = p.optLong("t", 0L),
                                close = p.optDouble("c", 0.0),
                                volume = p.optLong("v", 0L)
                            )
                        )
                    }
                }
                val q = StockQuote(
                    symbol = obj.getString("symbol"),
                    code = obj.getString("code"),
                    name = obj.optString("name", obj.getString("code")),
                    sector = obj.optString("sector", ""),
                    price = obj.optDouble("price", 0.0),
                    prevClose = obj.optDouble("prevClose", 0.0),
                    open = obj.optDouble("open", 0.0),
                    dayHigh = obj.optDouble("dayHigh", 0.0),
                    dayLow = obj.optDouble("dayLow", 0.0),
                    volume = obj.optLong("volume", 0L),
                    valueEstimateIdr = obj.optDouble("valueEstimateIdr", 0.0),
                    week52High = obj.optDouble("week52High", 0.0),
                    week52Low = obj.optDouble("week52Low", 0.0),
                    currency = obj.optString("currency", "IDR"),
                    marketTimeSec = obj.optLong("marketTimeSec", 0L),
                    points = points,
                    lastUpdatedMs = obj.optLong("lastUpdatedMs", 0L),
                    isCached = true
                )
                result[q.symbol] = q
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    suspend fun loadWalletState(): WalletState {
        val prefs = context.sulqDataStore.data.first()
        val balance = prefs[Keys.WALLET_BALANCE] ?: DEFAULT_BALANCE_IDR
        val equity = prefs[Keys.WALLET_EQUITY] ?: balance
        val locked = prefs[Keys.ACCOUNT_LOCKED] ?: false
        val txsRaw = prefs[Keys.WALLET_TXS]
        val txs = if (txsRaw.isNullOrBlank()) {
            listOf(
                WalletTransaction(
                    id = "TX-INIT-001",
                    type = WalletTxType.DEPOSIT,
                    amountIdr = DEFAULT_BALANCE_IDR,
                    note = "Saldo Awal Simulasi Trading SULQ",
                    timestampWib = "Akun Dibuat"
                )
            )
        } else {
            try {
                val arr = JSONArray(txsRaw)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    WalletTransaction(
                        id = o.getString("id"),
                        type = WalletTxType.valueOf(o.getString("type")),
                        amountIdr = o.getDouble("amountIdr"),
                        note = o.optString("note", ""),
                        timestampWib = o.optString("timestampWib", "")
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
        return WalletState(
            tradingBalanceIdr = balance,
            equityValueIdr = equity,
            isTemporarilyLocked = locked,
            transactions = txs
        )
    }

    suspend fun saveWalletState(state: WalletState) {
        val arr = JSONArray()
        state.transactions.take(50).forEach { tx ->
            arr.put(
                JSONObject().apply {
                    put("id", tx.id)
                    put("type", tx.type.name)
                    put("amountIdr", tx.amountIdr)
                    put("note", tx.note)
                    put("timestampWib", tx.timestampWib)
                }
            )
        }
        context.sulqDataStore.edit {
            it[Keys.WALLET_BALANCE] = state.tradingBalanceIdr
            it[Keys.WALLET_EQUITY] = state.equityValueIdr
            it[Keys.ACCOUNT_LOCKED] = state.isTemporarilyLocked
            it[Keys.WALLET_TXS] = arr.toString()
        }
    }

    suspend fun loadEipoOrders(): List<EipoOrder> {
        val prefs = context.sulqDataStore.data.first()
        val raw = prefs[Keys.EIPO_ORDERS]
        if (raw.isNullOrBlank()) return defaultEipoOrders()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val tlArr = o.getJSONArray("timeline")
                val timeline = (0 until tlArr.length()).map { j ->
                    val t = tlArr.getJSONObject(j)
                    EipoTimelineStep(
                        title = t.getString("title"),
                        subtitle = t.optString("subtitle", ""),
                        dateLabel = t.optString("dateLabel", ""),
                        isDone = t.optBoolean("isDone", false),
                        isCurrent = t.optBoolean("isCurrent", false)
                    )
                }
                EipoOrder(
                    orderId = o.getString("orderId"),
                    ticker = o.getString("ticker"),
                    companyName = o.getString("companyName"),
                    statusBadge = o.getString("statusBadge"),
                    allocationType = o.getString("allocationType"),
                    lotOrdered = o.getInt("lotOrdered"),
                    warrantBonusLots = o.getInt("warrantBonusLots"),
                    pricePerShare = o.getDouble("pricePerShare"),
                    orderValueIdr = o.getDouble("orderValueIdr"),
                    isCompleted = o.optBoolean("isCompleted", false),
                    timeline = timeline
                )
            }
        } catch (_: Exception) {
            defaultEipoOrders()
        }
    }

    suspend fun saveEipoOrders(orders: List<EipoOrder>) {
        val arr = JSONArray()
        orders.forEach { order ->
            val tlArr = JSONArray()
            order.timeline.forEach { step ->
                tlArr.put(
                    JSONObject().apply {
                        put("title", step.title)
                        put("subtitle", step.subtitle)
                        put("dateLabel", step.dateLabel)
                        put("isDone", step.isDone)
                        put("isCurrent", step.isCurrent)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("orderId", order.orderId)
                    put("ticker", order.ticker)
                    put("companyName", order.companyName)
                    put("statusBadge", order.statusBadge)
                    put("allocationType", order.allocationType)
                    put("lotOrdered", order.lotOrdered)
                    put("warrantBonusLots", order.warrantBonusLots)
                    put("pricePerShare", order.pricePerShare)
                    put("orderValueIdr", order.orderValueIdr)
                    put("isCompleted", order.isCompleted)
                    put("timeline", tlArr)
                }
            )
        }
        context.sulqDataStore.edit { it[Keys.EIPO_ORDERS] = arr.toString() }
    }

    private fun defaultEipoOrders(): List<EipoOrder> {
        return listOf(
            EipoOrder(
                orderId = "EIPO-2026-SLQ8842",
                ticker = "SLQN",
                companyName = "PT Solusi Energi Nusantara Tbk (Simulasi)",
                statusBadge = "CONFIRMED",
                allocationType = "Pool",
                lotOrdered = 150,
                warrantBonusLots = 30,
                pricePerShare = 240.0,
                orderValueIdr = 150 * 100 * 240.0,
                isCompleted = false,
                timeline = listOf(
                    EipoTimelineStep(
                        title = "Penawaran Awal",
                        subtitle = "Bookbuilding selesai & harga final ditetapkan",
                        dateLabel = "Tahap 1 • Selesai",
                        isDone = true,
                        isCurrent = false
                    ),
                    EipoTimelineStep(
                        title = "Penawaran Umum (Confirmed)",
                        subtitle = "Pesanan terverifikasi, dana RDN terblokir sementara",
                        dateLabel = "Tahap 2 • Aktif",
                        isDone = true,
                        isCurrent = true
                    ),
                    EipoTimelineStep(
                        title = "Penjatahan Efek",
                        subtitle = "Alokasi Pool & pengembalian selisih dana otomatis",
                        dateLabel = "Tahap 3 • Menunggu",
                        isDone = false,
                        isCurrent = false
                    ),
                    EipoTimelineStep(
                        title = "Distribusi Saham",
                        subtitle = "Saham & waran bonus masuk ke portofolio C-BEST",
                        dateLabel = "Tahap 4 • Menunggu",
                        isDone = false,
                        isCurrent = false
                    )
                )
            )
        )
    }
}
