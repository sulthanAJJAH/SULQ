package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AiPanelState
import com.example.data.model.AiStructuredAnalysis
import com.example.data.model.ChatMessage
import com.example.data.util.IdxUtils
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.MetricCell
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentAmberSoft
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedSoft
import com.example.ui.theme.BgSurface
import com.example.ui.theme.BgVoid
import com.example.ui.theme.BorderStrong
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenSoft
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSurface
import com.example.ui.theme.NumericCaption
import com.example.ui.theme.TextInverse
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.SulqUiState

@Composable
fun AiAnalystScreen(
    state: SulqUiState,
    onRunAnalysis: () -> Unit,
    onSendMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    var showLocalCalc by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val quickPrompts = remember(state.activeCode) {
        listOf(
            "Analisa BSJP ${state.activeCode} sore ini",
            "Hitung risiko gap-down & cut loss pagi ${state.activeCode}",
            "Apakah ${state.activeCode} cocok BPJS besok?",
            "Berapa net profit TP +3% setelah fee BEI?"
        )
    }

    LaunchedEffect(state.chatMessages.size) {
        if (state.chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(state.chatMessages.lastIndex + 3)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgVoid)
            .testTag("ai_analyst_screen")
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Active stock live context header
            item {
                val q = state.activeQuote
                Surface(
                    color = CardSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = BullGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "SULQ AI Analyst • ${state.activeCode}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = if (q != null) {
                                            "Live Rp${IdxUtils.formatStockPrice(q.price)} (${IdxUtils.formatSignedPercent(q.changePercent)}) • Fee 0,15%/0,25%"
                                        } else {
                                            "Memuat konteks harga live..."
                                        },
                                        style = NumericCaption,
                                        color = if (q?.isPositive == true) BullGreen else TextSecondary
                                    )
                                }
                            }

                            Button(
                                onClick = onRunAnalysis,
                                enabled = state.aiPanelState !is AiPanelState.Loading && q != null,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BullGreen,
                                    contentColor = TextInverse
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("run_ai_analysis_button")
                            ) {
                                Text(
                                    text = "Analisa",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        when (val panel = state.aiPanelState) {
                            is AiPanelState.Idle -> {
                                Text(
                                    text = "Tekan \"Analisa\" untuk ringkasan AI terstruktur (Entry, Target, Cut Loss Pagi, Risiko Gap-Down, & Estimasi Net Fee).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                            is AiPanelState.Loading -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(vertical = 8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = BullGreen
                                    )
                                    Text(
                                        text = "Menganalisa data live ${state.activeCode} dengan Gemini...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                            is AiPanelState.Error -> {
                                InlineErrorBanner(
                                    message = panel.message,
                                    onRetry = onRunAnalysis
                                )
                            }
                            is AiPanelState.Success -> {
                                StructuredAnalysisCard(panel.analysis)
                            }
                        }
                    }
                }
            }

            // Expandable pure-math Local Fee & Gap-Down Calculator
            item {
                LocalFeeCalculatorCard(
                    defaultPrice = state.activeQuote?.price ?: 0.0,
                    expanded = showLocalCalc,
                    onToggle = { showLocalCalc = !showLocalCalc }
                )
            }

            // Quick Prompt Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickPrompts) { prompt ->
                        Surface(
                            color = CardElevated,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(0.8.dp, BorderStrong),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { onSendMessage(prompt) }
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // Chat Messages
            items(state.chatMessages, key = { it.id }) { msg ->
                ChatBubble(msg)
            }
        }

        // Chat Input Bar
        HorizontalDivider(color = BorderSubtle, thickness = 0.8.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgSurface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        text = "Tanya strategi ${state.activeCode}, fee, atau cut loss...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BullGreen,
                    unfocusedBorderColor = BorderStrong,
                    focusedContainerColor = CardSurface,
                    unfocusedContainerColor = CardSurface,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = BullGreen
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_chat_input")
            )

            Surface(
                color = if (inputText.isNotBlank() && !state.isChatSending) BullGreen else CardElevated,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = {
                        if (inputText.isNotBlank() && !state.isChatSending) {
                            val toSend = inputText
                            inputText = ""
                            onSendMessage(toSend)
                        }
                    },
                    enabled = inputText.isNotBlank() && !state.isChatSending,
                    modifier = Modifier.testTag("ai_send_button")
                ) {
                    if (state.isChatSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = TextPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.cd_send_message),
                            tint = if (inputText.isNotBlank()) TextInverse else TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StructuredAnalysisCard(a: AiStructuredAnalysis) {
    val isBull = a.verdict.contains("BUY", ignoreCase = true)
    val verdictColor = if (isBull) BullGreen else AccentAmber
    val verdictBg = if (isBull) BullGreenSoft else AccentAmberSoft

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardElevated)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(color = verdictBg, shape = RoundedCornerShape(6.dp)) {
                Text(
                    text = a.verdict,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = verdictColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Text(
                text = "${a.strategyFit} • Skor ${a.confidenceScore}/100 • ${a.generatedAtWib}",
                style = NumericCaption,
                color = TextSecondary
            )
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            MetricCell("Entry", a.entryArea, modifier = Modifier.weight(1f))
            MetricCell("Target", a.targetArea, valueColor = BullGreen, modifier = Modifier.weight(1f))
            MetricCell("CL Pagi", a.cutLossMorning, valueColor = BearRed, modifier = Modifier.weight(1f))
        }

        Text(
            text = "Net Fee: ${a.feeNetEstimate}",
            style = NumericCaption,
            color = TextPrimary
        )
        Text(
            text = "Gap-Down: ${a.gapDownRiskNote}",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        HorizontalDivider(color = BorderSubtle, thickness = 0.6.dp)

        a.summaryPoints.forEach { pt ->
            Text(
                text = "• $pt",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(14.dp))
            Text(
                text = a.riskWarning,
                style = MaterialTheme.typography.labelSmall,
                color = AccentAmber
            )
        }
    }
}

@Composable
private fun LocalFeeCalculatorCard(
    defaultPrice: Double,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    var buyStr by remember(defaultPrice) {
        mutableStateOf(if (defaultPrice > 0) defaultPrice.toLong().toString() else "1000")
    }
    var sellStr by remember(defaultPrice) {
        mutableStateOf(
            if (defaultPrice > 0) IdxUtils.roundToTick(defaultPrice * 1.03, true).toLong().toString() else "1030"
        )
    }
    var lotStr by remember { mutableStateOf("10") }

    val buy = buyStr.toDoubleOrNull() ?: 0.0
    val sell = sellStr.toDoubleOrNull() ?: 0.0
    val lots = lotStr.toIntOrNull() ?: 1
    val calc = remember(buy, sell, lots) {
        IdxUtils.calculateFeeBreakdown(buy, sell, lots)
    }

    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Calculate, contentDescription = null, tint = BullGreen, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Kalkulator Cepat Fee BEI (Lokal)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "Toggle Kalkulator",
                    tint = TextSecondary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = buyStr,
                            onValueChange = { buyStr = it.filter(Char::isDigit) },
                            label = { Text("Beli (Rp)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = sellStr,
                            onValueChange = { sellStr = it.filter(Char::isDigit) },
                            label = { Text("Jual (Rp)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = lotStr,
                            onValueChange = { lotStr = it.filter(Char::isDigit) },
                            label = { Text("Lot") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.7f)
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricCell("Fee Beli 0,15%", IdxUtils.formatRupiah(calc.buyFee), modifier = Modifier.weight(1f))
                        MetricCell("Fee Jual 0,25%", IdxUtils.formatRupiah(calc.sellFee), modifier = Modifier.weight(1f))
                        MetricCell("Breakeven", "Rp${IdxUtils.formatStockPrice(calc.breakevenPrice)}", AccentAmber, Modifier.weight(1f))
                    }
                    Surface(
                        color = if (calc.netProfitIdr >= 0) BullGreenSoft else BearRedSoft,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Net P/L: ${IdxUtils.formatRupiah(calc.netProfitIdr)} (${IdxUtils.formatSignedPercent(calc.netProfitPercent)}) • Modal: ${IdxUtils.formatRupiah(calc.totalBuyCost)}",
                            style = NumericCaption.copy(fontWeight = FontWeight.Bold),
                            color = if (calc.netProfitIdr >= 0) BullGreen else BearRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(msg: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = when {
                msg.isUser -> BullGreenSoft
                msg.isError -> BearRedSoft
                else -> CardSurface
            },
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (msg.isUser) 14.dp else 4.dp,
                bottomEnd = if (msg.isUser) 4.dp else 14.dp
            ),
            border = BorderStroke(
                0.8.dp,
                when {
                    msg.isUser -> BullGreen.copy(alpha = 0.5f)
                    msg.isError -> BearRed.copy(alpha = 0.5f)
                    else -> BorderSubtle
                }
            ),
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (msg.isStreaming && msg.text.isBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = BullGreen)
                        Text("Menyusun analisa...", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                } else {
                    Text(
                        text = msg.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (msg.isError) BearRed else TextPrimary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (msg.isUser) "Anda • ${msg.timestampWib}" else "SULQ AI • ${msg.timestampWib}",
                    style = NumericCaption,
                    color = TextMuted
                )
            }
        }
    }
}
