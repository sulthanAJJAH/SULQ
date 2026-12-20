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
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ScreenerMode
import com.example.data.model.ScreenerSignal
import com.example.data.util.IdxUtils
import com.example.ui.components.MetricCell
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentAmberSoft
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
fun ScreenerScreen(
    state: SulqUiState,
    onModeChange: (ScreenerMode) -> Unit,
    onLotsChange: (Int) -> Unit,
    onInspectStock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isBsjp = state.screenerMode == ScreenerMode.BSJP
    val windowActive = if (isBsjp) {
        state.marketStatus.isBsjpEntryActive || state.marketStatus.isBsjpExitActive
    } else {
        state.marketStatus.isBpjsEntryActive || state.marketStatus.isBpjsExitActive
    }
    val windowText = if (isBsjp) state.marketStatus.bsjpWindowStatus else state.marketStatus.bpjsWindowStatus

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(BgVoid)
            .testTag("screener_screen"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // BSJP / BPJS mode switcher
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardSurface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ScreenerMode.entries.forEach { m ->
                    val selected = state.screenerMode == m
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) BullGreenSoft else CardSurface)
                            .clickable { onModeChange(m) }
                            .padding(vertical = 10.dp)
                            .testTag("screener_tab_${m.name}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = m.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) BullGreen else TextPrimary
                            )
                            Text(
                                text = m.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) BullGreen else TextMuted
                            )
                        }
                    }
                }
            }
        }

        // Schedule WIB banner
        item {
            Surface(
                color = if (windowActive) BullGreenSoft else CardSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (windowActive) BullGreen else BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = if (windowActive) BullGreen else AccentAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (windowActive) "JENDELA ${state.screenerMode.title} AKTIF" else "JADWAL ${state.screenerMode.title} (WIB)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (windowActive) BullGreen else AccentAmber
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = windowText,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "Fee dihitung otomatis: Beli 0,15% • Jual 0,25% (Round-trip ~0,40%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Lot selector for Net P/L calculation
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Simulasi Lot (Net Fee BEI)",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(1, 5, 10, 25, 50, 100)) { lot ->
                        val selected = state.screenerLots == lot
                        Surface(
                            color = if (selected) BullGreenSoft else CardSurface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (selected) BullGreen else BorderSubtle),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onLotsChange(lot) }
                        ) {
                            Text(
                                text = "$lot Lot",
                                style = NumericBody.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) BullGreen else TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }

        if (state.screenerSignals.isEmpty()) {
            item {
                Surface(
                    color = CardSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Menunggu data harga live Yahoo Finance untuk menghitung skor ${state.screenerMode.title}...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(state.screenerSignals, key = { "${it.mode}_${it.quote.code}" }) { signal ->
                ScreenerSignalCard(
                    signal = signal,
                    onClick = { onInspectStock(signal.quote.code) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ScreenerSignalCard(
    signal: ScreenerSignal,
    onClick: () -> Unit
) {
    val q = signal.quote
    val fee = signal.estimatedFeeBreakdown
    val scoreColor = when {
        signal.score >= 76 -> BullGreen
        signal.score >= 60 -> AccentAmber
        else -> TextSecondary
    }
    val scoreBg = when {
        signal.score >= 76 -> BullGreenSoft
        signal.score >= 60 -> AccentAmberSoft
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
            .testTag("screener_card_${q.code}")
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
                        Surface(color = scoreBg, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = signal.signalTag,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = scoreColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "Last Rp${IdxUtils.formatStockPrice(q.price)} (${IdxUtils.formatSignedPercent(q.changePercent)})",
                        style = NumericCaption,
                        color = if (q.isPositive) BullGreen else BearRed
                    )
                }

                // Score Pill
                Surface(
                    color = scoreBg,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("SKOR", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text(
                            text = "${signal.score}",
                            style = NumericTitle.copy(fontWeight = FontWeight.Bold),
                            color = scoreColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { signal.score / 100f },
                color = scoreColor,
                trackColor = CardElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                MetricCell(
                    label = "Area Entry",
                    value = "${IdxUtils.formatStockPrice(signal.entryLow)}–${IdxUtils.formatStockPrice(signal.entryHigh)}",
                    modifier = Modifier.weight(1.2f)
                )
                MetricCell(
                    label = "Target Jual",
                    value = IdxUtils.formatStockPrice(signal.targetPrice),
                    valueColor = BullGreen,
                    modifier = Modifier.weight(0.9f)
                )
                MetricCell(
                    label = "CL Pagi",
                    value = IdxUtils.formatStockPrice(signal.cutLossPrice),
                    valueColor = BearRed,
                    modifier = Modifier.weight(0.9f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = BorderSubtle, thickness = 0.6.dp)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = BearRed,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "BEP Rp${IdxUtils.formatStockPrice(fee.breakevenPrice)} • R/R 1:${"%.2f".format(signal.riskReward)}",
                        style = NumericCaption,
                        color = TextSecondary
                    )
                }

                Surface(
                    color = if (fee.netProfitIdr >= 0) BullGreenSoft else BearRedSoft,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "Net ${fee.lots}L: ${IdxUtils.formatRupiah(fee.netProfitIdr)} (${IdxUtils.formatSignedPercent(fee.netProfitPercent)})",
                        style = NumericCaption.copy(fontWeight = FontWeight.Bold),
                        color = if (fee.netProfitIdr >= 0) BullGreen else BearRed,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = signal.rationale,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
    }
}
