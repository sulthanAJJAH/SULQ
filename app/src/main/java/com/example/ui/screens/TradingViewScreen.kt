package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.util.IdxUtils
import com.example.ui.components.IntradayStockChartCard
import com.example.ui.theme.BgVoid
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenSoft
import com.example.ui.theme.CardSurface
import com.example.ui.theme.NumericBody
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.SulqUiState

private enum class ChartTabMode(val label: String) {
    TRADING_VIEW("TradingView Chart"),
    TECHNICAL("Analisis Teknikal"),
    FALLBACK_1D("1D .JK Lokal")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TradingViewScreen(
    state: SulqUiState,
    onSelectStock: (String) -> Unit,
    onToggleWatchlist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf(ChartTabMode.TRADING_VIEW) }
    var webError by remember(state.activeCode, mode) { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }

    val tvSymbol = remember(state.activeCode) {
        when (state.activeCode.uppercase()) {
            "IHSG", "^JKSE" -> "IDX:COMPOSITE"
            "LQ45", "^JKLQ45" -> "IDX:LQ45"
            else -> "IDX:${IdxUtils.displayCodeFromSymbol(state.activeCode)}"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgVoid)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("tradingview_screen")
    ) {
        // Header + Ticker switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Chart & Analisis",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Text(
                    text = "Simbol: $tvSymbol • Asia/Jakarta (WIB)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            if (mode != ChartTabMode.FALLBACK_1D) {
                TextButton(onClick = { mode = ChartTabMode.FALLBACK_1D }) {
                    Text("Pakai 1D .JK", color = BullGreen)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Quick stock selector chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            val quickList = listOf("IHSG") + state.watchlistCodes
            items(quickList, key = { "tv_chip_$it" }) { code ->
                val selected = state.activeCode.equals(code, ignoreCase = true) ||
                    (code == "IHSG" && state.activeCode == "^JKSE")
                Surface(
                    color = if (selected) BullGreenSoft else CardSurface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (selected) BullGreen else BorderSubtle),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            if (code == "IHSG") onSelectStock("^JKSE") else onSelectStock(code)
                        }
                ) {
                    Text(
                        text = code,
                        style = NumericBody.copy(fontWeight = FontWeight.Bold),
                        color = if (selected) BullGreen else TextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Mode switcher tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CardSurface)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ChartTabMode.entries.forEach { tab ->
                val isSelected = mode == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) BullGreenSoft else CardSurface)
                        .clickable {
                            mode = tab
                            webError = false
                            reloadKey++
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isSelected) BullGreen else TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (mode == ChartTabMode.FALLBACK_1D || webError) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (webError) {
                    Surface(
                        color = CardSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Widget TradingView tidak dapat dimuat. Fallback otomatis ke chart 1D .JK live.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                webError = false
                                reloadKey++
                            }) {
                                Text("Muat Ulang", color = BullGreen)
                            }
                        }
                    }
                }
                val fallbackQuote = if (state.activeCode == "IHSG" || state.activeCode == "^JKSE") {
                    state.ihsgQuote
                } else state.activeQuote
                IntradayStockChartCard(
                    quote = fallbackQuote,
                    codeFallback = state.activeCode,
                    isLoading = state.isActiveLoading,
                    isInWatchlist = state.watchlistCodes.contains(state.activeCode),
                    errorMessage = state.activeError,
                    onToggleWatchlist = { onToggleWatchlist(state.activeCode) },
                    onRetry = { onSelectStock(state.activeCode) }
                )
            }
        } else {
            val htmlContent = remember(tvSymbol, mode, reloadKey) {
                if (mode == ChartTabMode.TRADING_VIEW) {
                    buildTradingViewChartHtml(tvSymbol)
                } else {
                    buildTradingViewTechnicalHtml(tvSymbol)
                }
            }

            Surface(
                color = CardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
            ) {
                AndroidView(
                    factory = { context ->
                        WebView(context).apply {
                            setBackgroundColor(android.graphics.Color.parseColor("#0B0D10"))
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            webViewClient = object : WebViewClient() {
                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        webError = true
                                    }
                                }
                            }
                        }
                    },
                    update = { webView ->
                        val currentTag = webView.tag as? String
                        val newTag = "${tvSymbol}_${mode.name}_$reloadKey"
                        if (currentTag != newTag) {
                            webView.tag = newTag
                            webView.loadDataWithBaseURL(
                                "https://www.tradingview.com",
                                htmlContent,
                                "text/html",
                                "UTF-8",
                                null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

private fun buildTradingViewChartHtml(symbol: String): String = """
    <!DOCTYPE html>
    <html>
    <head>
      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
      <style>
        html, body { margin:0; padding:0; width:100%; height:100%; background:#0B0D10; overflow:hidden; }
        .tv-wrap { width:100%; height:100%; }
      </style>
    </head>
    <body>
      <div class="tradingview-widget-container tv-wrap">
        <div class="tradingview-widget-container__widget tv-wrap"></div>
        <script type="text/javascript" src="https://s3.tradingview.com/external-embedding/embed-widget-advanced-chart.js" async>
        {
          "autosize": true,
          "symbol": "$symbol",
          "interval": "15",
          "timezone": "Asia/Jakarta",
          "theme": "dark",
          "style": "1",
          "locale": "id",
          "backgroundColor": "rgba(11, 13, 16, 1)",
          "gridColor": "rgba(36, 41, 51, 0.45)",
          "hide_top_toolbar": false,
          "hide_legend": false,
          "allow_symbol_change": true,
          "save_image": false,
          "calendar": false,
          "support_host": "https://www.tradingview.com"
        }
        </script>
      </div>
    </body>
    </html>
""".trimIndent()

private fun buildTradingViewTechnicalHtml(symbol: String): String = """
    <!DOCTYPE html>
    <html>
    <head>
      <meta name="viewport" content="width=device-width, initial-scale=1.0">
      <style>
        html, body { margin:0; padding:8px; background:#0B0D10; color:#F3F4F6; }
        .card { width:100%; margin-bottom:12px; }
      </style>
    </head>
    <body>
      <div class="card">
        <script type="text/javascript" src="https://s3.tradingview.com/external-embedding/embed-widget-symbol-info.js" async>
        {
          "symbol": "$symbol",
          "width": "100%",
          "locale": "id",
          "colorTheme": "dark",
          "isTransparent": true
        }
        </script>
      </div>
      <div class="card" style="height:440px;">
        <script type="text/javascript" src="https://s3.tradingview.com/external-embedding/embed-widget-technical-analysis.js" async>
        {
          "interval": "1D",
          "width": "100%",
          "isTransparent": true,
          "height": 420,
          "symbol": "$symbol",
          "showIntervalTabs": true,
          "displayMode": "single",
          "locale": "id",
          "colorTheme": "dark"
        }
        </script>
      </div>
    </body>
    </html>
""".trimIndent()
