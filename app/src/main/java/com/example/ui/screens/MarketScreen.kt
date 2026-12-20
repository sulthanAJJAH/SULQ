package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChartTimeframe
import com.example.data.model.StockQuote
import com.example.data.util.IdxUtils
import com.example.ui.components.IhsgChartCard
import com.example.ui.components.IndexSummaryStrip
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.IntradayStockChartCard
import com.example.ui.components.MiniSparkline
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedSoft
import com.example.ui.theme.BgVoid
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenSoft
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSurface
import com.example.ui.theme.NumericBody
import com.example.ui.theme.NumericCaption
import com.example.ui.theme.NumericTitle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.SulqUiState

@Composable
fun MarketScreen(
    state: SulqUiState,
    onSelectIhsgTimeframe: (ChartTimeframe) -> Unit,
    onSelectStock: (String) -> Unit,
    onToggleWatchlist: (String) -> Unit,
    onNavigateToChart: () -> Unit,
    onNavigateToScreener: () -> Unit,
    onNavigateToAi: () -> Unit,
    onRetrySync: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeInWatchlist = state.watchlistCodes.contains(state.activeCode)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(BgVoid)
            .testTag("market_screen_list"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.syncError != null) {
            item {
                InlineErrorBanner(
                    message = state.syncError,
                    onRetry = onRetrySync
                )
            }
        }

        // Index summary strip (IHSG & LQ45)
        item {
            IndexSummaryStrip(
                ihsgQuote = state.ihsgQuote,
                lq45Quote = state.lq45Quote,
                onIhsgClick = { onSelectIhsgTimeframe(state.ihsgTimeframe) },
                onLq45Click = { onSelectStock("^JKLQ45") }
            )
        }

        // Dedicated IHSG Chart Widget right below header and above watchlist/screener
        item {
            IhsgChartCard(
                quote = state.ihsgQuote,
                marketStatus = state.marketStatus,
                selectedTimeframe = state.ihsgTimeframe,
                isLoading = state.isIhsgLoading,
                errorMessage = state.ihsgError,
                onTimeframeSelected = onSelectIhsgTimeframe,
                onRetry = { onSelectIhsgTimeframe(state.ihsgTimeframe) }
            )
        }

        // Quick action pills
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickNavPill(
                    label = "TradingView",
                    icon = Icons.Default.CandlestickChart,
                    accent = AccentCyan,
                    onClick = onNavigateToChart,
                    modifier = Modifier.weight(1f)
                )
                QuickNavPill(
                    label = "BSJP / BPJS",
                    icon = Icons.Default.FilterAlt,
                    accent = AccentAmber,
                    onClick = onNavigateToScreener,
                    modifier = Modifier.weight(1f)
                )
                QuickNavPill(
                    label = "AI Analyst",
                    icon = Icons.Default.AutoAwesome,
                    accent = BullGreen,
                    onClick = onNavigateToAi,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick ticker chip row for instant switching
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(state.watchlistCodes, key = { "chip_$it" }) { code ->
                    val symbol = IdxUtils.normalizeIdxSymbol(code)
                    val q = state.quotesMap[symbol]
                    val isSelected = state.activeCode == code
                    val changeColor = when {
                        q == null -> TextMuted
                        q.isPositive -> BullGreen
                        else -> BearRed
                    }
                    Surface(
                        color = if (isSelected) BullGreenSoft else CardSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isSelected) BullGreen else BorderSubtle),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectStock(code) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = code,
                                style = NumericBody.copy(fontWeight = FontWeight.Bold),
                                color = if (isSelected) BullGreen else TextPrimary
                            )
                            if (q != null) {
                                Text(
                                    text = IdxUtils.formatSignedPercent(q.changePercent),
                                    style = NumericCaption.copy(fontWeight = FontWeight.SemiBold),
                                    color = changeColor
                                )
                            }
                        }
                    }
                }
            }
        }

        // Active Stockbit 1D dual-color chart
        item {
            IntradayStockChartCard(
                quote = state.activeQuote,
                codeFallback = state.activeCode,
                isLoading = state.isActiveLoading,
                isInWatchlist = activeInWatchlist,
                errorMessage = state.activeError,
                onToggleWatchlist = { onToggleWatchlist(state.activeCode) },
                onRetry = { onSelectStock(state.activeCode) }
            )
        }

        // Watchlist Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Watchlist BEI",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = "${state.watchlistCodes.size} emiten • Sinkron terakhir: ${state.lastSyncTimeWib}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = null,
                        tint = if (state.marketStatus.isOpen) BullGreen else TextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (state.marketStatus.isOpen) "Auto 12d" else "Standby",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.marketStatus.isOpen) BullGreen else TextMuted
                    )
                }
            }
        }

        // Watchlist items
        items(state.watchlistCodes, key = { "wl_$it" }) { code ->
            val symbol = IdxUtils.normalizeIdxSymbol(code)
            val q = state.quotesMap[symbol]
            val masterName = state.universe.firstOrNull { it.code == code }?.name ?: "BEI • $code"
            WatchlistRowCard(
                code = code,
                companyName = q?.name ?: masterName,
                quote = q,
                isSelected = state.activeCode == code,
                onClick = { onSelectStock(code) }
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun QuickNavPill(
    label: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WatchlistRowCard(
    code: String,
    companyName: String,
    quote: StockQuote?,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isPos = quote?.isPositive ?: true
    val accent = if (quote == null) TextMuted else if (isPos) BullGreen else BearRed

    Surface(
        color = if (isSelected) CardElevated else CardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isSelected) BullGreen.copy(alpha = 0.65f) else BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("watchlist_card_$code")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Code badge + Name
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (quote == null) CardElevated else if (isPos) BullGreenSoft else BearRedSoft),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = code.take(4),
                    style = NumericCaption.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Text(
                    text = companyName,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (quote != null) {
                    Text(
                        text = "Vol ${IdxUtils.formatCompactVolume(quote.volume)} • ${IdxUtils.formatCompactValueIdr(quote.valueEstimateIdr)}",
                        style = NumericCaption,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Center: Mini Sparkline
            if (quote != null && quote.points.size >= 2) {
                MiniSparkline(
                    points = quote.points,
                    prevClose = quote.prevClose,
                    isPositive = isPos,
                    modifier = Modifier
                        .width(56.dp)
                        .height(30.dp)
                        .padding(horizontal = 4.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Right: Price + % change
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (quote != null) IdxUtils.formatStockPrice(quote.price) else "--",
                    style = NumericTitle,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(3.dp))
                if (quote != null) {
                    Surface(
                        color = if (isPos) BullGreenSoft else BearRedSoft,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = IdxUtils.formatSignedPercent(quote.changePercent),
                            style = NumericCaption.copy(fontWeight = FontWeight.Bold),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Text(
                        text = "Memuat...",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}
