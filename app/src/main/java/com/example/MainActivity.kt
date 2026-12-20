package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutSulq
import com.example.ui.components.SulqTopBar
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.example.ui.screens.AiAnalystScreen
import com.example.ui.screens.FlowScreen
import com.example.ui.screens.MarketScreen
import com.example.ui.screens.NewsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ScreenerScreen
import com.example.ui.screens.TradingViewScreen
import com.example.ui.theme.BgSurface
import com.example.ui.theme.BgVoid
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenSoft
import com.example.ui.theme.SulqTheme
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.viewmodel.SulqViewModel

private enum class SulqDest(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    MARKET("Market", Icons.Filled.ShowChart, Icons.Outlined.ShowChart, "nav_market"),
    CHART("Chart", Icons.Filled.CandlestickChart, Icons.Outlined.CandlestickChart, "nav_chart"),
    SCREENER("Screener", Icons.Filled.FilterAlt, Icons.Outlined.FilterAlt, "nav_screener"),
    FLOW("Flow", Icons.Filled.Waves, Icons.Outlined.Waves, "nav_flow"),
    AI("AI", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai"),
    NEWS("Berita", Icons.Filled.Newspaper, Icons.Outlined.Newspaper, "nav_news")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure Firebase App Check with launch intent before any UI or ViewModel creation.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#121417")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#121417"))
        )

        setContent {
            SulqTheme {
                SulqAuthGate()
            }
        }
    }
}

@Composable
private fun SulqAuthGate() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = currentUser!!.uid
        key(uid) {
            SulqRootApp(userId = uid)
        }
    }
}

@Composable
private fun SulqRootApp(
    userId: String,
    viewModel: SulqViewModel = viewModel(key = userId)
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var currentDest by remember { mutableStateOf(SulqDest.MARKET) }
    var showProfileScreen by remember { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    if (showProfileScreen) {
        Scaffold(
            containerColor = BgVoid,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing
        ) { innerPadding ->
            ProfileScreen(
                state = state,
                onBack = { showProfileScreen = false },
                onDeposit = viewModel::depositBalance,
                onWithdraw = viewModel::withdrawBalance,
                onToggleTempLock = viewModel::toggleTemporaryAccountLock,
                onCompleteEipo = viewModel::markEipoOrderCompleted,
                onSubmitNewEipo = viewModel::submitNewEipoOrder,
                onSignOut = {
                    showProfileScreen = false
                    signOutSulq(context, scope)
                },
                modifier = Modifier.padding(innerPadding)
            )
        }
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgVoid)
    ) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = BgVoid,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = BgSurface,
                        contentColor = TextPrimary,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        SulqDest.entries.forEach { dest ->
                            val selected = currentDest == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(text = dest.label, maxLines = 1)
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = BullGreen,
                                    selectedTextColor = BullGreen,
                                    indicatorColor = BullGreenSoft,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = BgSurface,
                        contentColor = TextPrimary,
                        modifier = Modifier
                            .statusBarsPadding()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        SulqDest.entries.forEach { dest ->
                            val selected = currentDest == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = BullGreen,
                                    selectedTextColor = BullGreen,
                                    indicatorColor = BullGreenSoft,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    SulqTopBar(
                        marketStatus = state.marketStatus,
                        isSyncing = state.isSyncingMarket,
                        searchExpanded = searchExpanded,
                        searchQuery = state.searchQuery,
                        universe = state.universe,
                        onAvatarClick = { showProfileScreen = true },
                        onToggleSearch = {
                            searchExpanded = !searchExpanded
                            if (!searchExpanded) viewModel.updateSearchQuery("")
                        },
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onSelectTicker = { ticker ->
                            searchExpanded = false
                            viewModel.selectStock(ticker)
                        },
                        onRefreshClick = { viewModel.refreshAllMarketData(silent = false) }
                    )

                    Box(modifier = Modifier.weight(1f)) {
                        Crossfade(targetState = currentDest, label = "sulqTabCrossfade") { dest ->
                            when (dest) {
                                SulqDest.MARKET -> MarketScreen(
                                    state = state,
                                    onSelectIhsgTimeframe = viewModel::selectIhsgTimeframe,
                                    onSelectStock = viewModel::selectStock,
                                    onToggleWatchlist = viewModel::toggleWatchlist,
                                    onNavigateToChart = { currentDest = SulqDest.CHART },
                                    onNavigateToScreener = { currentDest = SulqDest.SCREENER },
                                    onNavigateToAi = { currentDest = SulqDest.AI },
                                    onRetrySync = { viewModel.refreshAllMarketData(silent = false) }
                                )
                                SulqDest.CHART -> TradingViewScreen(
                                    state = state,
                                    onSelectStock = viewModel::selectStock,
                                    onToggleWatchlist = viewModel::toggleWatchlist
                                )
                                SulqDest.SCREENER -> ScreenerScreen(
                                    state = state,
                                    onModeChange = viewModel::setScreenerMode,
                                    onLotsChange = viewModel::setScreenerLots,
                                    onInspectStock = { code ->
                                        viewModel.selectStock(code)
                                        currentDest = SulqDest.MARKET
                                    }
                                )
                                SulqDest.FLOW -> FlowScreen(
                                    state = state,
                                    onInspectStock = { code ->
                                        viewModel.selectStock(code)
                                        currentDest = SulqDest.MARKET
                                    }
                                )
                                SulqDest.AI -> AiAnalystScreen(
                                    state = state,
                                    onRunAnalysis = viewModel::runStructuredAiAnalysis,
                                    onSendMessage = viewModel::sendChatMessage
                                )
                                SulqDest.NEWS -> NewsScreen(
                                    state = state,
                                    onRefreshNews = { viewModel.refreshNews(silent = false) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
