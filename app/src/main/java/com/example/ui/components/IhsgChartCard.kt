package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ChartPoint
import com.example.data.model.ChartTimeframe
import com.example.data.model.MarketStatusInfo
import com.example.data.model.StockQuote
import com.example.data.util.IdxUtils
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedSoft
import com.example.ui.theme.BorderStrong
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenSoft
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSurface
import com.example.ui.theme.NumericCaption
import com.example.ui.theme.NumericHeadline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Dedicated IHSG (IDX Composite) interactive area chart widget for top of Market/Beranda.
 * Styled after Stockbit/Floq dark minimalism with interactive scrub tooltip & timeframe switcher.
 */
@Composable
fun IhsgChartCard(
    quote: StockQuote?,
    marketStatus: MarketStatusInfo,
    selectedTimeframe: ChartTimeframe,
    isLoading: Boolean,
    errorMessage: String?,
    onTimeframeSelected: (ChartTimeframe) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPoint by remember(quote, selectedTimeframe) { mutableStateOf<ChartPoint?>(null) }

    val displayPrice = selectedPoint?.close ?: quote?.price ?: 0.0
    val prevClose = quote?.prevClose ?: displayPrice
    val displayChange = displayPrice - prevClose
    val displayPct = if (prevClose > 0.0) (displayChange / prevClose) * 100.0 else 0.0
    val isPositive = displayChange >= 0.0
    val accentColor by animateColorAsState(
        targetValue = if (isPositive) BullGreen else BearRed,
        label = "ihsgAccent"
    )

    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ihsg_chart_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header row: title + Buka/Tutup badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "IHSG (IDX Composite)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Surface(
                            color = if (marketStatus.isOpen) BullGreenSoft else BearRedSoft,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(if (marketStatus.isOpen) BullGreen else BearRed)
                                )
                                Text(
                                    text = if (marketStatus.isOpen) "Buka" else "Tutup",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (marketStatus.isOpen) BullGreen else BearRed
                                )
                            }
                        }
                    }
                    Text(
                        text = "^JKSE • ${if (quote?.isCached == true) "Cache Terakhir" else "Yahoo Finance Live"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }

                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = accentColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Index value + point & percent change
            if (quote != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = IdxUtils.formatStockPrice(displayPrice, isIndex = true),
                            style = NumericHeadline,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PriceChangePill(
                                change = displayChange,
                                changePercent = displayPct,
                                isIndex = true
                            )
                            Text(
                                text = if (selectedPoint != null) {
                                    IdxUtils.formatTimestampWib(
                                        selectedPoint!!.timestampSec,
                                        includeDate = selectedTimeframe != ChartTimeframe.D1
                                    )
                                } else {
                                    IdxUtils.formatTimestampWib(
                                        quote.marketTimeSec,
                                        includeDate = true
                                    )
                                },
                                style = NumericCaption,
                                color = TextSecondary
                            )
                        }
                    }

                    // Active tooltip volume badge when scrubbing
                    if (selectedPoint != null) {
                        Surface(
                            color = CardElevated,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(0.5.dp, BorderStrong)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text("Vol", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                Text(
                                    text = IdxUtils.formatCompactNumber(selectedPoint!!.volume.toDouble()),
                                    style = NumericCaption.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }
            } else if (errorMessage != null) {
                InlineErrorBanner(message = errorMessage, onRetry = onRetry)
            } else {
                Text(
                    text = "Memuat indeks IHSG (^JKSE)...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Interactive Area / Line Chart Canvas
            val points = quote?.points.orEmpty()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
            ) {
                if (points.size >= 2) {
                    IhsgAreaCanvas(
                        points = points,
                        prevClose = prevClose,
                        lineColor = accentColor,
                        selectedPoint = selectedPoint,
                        onSelectPoint = { selectedPoint = it }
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
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = BullGreen
                            )
                        } else {
                            Text(
                                text = errorMessage ?: "Menunggu titik grafik IHSG...",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Timeframe Switcher Chips: 1D, 1W, 1M, 3M, YTD, 1Y (48dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartTimeframe.entries.forEach { tf ->
                    val isSelected = tf == selectedTimeframe
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) accentColor.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable { onTimeframeSelected(tf) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("ihsg_tf_${tf.label}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tf.label,
                            style = NumericCaption.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) accentColor else TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IhsgAreaCanvas(
    points: List<ChartPoint>,
    prevClose: Double,
    lineColor: Color,
    selectedPoint: ChartPoint?,
    onSelectPoint: (ChartPoint?) -> Unit
) {
    val minVal = remember(points, prevClose) {
        val rawMin = minOf(points.minOf { it.close }, prevClose)
        val rawMax = maxOf(points.maxOf { it.close }, prevClose)
        val pad = ((rawMax - rawMin) * 0.08).coerceAtLeast(1.0)
        rawMin - pad
    }
    val maxVal = remember(points, prevClose) {
        val rawMin = minOf(points.minOf { it.close }, prevClose)
        val rawMax = maxOf(points.maxOf { it.close }, prevClose)
        val pad = ((rawMax - rawMin) * 0.08).coerceAtLeast(1.0)
        rawMax + pad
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

        // Subtle horizontal gridlines
        for (i in 1..3) {
            val gy = h * i / 4f
            drawLine(
                color = BorderSubtle.copy(alpha = 0.55f),
                start = Offset(0f, gy),
                end = Offset(w, gy),
                strokeWidth = 1f
            )
        }

        // Prev close dashed baseline
        val prevY = yFor(prevClose)
        drawLine(
            color = TextMuted.copy(alpha = 0.7f),
            start = Offset(0f, prevY),
            end = Offset(w, prevY),
            strokeWidth = 1.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        )

        val linePath = Path()
        val areaPath = Path()
        val stepX = w / (points.size - 1).coerceAtLeast(1)

        points.forEachIndexed { idx, pt ->
            val x = idx * stepX
            val y = yFor(pt.close)
            if (idx == 0) {
                linePath.moveTo(x, y)
                areaPath.moveTo(x, h)
                areaPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                areaPath.lineTo(x, y)
            }
        }
        areaPath.lineTo(w, h)
        areaPath.close()

        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.30f), Color.Transparent),
                startY = 0f,
                endY = h
            )
        )

        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // End live dot
        val lastPt = points.last()
        val lastX = (points.size - 1) * stepX
        val lastY = yFor(lastPt.close)
        drawCircle(color = lineColor.copy(alpha = 0.25f), radius = 11f, center = Offset(lastX, lastY))
        drawCircle(color = lineColor, radius = 5f, center = Offset(lastX, lastY))

        // Interactive crosshair
        selectedPoint?.let { sp ->
            val idx = points.indexOf(sp).coerceAtLeast(0)
            val cx = idx * stepX
            val cy = yFor(sp.close)
            drawLine(
                color = TextSecondary.copy(alpha = 0.7f),
                start = Offset(cx, 0f),
                end = Offset(cx, h),
                strokeWidth = 1.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            )
            drawCircle(color = Color.White, radius = 8f, center = Offset(cx, cy))
            drawCircle(color = lineColor, radius = 5f, center = Offset(cx, cy))
        }
    }
}
