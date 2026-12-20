package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChartPoint
import com.example.data.model.StockQuote
import com.example.data.util.IdxUtils
import com.example.ui.theme.BearRed
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BullGreen
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSurface
import com.example.ui.theme.NumericCaption
import com.example.ui.theme.NumericDisplayLarge
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Stockbit-style 1D dual-color intraday chart:
 * - Green stroke & area strictly above Prev Close baseline
 * - Red stroke & area strictly below Prev Close baseline
 * - Dashed Prev Close line + interactive WIB crosshair
 * - Complete BEI OHLCV / Value / ARA / ARB grid
 */
@Composable
fun IntradayStockChartCard(
    quote: StockQuote?,
    codeFallback: String,
    isLoading: Boolean,
    isInWatchlist: Boolean,
    errorMessage: String?,
    onToggleWatchlist: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    var scrubbed by remember(quote) { mutableStateOf<ChartPoint?>(null) }

    val displayPrice = scrubbed?.close ?: quote?.price ?: 0.0
    val prevClose = quote?.prevClose ?: displayPrice
    val displayChange = displayPrice - prevClose
    val displayPct = if (prevClose > 0.0) (displayChange / prevClose) * 100.0 else 0.0
    val (ara, arb) = remember(prevClose) { IdxUtils.calculateAraArb(prevClose) }

    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("stockbit_1d_chart_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = quote?.code ?: codeFallback,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        if (quote?.sector?.isNotBlank() == true) {
                            Surface(
                                color = CardElevated,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = quote.sector,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = quote?.name ?: "Memuat informasi emiten...",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onToggleWatchlist,
                    modifier = Modifier.testTag("toggle_watchlist_button")
                ) {
                    Icon(
                        imageVector = if (isInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Toggle Watchlist",
                        tint = if (isInWatchlist) BullGreen else TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (quote != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Rp${IdxUtils.formatStockPrice(displayPrice)}",
                            style = NumericDisplayLarge,
                            color = if (displayChange >= 0) BullGreen else BearRed
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PriceChangePill(change = displayChange, changePercent = displayPct)
                            Text(
                                text = if (scrubbed != null) {
                                    IdxUtils.formatTimestampWib(scrubbed!!.timestampSec)
                                } else {
                                    "1D • ${IdxUtils.formatTimestampWib(quote.marketTimeSec)}"
                                },
                                style = NumericCaption,
                                color = TextSecondary
                            )
                        }
                    }

                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = BullGreen
                        )
                    }
                }
            } else if (errorMessage != null) {
                InlineErrorBanner(message = errorMessage, onRetry = onRetry)
            }

            Spacer(modifier = Modifier.height(12.dp))

            val points = quote?.points.orEmpty()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
            ) {
                if (points.size >= 2) {
                    DualColorStockbitCanvas(
                        points = points,
                        prevClose = prevClose,
                        selectedPoint = scrubbed,
                        onSelectPoint = { scrubbed = it }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CardElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = BullGreen, strokeWidth = 2.dp)
                        } else {
                            Text(
                                text = errorMessage ?: "Data grafik 1D belum tersedia.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = BorderSubtle, thickness = 0.8.dp)
            Spacer(modifier = Modifier.height(10.dp))

            // Stockbit OHLCV + ARA/ARB Key Stats Grid
            Row(modifier = Modifier.fillMaxWidth()) {
                MetricCell("Prev", quote?.let { IdxUtils.formatStockPrice(it.prevClose) } ?: "-", modifier = Modifier.weight(1f))
                MetricCell("Open", quote?.let { IdxUtils.formatStockPrice(it.open) } ?: "-", modifier = Modifier.weight(1f))
                MetricCell("High", quote?.let { IdxUtils.formatStockPrice(it.dayHigh) } ?: "-", valueColor = BullGreen, modifier = Modifier.weight(1f))
                MetricCell("Low", quote?.let { IdxUtils.formatStockPrice(it.dayLow) } ?: "-", valueColor = BearRed, modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                MetricCell("Volume", quote?.let { IdxUtils.formatCompactVolume(it.volume) } ?: "-", modifier = Modifier.weight(1f))
                MetricCell("Value Est.", quote?.let { IdxUtils.formatCompactValueIdr(it.valueEstimateIdr) } ?: "-", modifier = Modifier.weight(1f))
                MetricCell("ARA", if (ara > 0) IdxUtils.formatStockPrice(ara) else "-", valueColor = BullGreen, modifier = Modifier.weight(1f))
                MetricCell("ARB", if (arb > 0) IdxUtils.formatStockPrice(arb) else "-", valueColor = BearRed, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DualColorStockbitCanvas(
    points: List<ChartPoint>,
    prevClose: Double,
    selectedPoint: ChartPoint?,
    onSelectPoint: (ChartPoint?) -> Unit
) {
    val (minVal, maxVal) = remember(points, prevClose) {
        val rawMin = minOf(points.minOf { it.close }, prevClose)
        val rawMax = maxOf(points.maxOf { it.close }, prevClose)
        val pad = ((rawMax - rawMin) * 0.10).coerceAtLeast(1.0)
        (rawMin - pad) to (rawMax + pad)
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(points) {
                detectTapGestures(
                    onPress = { offset ->
                        val idx = ((offset.x / size.width.toFloat()) * (points.size - 1))
                            .roundToInt()
                            .coerceIn(0, points.lastIndex)
                        onSelectPoint(points[idx])
                        tryAwaitRelease()
                        onSelectPoint(null)
                    }
                )
            }
            .pointerInput(points) {
                detectHorizontalDragGestures(
                    onDragEnd = { onSelectPoint(null) },
                    onDragCancel = { onSelectPoint(null) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val idx = ((change.position.x / size.width.toFloat()) * (points.size - 1))
                            .roundToInt()
                            .coerceIn(0, points.lastIndex)
                        onSelectPoint(points[idx])
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val span = (maxVal - minVal).coerceAtLeast(0.01)

        fun yFor(price: Double): Float {
            return (h - (((price - minVal) / span) * h)).toFloat().coerceIn(4f, h - 4f)
        }

        val prevY = yFor(prevClose)

        val linePath = Path()
        val areaToPrev = Path()
        val stepX = w / (points.size - 1).coerceAtLeast(1)

        points.forEachIndexed { idx, pt ->
            val x = idx * stepX
            val y = yFor(pt.close)
            if (idx == 0) {
                linePath.moveTo(x, y)
                areaToPrev.moveTo(x, prevY)
                areaToPrev.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                areaToPrev.lineTo(x, y)
            }
        }
        areaToPrev.lineTo(w, prevY)
        areaToPrev.close()

        // Upper region (Green above Prev Close)
        clipRect(left = 0f, top = 0f, right = w, bottom = prevY) {
            drawPath(
                path = areaToPrev,
                brush = Brush.verticalGradient(
                    colors = listOf(BullGreen.copy(alpha = 0.28f), BullGreen.copy(alpha = 0.02f)),
                    startY = 0f,
                    endY = prevY
                )
            )
            drawPath(
                path = linePath,
                color = BullGreen,
                style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Lower region (Red below Prev Close)
        clipRect(left = 0f, top = prevY, right = w, bottom = h) {
            drawPath(
                path = areaToPrev,
                brush = Brush.verticalGradient(
                    colors = listOf(BearRed.copy(alpha = 0.02f), BearRed.copy(alpha = 0.28f)),
                    startY = prevY,
                    endY = h
                )
            )
            drawPath(
                path = linePath,
                color = BearRed,
                style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Dashed Prev Close line
        drawLine(
            color = TextMuted.copy(alpha = 0.85f),
            start = Offset(0f, prevY),
            end = Offset(w, prevY),
            strokeWidth = 1.6f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
        )

        // Live endpoint dot
        val last = points.last()
        val lastColor = if (last.close >= prevClose) BullGreen else BearRed
        val lastY = yFor(last.close)
        val lastX = (points.size - 1) * stepX
        drawCircle(color = lastColor.copy(alpha = 0.25f), radius = 12f, center = Offset(lastX, lastY))
        drawCircle(color = lastColor, radius = 5f, center = Offset(lastX, lastY))

        // Scrub crosshair
        selectedPoint?.let { sp ->
            val idx = points.indexOf(sp).coerceAtLeast(0)
            val cx = idx * stepX
            val cy = yFor(sp.close)
            val cColor = if (sp.close >= prevClose) BullGreen else BearRed
            drawLine(
                color = TextSecondary.copy(alpha = 0.7f),
                start = Offset(cx, 0f),
                end = Offset(cx, h),
                strokeWidth = 1.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            )
            drawCircle(color = Color.White, radius = 8f, center = Offset(cx, cy))
            drawCircle(color = cColor, radius = 5f, center = Offset(cx, cy))
        }
    }
}

@Composable
fun MiniSparkline(
    points: List<ChartPoint>,
    prevClose: Double,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    val strokeColor = if (isPositive) BullGreen else BearRed
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val minVal = minOf(points.minOf { it.close }, prevClose)
        val maxVal = maxOf(points.maxOf { it.close }, prevClose)
        val span = (maxVal - minVal).coerceAtLeast(0.01)
        val stepX = size.width / (points.size - 1)
        val path = Path()
        points.forEachIndexed { i, p ->
            val x = i * stepX
            val y = (size.height - (((p.close - minVal) / span) * size.height)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = strokeColor,
            style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
