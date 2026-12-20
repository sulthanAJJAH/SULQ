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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.FlowSummaryItem
import com.example.data.util.IdxUtils
import com.example.ui.components.MetricCell
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentCyanSoft
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedSoft
import com.example.ui.theme.BgVoid
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenSoft
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSurface
import com.example.ui.theme.NumericCaption
import com.example.ui.theme.NumericTitle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.SulqUiState

private enum class FlowFilter(val label: String) {
    ALL("Flow Kuat"),
    GAINER("Top Gainer"),
    LOSER("Top Loser"),
    VALUE("Top Value"),
    MOMENTUM("Momentum")
}

@Composable
fun FlowScreen(
    state: SulqUiState,
    onInspectStock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var filter by remember { mutableStateOf(FlowFilter.ALL) }

    val displayed = remember(state.flowItems, filter) {
        when (filter) {
            FlowFilter.ALL -> state.flowItems
            FlowFilter.GAINER -> state.flowItems.sortedByDescending { it.quote.changePercent }
            FlowFilter.LOSER -> state.flowItems.sortedBy { it.quote.changePercent }
            FlowFilter.VALUE -> state.flowItems.sortedByDescending { it.quote.valueEstimateIdr }
            FlowFilter.MOMENTUM -> state.flowItems.sortedByDescending { it.pressureScore }
        }
    }

    val activeQuote = state.activeQuote

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(BgVoid)
            .testTag("flow_screen"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + transparency note
        item {
            Surface(
                color = AccentCyanSoft,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.8.dp, AccentCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Serokin Flow & Statistik BEI",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Estimasi akumulasi/distribusi intraday dihitung dari delta harga & volume candle live Yahoo Finance (VWAP & buying pressure).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Active emitent stats snapshot
        if (activeQuote != null) {
            val (ara, arb) = IdxUtils.calculateAraArb(activeQuote.prevClose)
            item {
                Surface(
                    color = CardSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Statistik Emiten Aktif • ${activeQuote.code}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricCell("52W High", if (activeQuote.week52High > 0) IdxUtils.formatStockPrice(activeQuote.week52High) else "-", valueColor = BullGreen, modifier = Modifier.weight(1f))
                            MetricCell("52W Low", if (activeQuote.week52Low > 0) IdxUtils.formatStockPrice(activeQuote.week52Low) else "-", valueColor = BearRed, modifier = Modifier.weight(1f))
                            MetricCell("ARA", IdxUtils.formatStockPrice(ara), valueColor = BullGreen, modifier = Modifier.weight(1f))
                            MetricCell("ARB", IdxUtils.formatStockPrice(arb), valueColor = BearRed, modifier = Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricCell("Open", IdxUtils.formatStockPrice(activeQuote.open), modifier = Modifier.weight(1f))
                            MetricCell("Prev", IdxUtils.formatStockPrice(activeQuote.prevClose), modifier = Modifier.weight(1f))
                            MetricCell("Volume", IdxUtils.formatCompactVolume(activeQuote.volume), modifier = Modifier.weight(1f))
                            MetricCell("Est. Value", IdxUtils.formatCompactValueIdr(activeQuote.valueEstimateIdr), modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Filter row
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FlowFilter.entries) { f ->
                    val selected = filter == f
                    Surface(
                        color = if (selected) BullGreenSoft else CardSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (selected) BullGreen else BorderSubtle),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { filter = f }
                    ) {
                        Text(
                            text = f.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) BullGreen else TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }

        if (displayed.isEmpty()) {
            item {
                Surface(
                    color = CardSurface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Menunggu sinkronisasi volume intraday saham BEI...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(displayed, key = { "flow_${it.quote.code}" }) { item ->
                FlowMetricCard(
                    item = item,
                    onClick = { onInspectStock(item.quote.code) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun FlowMetricCard(
    item: FlowSummaryItem,
    onClick: () -> Unit
) {
    val q = item.quote
    val isAccum = item.pressureScore >= 12.0
    val isDist = item.pressureScore <= -12.0
    val accent = when {
        isAccum -> BullGreen
        isDist -> BearRed
        else -> AccentAmber
    }
    val bg = when {
        isAccum -> BullGreenSoft
        isDist -> BearRedSoft
        else -> CardElevated
    }

    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = q.code,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = item.flowLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "VWAP Est. Rp${IdxUtils.formatStockPrice(item.vwapEstimate)} • ${IdxUtils.formatCompactValueIdr(q.valueEstimateIdr)}",
                        style = NumericCaption,
                        color = TextSecondary
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Rp${IdxUtils.formatStockPrice(q.price)}",
                        style = NumericTitle,
                        color = TextPrimary
                    )
                    Text(
                        text = IdxUtils.formatSignedPercent(q.changePercent),
                        style = NumericCaption.copy(fontWeight = FontWeight.Bold),
                        color = if (q.isPositive) BullGreen else BearRed
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Buy Pressure ${item.buyVolumeEstPct}%",
                    style = NumericCaption,
                    color = BullGreen
                )
                Text(
                    text = "Sell Pressure ${100 - item.buyVolumeEstPct}%",
                    style = NumericCaption,
                    color = BearRed
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { item.buyVolumeEstPct / 100f },
                color = BullGreen,
                trackColor = BearRed.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(6.dp))
            )
        }
    }
}
