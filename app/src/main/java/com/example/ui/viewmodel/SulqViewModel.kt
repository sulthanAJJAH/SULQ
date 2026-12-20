package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SulqStorage
import com.example.data.model.AiPanelState
import com.example.data.model.ChartTimeframe
import com.example.data.model.ChatMessage
import com.example.data.model.EipoOrder
import com.example.data.model.EipoTimelineStep
import com.example.data.model.FlowSummaryItem
import com.example.data.model.IdxStockMaster
import com.example.data.model.MarketStatusInfo
import com.example.data.model.NewsArticle
import com.example.data.model.ScreenerMode
import com.example.data.model.ScreenerSignal
import com.example.data.model.StockQuote
import com.example.data.model.WalletState
import com.example.data.model.WalletTransaction
import com.example.data.model.WalletTxType
import com.example.data.remote.RssNewsService
import com.example.data.remote.YahooFinanceService
import com.example.data.repository.AiAnalystRepository
import com.example.data.repository.MarketRepository
import com.example.data.repository.SulqFirestoreRepository
import com.example.data.util.IdxUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "SulqViewModel"

data class SulqUiState(
    val marketStatus: MarketStatusInfo = IdxUtils.getCurrentMarketStatus(),
    val ihsgQuote: StockQuote? = null,
    val ihsgTimeframe: ChartTimeframe = ChartTimeframe.D1,
    val isIhsgLoading: Boolean = false,
    val ihsgError: String? = null,
    val lq45Quote: StockQuote? = null,
    val activeCode: String = "BBCA",
    val activeQuote: StockQuote? = null,
    val isActiveLoading: Boolean = false,
    val activeError: String? = null,
    val watchlistCodes: List<String> = SulqStorage.DEFAULT_WATCHLIST,
    val quotesMap: Map<String, StockQuote> = emptyMap(),
    val isSyncingMarket: Boolean = false,
    val syncError: String? = null,
    val lastSyncTimeWib: String = "-",
    val universe: List<IdxStockMaster> = emptyList(),
    val searchQuery: String = "",
    val screenerMode: ScreenerMode = ScreenerMode.BSJP,
    val screenerLots: Int = 10,
    val screenerSignals: List<ScreenerSignal> = emptyList(),
    val flowItems: List<FlowSummaryItem> = emptyList(),
    val newsArticles: List<NewsArticle> = emptyList(),
    val isNewsLoading: Boolean = false,
    val newsError: String? = null,
    val newsLastUpdatedWib: String = "-",
    val aiPanelState: AiPanelState = AiPanelState.Idle,
    val chatMessages: List<ChatMessage> = emptyList(),
    val isChatSending: Boolean = false,
    val walletState: WalletState = WalletState(),
    val eipoOrders: List<EipoOrder> = emptyList(),
    val userDisplayName: String = "SulthanDiviw",
    val userEmail: String = "",
    val isCloudSynced: Boolean = false,
    val cloudSyncError: String? = null,
    val snackbarMessage: String? = null
)

class SulqViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val storage = SulqStorage(application.applicationContext)
    private val yahooService = YahooFinanceService()
    private val rssService = RssNewsService()
    private val marketRepository = MarketRepository(yahooService, storage)
    private val firestoreRepository = SulqFirestoreRepository(application.applicationContext)
    private val aiRepository = AiAnalystRepository()

    private val _uiState = MutableStateFlow(SulqUiState())
    val uiState: StateFlow<SulqUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var newsJob: Job? = null
    private var clockJob: Job? = null
    private var activeFetchJob: Job? = null
    private var ihsgFetchJob: Job? = null
    private var cloudSyncJobs: List<Job> = emptyList()

    init {
        startWibClock()
        bootstrapData()
        startAutoPolling()
        startNewsPolling()
        startCloudSyncIfSignedIn()
    }

    private fun startCloudSyncIfSignedIn() {
        val user = Firebase.auth.currentUser ?: return
        if (user.uid.isBlank()) return
        val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "SulthanDiviw"
        val email = user.email.orEmpty()
        _uiState.update { it.copy(userDisplayName = displayName, userEmail = email) }

        cloudSyncJobs.forEach { it.cancel() }
        val jobs = mutableListOf<Job>()

        jobs += viewModelScope.launch {
            firestoreRepository.ensureInitialProfile(
                displayName = displayName,
                watchlistCodes = _uiState.value.watchlistCodes,
                balanceIdr = _uiState.value.walletState.tradingBalanceIdr
            )
            // Seed default e-IPO order once if empty cloud subcollection
            val localDefaultOrders = _uiState.value.eipoOrders
            firestoreRepository.observeUserProfile()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _uiState.update {
                        it.copy(cloudSyncError = (fsErr ?: error).message ?: "Gagal sinkron profil cloud.")
                    }
                }
                .collect { profile ->
                    if (profile != null) {
                        val wl = profile.watchlistCodes.ifEmpty { _uiState.value.watchlistCodes }
                        _uiState.update { state ->
                            state.copy(
                                isCloudSynced = true,
                                cloudSyncError = null,
                                userDisplayName = profile.displayName.ifBlank { displayName },
                                watchlistCodes = wl,
                                walletState = state.walletState.copy(
                                    tradingBalanceIdr = profile.tradingBalanceIdr,
                                    equityValueIdr = profile.equityValueIdr,
                                    isTemporarilyLocked = profile.accountLocked
                                )
                            )
                        }
                        storage.saveWatchlist(wl)
                    } else if (localDefaultOrders.isNotEmpty()) {
                        // Ignore: profile creation pending
                    }
                }
        }

        jobs += viewModelScope.launch {
            firestoreRepository.observeTransactions()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { txs ->
                    if (txs.isNotEmpty()) {
                        _uiState.update { state ->
                            state.copy(walletState = state.walletState.copy(transactions = txs))
                        }
                    }
                }
        }

        jobs += viewModelScope.launch {
            firestoreRepository.observeEipoOrders()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { orders ->
                    if (orders.isNotEmpty()) {
                        _uiState.update { it.copy(eipoOrders = orders) }
                        storage.saveEipoOrders(orders)
                    }
                }
        }

        cloudSyncJobs = jobs
    }

    private fun startWibClock() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            while (isActive) {
                _uiState.update { it.copy(marketStatus = IdxUtils.getCurrentMarketStatus()) }
                delay(1000L)
            }
        }
    }

    private fun bootstrapData() {
        viewModelScope.launch {
            val universe = marketRepository.getUniverse()
            val watchlist = marketRepository.loadWatchlist()
            val cached = marketRepository.loadCachedQuotes()
            val wallet = storage.loadWalletState()
            val eipo = storage.loadEipoOrders()

            val cachedIhsg = cached["^JKSE"]
            val cachedLq45 = cached["^JKLQ45"]
            val activeCode = watchlist.firstOrNull() ?: "BBCA"
            val activeSymbol = IdxUtils.normalizeIdxSymbol(activeCode)
            val cachedActive = cached[activeSymbol]

            val stockOnly = cached.values.filter { !it.isIndex }
            _uiState.update {
                it.copy(
                    universe = universe,
                    watchlistCodes = watchlist,
                    activeCode = activeCode,
                    quotesMap = cached,
                    ihsgQuote = cachedIhsg,
                    lq45Quote = cachedLq45,
                    activeQuote = cachedActive,
                    walletState = wallet,
                    eipoOrders = eipo,
                    screenerSignals = marketRepository.computeScreenerSignals(stockOnly, it.screenerMode, it.screenerLots),
                    flowItems = marketRepository.computeFlowItems(stockOnly),
                    chatMessages = listOf(
                        ChatMessage(
                            id = "welcome",
                            isUser = false,
                            text = "Halo SulthanDiviw! Saya SULQ AI Analyst. Pilih emiten aktif atau tekan quick-prompt di bawah untuk analisa live lengkap dengan kalkulasi fee BEI (0,15% / 0,25%) dan antisipasi cut loss pagi.",
                            timestampWib = IdxUtils.nowWibTimeShort()
                        )
                    )
                )
            }

            refreshAllMarketData()
            refreshNews()
        }
    }

    private fun startAutoPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                val intervalMs = if (_uiState.value.marketStatus.isOpen) 12_000L else 45_000L
                delay(intervalMs)
                if (_uiState.value.marketStatus.isOpen) {
                    refreshAllMarketData(silent = true)
                }
            }
        }
    }

    private fun startNewsPolling() {
        newsJob?.cancel()
        newsJob = viewModelScope.launch {
            while (isActive) {
                delay(60_000L)
                refreshNews(silent = true)
            }
        }
    }

    fun onAppResumed() {
        _uiState.update { it.copy(marketStatus = IdxUtils.getCurrentMarketStatus()) }
        refreshAllMarketData(silent = true)
    }

    fun refreshAllMarketData(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isSyncingMarket = true, syncError = null) }
            }
            try {
                val currentTf = _uiState.value.ihsgTimeframe
                val watchlist = _uiState.value.watchlistCodes
                val activeCode = _uiState.value.activeCode

                val ihsgRes = marketRepository.fetchIndex("^JKSE", currentTf)
                val lq45Res = marketRepository.fetchIndex("^JKLQ45", ChartTimeframe.D1)
                val batchQuotes = marketRepository.fetchBatchQuotes((watchlist + activeCode).distinct())

                val mergedMap = LinkedHashMap(_uiState.value.quotesMap)
                ihsgRes.getOrNull()?.let { mergedMap[it.symbol] = it }
                lq45Res.getOrNull()?.let { mergedMap[it.symbol] = it }
                mergedMap.putAll(batchQuotes)

                val stockOnly = mergedMap.values.filter { !it.isIndex }
                val activeSymbol = IdxUtils.normalizeIdxSymbol(activeCode)
                val updatedActive = mergedMap[activeSymbol] ?: _uiState.value.activeQuote

                val hasAnyLive = ihsgRes.isSuccess || lq45Res.isSuccess || batchQuotes.isNotEmpty()
                val errMsg = if (!hasAnyLive) {
                    ihsgRes.exceptionOrNull()?.message ?: "Koneksi ke server data pasar (Yahoo Finance) gagal."
                } else null

                if (hasAnyLive) {
                    marketRepository.saveCachedQuotes(mergedMap.values)
                }

                _uiState.update {
                    it.copy(
                        ihsgQuote = ihsgRes.getOrNull() ?: it.ihsgQuote,
                        ihsgError = if (ihsgRes.isFailure) ihsgRes.exceptionOrNull()?.message else null,
                        lq45Quote = lq45Res.getOrNull() ?: it.lq45Quote,
                        activeQuote = updatedActive,
                        quotesMap = mergedMap,
                        isSyncingMarket = false,
                        syncError = errMsg,
                        lastSyncTimeWib = if (hasAnyLive) IdxUtils.nowWibTimeShort() else it.lastSyncTimeWib,
                        screenerSignals = marketRepository.computeScreenerSignals(stockOnly, it.screenerMode, it.screenerLots),
                        flowItems = marketRepository.computeFlowItems(stockOnly)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Market sync failed", e)
                _uiState.update {
                    it.copy(
                        isSyncingMarket = false,
                        syncError = e.message ?: "Gagal menyinkronkan data pasar."
                    )
                }
            }
        }
    }

    fun selectIhsgTimeframe(timeframe: ChartTimeframe) {
        if (_uiState.value.ihsgTimeframe == timeframe && _uiState.value.ihsgQuote != null) return
        ihsgFetchJob?.cancel()
        _uiState.update { it.copy(ihsgTimeframe = timeframe, isIhsgLoading = true, ihsgError = null) }
        ihsgFetchJob = viewModelScope.launch {
            val res = marketRepository.fetchIndex("^JKSE", timeframe)
            res.fold(
                onSuccess = { q ->
                    _uiState.update { state ->
                        val updatedMap = LinkedHashMap(state.quotesMap)
                        if (timeframe == ChartTimeframe.D1) {
                            updatedMap[q.symbol] = q
                        }
                        state.copy(
                            ihsgQuote = q,
                            quotesMap = updatedMap,
                            isIhsgLoading = false,
                            ihsgError = null,
                            lastSyncTimeWib = IdxUtils.nowWibTimeShort()
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isIhsgLoading = false,
                            ihsgError = err.message ?: "Gagal memuat grafik IHSG ${timeframe.label}"
                        )
                    }
                }
            )
        }
    }

    fun selectStock(codeOrSymbol: String) {
        val code = IdxUtils.displayCodeFromSymbol(codeOrSymbol)
        val symbol = IdxUtils.normalizeIdxSymbol(code)
        val cached = _uiState.value.quotesMap[symbol]

        activeFetchJob?.cancel()
        _uiState.update {
            it.copy(
                activeCode = code,
                activeQuote = cached,
                isActiveLoading = true,
                activeError = null,
                searchQuery = "",
                aiPanelState = AiPanelState.Idle
            )
        }

        activeFetchJob = viewModelScope.launch {
            val res = marketRepository.fetchStockQuote(code, ChartTimeframe.D1)
            res.fold(
                onSuccess = { q ->
                    _uiState.update { state ->
                        val map = LinkedHashMap(state.quotesMap)
                        map[q.symbol] = q
                        val stocks = map.values.filter { !it.isIndex }
                        state.copy(
                            activeQuote = q,
                            quotesMap = map,
                            isActiveLoading = false,
                            activeError = null,
                            screenerSignals = marketRepository.computeScreenerSignals(stocks, state.screenerMode, state.screenerLots),
                            flowItems = marketRepository.computeFlowItems(stocks)
                        )
                    }
                    marketRepository.saveCachedQuotes(_uiState.value.quotesMap.values)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isActiveLoading = false,
                            activeError = err.message ?: "Tidak menemukan data untuk $symbol"
                        )
                    }
                }
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleWatchlist(code: String) {
        val clean = IdxUtils.displayCodeFromSymbol(code)
        viewModelScope.launch {
            val current = _uiState.value.watchlistCodes.toMutableList()
            val message = if (current.contains(clean)) {
                if (current.size <= 1) {
                    "Minimal 1 saham harus ada di watchlist."
                } else {
                    current.remove(clean)
                    "$clean dihapus dari watchlist"
                }
            } else {
                current.add(0, clean)
                "$clean ditambahkan ke watchlist"
            }
            marketRepository.saveWatchlist(current)
            if (Firebase.auth.currentUser != null) {
                firestoreRepository.updateWatchlist(current)
            }
            _uiState.update { it.copy(watchlistCodes = current, snackbarMessage = message) }
            if (current.contains(clean)) {
                refreshAllMarketData(silent = true)
            }
        }
    }

    fun setScreenerMode(mode: ScreenerMode) {
        _uiState.update { state ->
            val stocks = state.quotesMap.values.filter { !it.isIndex }
            state.copy(
                screenerMode = mode,
                screenerSignals = marketRepository.computeScreenerSignals(stocks, mode, state.screenerLots)
            )
        }
    }

    fun setScreenerLots(lots: Int) {
        val clamped = lots.coerceIn(1, 10_000)
        _uiState.update { state ->
            val stocks = state.quotesMap.values.filter { !it.isIndex }
            state.copy(
                screenerLots = clamped,
                screenerSignals = marketRepository.computeScreenerSignals(stocks, state.screenerMode, clamped)
            )
        }
    }

    fun refreshNews(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isNewsLoading = true, newsError = null) }
            }
            val res = rssService.fetchMarketNews()
            res.fold(
                onSuccess = { articles ->
                    _uiState.update {
                        it.copy(
                            newsArticles = articles,
                            isNewsLoading = false,
                            newsError = null,
                            newsLastUpdatedWib = IdxUtils.nowWibTimeShort()
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isNewsLoading = false,
                            newsError = err.message ?: "Gagal memuat berita RSS BEI."
                        )
                    }
                }
            )
        }
    }

    fun runStructuredAiAnalysis() {
        val quote = _uiState.value.activeQuote
        if (quote == null) {
            _uiState.update { it.copy(snackbarMessage = "Tunggu data harga saham aktif selesai dimuat.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(aiPanelState = AiPanelState.Loading) }
            val res = aiRepository.generateStructuredAnalysis(quote)
            res.fold(
                onSuccess = { analysis ->
                    _uiState.update { it.copy(aiPanelState = AiPanelState.Success(analysis)) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            aiPanelState = AiPanelState.Error(
                                err.localizedMessage ?: "Gagal terhubung ke layanan AI. Periksa koneksi internet."
                            )
                        )
                    }
                }
            )
        }
    }

    fun sendChatMessage(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || _uiState.value.isChatSending) return

        val userMsgId = UUID.randomUUID().toString()
        val aiMsgId = UUID.randomUUID().toString()
        val nowWib = IdxUtils.nowWibTimeShort()

        val historySnapshot = _uiState.value.chatMessages
            .filter { !it.isError && it.id != "welcome" }
            .map { it.isUser to it.text }

        _uiState.update { state ->
            state.copy(
                isChatSending = true,
                chatMessages = state.chatMessages + listOf(
                    ChatMessage(userMsgId, true, trimmed, nowWib),
                    ChatMessage(aiMsgId, false, "", nowWib, isStreaming = true)
                )
            )
        }

        viewModelScope.launch {
            val res = aiRepository.streamChatReply(
                userMessage = trimmed,
                activeQuote = _uiState.value.activeQuote,
                history = historySnapshot,
                onPartial = { partialText ->
                    _uiState.update { state ->
                        state.copy(
                            chatMessages = state.chatMessages.map { msg ->
                                if (msg.id == aiMsgId) msg.copy(text = partialText, isStreaming = true) else msg
                            }
                        )
                    }
                }
            )

            res.fold(
                onSuccess = { finalText ->
                    _uiState.update { state ->
                        state.copy(
                            isChatSending = false,
                            chatMessages = state.chatMessages.map { msg ->
                                if (msg.id == aiMsgId) msg.copy(text = finalText, isStreaming = false) else msg
                            }
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            isChatSending = false,
                            chatMessages = state.chatMessages.map { msg ->
                                if (msg.id == aiMsgId) {
                                    msg.copy(
                                        text = err.localizedMessage ?: "Gagal memproses jawaban AI.",
                                        isStreaming = false,
                                        isError = true
                                    )
                                } else msg
                            }
                        )
                    }
                }
            )
        }
    }

    fun depositBalance(amountIdr: Double, note: String = "Top Up RDN Simulasi") {
        if (amountIdr <= 0.0) return
        viewModelScope.launch {
            val current = _uiState.value.walletState
            if (current.isTemporarilyLocked) {
                _uiState.update { it.copy(snackbarMessage = "Akun sedang diblokir sementara. Buka blokir di menu Keamanan.") }
                return@launch
            }
            val newBal = current.tradingBalanceIdr + amountIdr
            val newEq = current.equityValueIdr + amountIdr
            val tx = WalletTransaction(
                id = "DEP-${System.currentTimeMillis() % 100000}",
                type = WalletTxType.DEPOSIT,
                amountIdr = amountIdr,
                note = note.ifBlank { "Top Up RDN Simulasi" },
                timestampWib = IdxUtils.nowWibDateTime()
            )
            val updated = current.copy(
                tradingBalanceIdr = newBal,
                equityValueIdr = newEq,
                transactions = listOf(tx) + current.transactions
            )
            storage.saveWalletState(updated)
            if (Firebase.auth.currentUser != null) {
                firestoreRepository.updateBalanceAndEquity(newBal, newEq)
                firestoreRepository.addTransaction(tx)
            }
            _uiState.update {
                it.copy(
                    walletState = updated,
                    snackbarMessage = "Deposit ${IdxUtils.formatRupiah(amountIdr)} berhasil"
                )
            }
        }
    }

    fun withdrawBalance(amountIdr: Double, note: String = "Penarikan Dana RDN") {
        if (amountIdr <= 0.0) return
        viewModelScope.launch {
            val current = _uiState.value.walletState
            if (current.isTemporarilyLocked) {
                _uiState.update { it.copy(snackbarMessage = "Akun sedang diblokir sementara.") }
                return@launch
            }
            if (amountIdr > current.tradingBalanceIdr) {
                _uiState.update { it.copy(snackbarMessage = "Saldo trading tidak mencukupi.") }
                return@launch
            }
            val newBal = current.tradingBalanceIdr - amountIdr
            val newEq = (current.equityValueIdr - amountIdr).coerceAtLeast(0.0)
            val tx = WalletTransaction(
                id = "WDL-${System.currentTimeMillis() % 100000}",
                type = WalletTxType.WITHDRAW,
                amountIdr = amountIdr,
                note = note.ifBlank { "Penarikan Dana RDN" },
                timestampWib = IdxUtils.nowWibDateTime()
            )
            val updated = current.copy(
                tradingBalanceIdr = newBal,
                equityValueIdr = newEq,
                transactions = listOf(tx) + current.transactions
            )
            storage.saveWalletState(updated)
            if (Firebase.auth.currentUser != null) {
                firestoreRepository.updateBalanceAndEquity(newBal, newEq)
                firestoreRepository.addTransaction(tx)
            }
            _uiState.update {
                it.copy(
                    walletState = updated,
                    snackbarMessage = "Withdraw ${IdxUtils.formatRupiah(amountIdr)} diproses"
                )
            }
        }
    }

    fun toggleTemporaryAccountLock() {
        viewModelScope.launch {
            val current = _uiState.value.walletState
            val updated = current.copy(isTemporarilyLocked = !current.isTemporarilyLocked)
            storage.saveWalletState(updated)
            if (Firebase.auth.currentUser != null) {
                firestoreRepository.updateAccountLocked(updated.isTemporarilyLocked)
            }
            _uiState.update {
                it.copy(
                    walletState = updated,
                    snackbarMessage = if (updated.isTemporarilyLocked) {
                        "Akun berhasil diblokir sementara"
                    } else {
                        "Blokir sementara akun dilepas"
                    }
                )
            }
        }
    }

    fun markEipoOrderCompleted(orderId: String) {
        viewModelScope.launch {
            val updated = _uiState.value.eipoOrders.map { order ->
                if (order.orderId == orderId) {
                    order.copy(
                        isCompleted = true,
                        statusBadge = "COMPLETED",
                        timeline = order.timeline.map { step ->
                            step.copy(isDone = true, isCurrent = false)
                        }
                    )
                } else order
            }
            storage.saveEipoOrders(updated)
            if (Firebase.auth.currentUser != null) {
                firestoreRepository.markEipoOrderCompleted(orderId)
            }
            _uiState.update {
                it.copy(
                    eipoOrders = updated,
                    snackbarMessage = "Pesanan e-IPO $orderId ditandai Selesai"
                )
            }
        }
    }

    fun submitNewEipoOrder(ticker: String, companyName: String, lots: Int, price: Double) {
        val safeLots = lots.coerceAtLeast(1)
        val total = safeLots * 100 * price
        viewModelScope.launch {
            val wallet = _uiState.value.walletState
            if (wallet.isTemporarilyLocked) {
                _uiState.update { it.copy(snackbarMessage = "Akun terkunci sementara.") }
                return@launch
            }
            if (total > wallet.tradingBalanceIdr) {
                _uiState.update { it.copy(snackbarMessage = "Saldo trading kurang untuk pesanan e-IPO ini.") }
                return@launch
            }
            val orderId = "EIPO-2026-${(1000..9999).random()}"
            val newOrder = EipoOrder(
                orderId = orderId,
                ticker = ticker.trim().uppercase().take(4).ifBlank { "IPON" },
                companyName = companyName.trim().ifBlank { "Emiten Baru BEI (Simulasi)" },
                statusBadge = "CONFIRMED",
                allocationType = "Pool",
                lotOrdered = safeLots,
                warrantBonusLots = (safeLots / 5),
                pricePerShare = price,
                orderValueIdr = total,
                isCompleted = false,
                timeline = listOf(
                    EipoTimelineStep("Penawaran Awal", "Bookbuilding selesai", "Tahap 1 • Selesai", true, false),
                    EipoTimelineStep("Penawaran Umum (Confirmed)", "Dana RDN teralokasi", "Tahap 2 • Aktif", true, true),
                    EipoTimelineStep("Penjatahan Efek", "Menunggu hasil pooling", "Tahap 3 • Menunggu", false, false),
                    EipoTimelineStep("Distribusi Saham", "Masuk ke rekening efek", "Tahap 4 • Menunggu", false, false)
                )
            )
            val updatedOrders = listOf(newOrder) + _uiState.value.eipoOrders
            val updatedWallet = wallet.copy(
                tradingBalanceIdr = wallet.tradingBalanceIdr - total,
                transactions = listOf(
                    WalletTransaction(
                        id = "IPO-${System.currentTimeMillis() % 100000}",
                        type = WalletTxType.EIPO_ORDER,
                        amountIdr = total,
                        note = "e-IPO ${newOrder.ticker} ($safeLots lot)",
                        timestampWib = IdxUtils.nowWibDateTime()
                    )
                ) + wallet.transactions
            )
            storage.saveEipoOrders(updatedOrders)
            storage.saveWalletState(updatedWallet)
            if (Firebase.auth.currentUser != null) {
                firestoreRepository.addEipoOrder(newOrder)
                firestoreRepository.updateBalanceAndEquity(
                    updatedWallet.tradingBalanceIdr,
                    updatedWallet.equityValueIdr
                )
                firestoreRepository.addTransaction(updatedWallet.transactions.first())
            }
            _uiState.update {
                it.copy(
                    eipoOrders = updatedOrders,
                    walletState = updatedWallet,
                    snackbarMessage = "Pesanan e-IPO ${newOrder.ticker} berhasil dibuat"
                )
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        pollingJob?.cancel()
        newsJob?.cancel()
        clockJob?.cancel()
        activeFetchJob?.cancel()
        ihsgFetchJob?.cancel()
        cloudSyncJobs.forEach { it.cancel() }
    }
}
