package com.example.data.repository

import android.util.Log
import com.example.data.model.AiStructuredAnalysis
import com.example.data.model.StockQuote
import com.example.data.util.IdxUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiAnalystRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class AiAnalystRepository {

    private val systemPrompt = content {
        text(
            "Kamu adalah SULQ AI Analyst, analis pasar modal Indonesia (BEI/IDX) bergaya profesional, tegas, dan objektif. " +
                "Selalu gunakan Bahasa Indonesia ringkas. " +
                "Perhitungkan fee transaksi BEI (fee beli 0,15%, fee jual 0,25%, total round-trip ~0,40%), " +
                "aturan fraksi harga (tick size), batas ARA/ARB, serta risiko gap-down pembukaan pagi untuk strategi BSJP. " +
                "Jangan pernah mengarang angka harga yang tidak diberikan dalam konteks; nyatakan disclaimer singkat bahwa ini bukan rekomendasi finansial pasti."
        )
    }

    private val structuredSchema = Schema.obj(
        properties = mapOf(
            "verdict" to Schema.string(description = "Singkat: BUY ON WEAKNESS, SPECULATIVE BUY, HOLD, atau WAIT & SEE"),
            "confidenceScore" to Schema.integer(description = "Skor keyakinan sinyal 1 sampai 100"),
            "strategyFit" to Schema.string(description = "BSJP, BPJS, SWING, atau AVOID"),
            "entryArea" to Schema.string(description = "Rentang harga entry dalam Rupiah sesuai fraksi BEI"),
            "targetArea" to Schema.string(description = "Rentang target jual dalam Rupiah"),
            "cutLossMorning" to Schema.string(description = "Batas cut loss pagi antisipasi gap-down"),
            "gapDownRiskNote" to Schema.string(description = "Catatan singkat risiko gap-down pembukaan sesi berikutnya"),
            "feeNetEstimate" to Schema.string(description = "Estimasi net profit setelah fee beli 0.15% dan jual 0.25%"),
            "summaryPoints" to Schema.array(
                items = Schema.string(),
                description = "3 sampai 4 poin analisa tajam berbasis data live"
            ),
            "riskWarning" to Schema.string(description = "1 kalimat peringatan risiko utama")
        )
    )

    private fun chatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPrompt
        )

    private fun structuredModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = structuredSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPrompt
        )

    private val primaryChat by lazy {
        chatModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackChat by lazy {
        chatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val primaryStructured by lazy {
        structuredModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackStructured by lazy {
        structuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun buildQuoteContext(quote: StockQuote?): String {
        if (quote == null) {
            return "Konteks pasar: Belum ada emiten spesifik terpilih. Bahas secara umum aturan BEI, BSJP/BPJS, fee 0.15%/0.25%."
        }
        val (ara, arb) = IdxUtils.calculateAraArb(quote.prevClose)
        val sampleFee = IdxUtils.calculateFeeBreakdown(
            buyPrice = quote.price,
            sellPrice = IdxUtils.roundToTick(quote.price * 1.03, roundUp = true),
            lots = 10
        )
        return buildString {
            appendLine("=== DATA LIVE EMITEN BEI ===")
            appendLine("Kode: ${quote.code} (${quote.name})")
            appendLine("Sektor: ${quote.sector.ifBlank { "BEI" }}")
            appendLine("Harga Terakhir: Rp${IdxUtils.formatStockPrice(quote.price)}")
            appendLine("Prev Close: Rp${IdxUtils.formatStockPrice(quote.prevClose)}")
            appendLine("Perubahan: ${IdxUtils.formatSignedChange(quote.change)} (${IdxUtils.formatSignedPercent(quote.changePercent)})")
            appendLine("Open: Rp${IdxUtils.formatStockPrice(quote.open)} | High: Rp${IdxUtils.formatStockPrice(quote.dayHigh)} | Low: Rp${IdxUtils.formatStockPrice(quote.dayLow)}")
            appendLine("Volume: ${IdxUtils.formatCompactVolume(quote.volume)} | Est. Value: ${IdxUtils.formatCompactValueIdr(quote.valueEstimateIdr)}")
            appendLine("ARA: Rp${IdxUtils.formatStockPrice(ara)} | ARB: Rp${IdxUtils.formatStockPrice(arb)}")
            appendLine("Breakeven dari harga saat ini (fee beli 0.15% + jual 0.25%): Rp${IdxUtils.formatStockPrice(sampleFee.breakevenPrice)}")
            appendLine("Simulasi 10 lot TP +3%: Net ${IdxUtils.formatRupiah(sampleFee.netProfitIdr)} (${IdxUtils.formatSignedPercent(sampleFee.netProfitPercent)})")
            appendLine("Waktu Data: ${IdxUtils.formatTimestampWib(quote.marketTimeSec, includeDate = true)}")
        }
    }

    suspend fun generateStructuredAnalysis(quote: StockQuote): Result<AiStructuredAnalysis> {
        val prompt = """
            Analisa emiten berikut secara terstruktur untuk trader BEI (fokus momentum intraday, BSJP, BPJS, risiko gap-down pagi, dan kalkulasi net fee).
            ${buildQuoteContext(quote)}
            Pastikan seluruh angka harga sesuai fraksi BEI.
        """.trimIndent()

        return try {
            val rawJson = runWithFallback(primaryStructured, fallbackStructured) { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val t = chunk.text
                    if (!t.isNullOrEmpty()) sb.append(t)
                }
                sb.toString()
            }

            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI mengembalikan respons kosong."))
            }

            val obj = JSONObject(rawJson)
            val pointsArr = obj.optJSONArray("summaryPoints")
            val points = buildList {
                if (pointsArr != null) {
                    for (i in 0 until pointsArr.length()) {
                        val s = pointsArr.optString(i)
                        if (s.isNotBlank()) add(s)
                    }
                }
            }

            Result.success(
                AiStructuredAnalysis(
                    code = quote.code,
                    verdict = obj.optString("verdict", "WAIT & SEE"),
                    confidenceScore = obj.optInt("confidenceScore", 50).coerceIn(1, 100),
                    strategyFit = obj.optString("strategyFit", "SWING"),
                    entryArea = obj.optString("entryArea", "-"),
                    targetArea = obj.optString("targetArea", "-"),
                    cutLossMorning = obj.optString("cutLossMorning", "-"),
                    gapDownRiskNote = obj.optString("gapDownRiskNote", "-"),
                    feeNetEstimate = obj.optString("feeNetEstimate", "-"),
                    summaryPoints = if (points.isEmpty()) listOf("Tidak ada poin tambahan.") else points,
                    riskWarning = obj.optString("riskWarning", "Selalu kelola risiko dan ukuran posisi."),
                    generatedAtWib = IdxUtils.nowWibTimeShort()
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Structured analysis timed out", e)
            Result.failure(IllegalStateException("Analisis AI melebihi batas waktu. Silakan coba lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Structured analysis failed", e)
            Result.failure(e)
        }
    }

    suspend fun streamChatReply(
        userMessage: String,
        activeQuote: StockQuote?,
        history: List<Pair<Boolean, String>>, // isUser -> text
        onPartial: (String) -> Unit
    ): Result<String> {
        val chatHistory: List<Content> = history.takeLast(8).map { (isUser, text) ->
            content(if (isUser) "user" else "model") { text(text) }
        }
        val contextualPrompt = buildString {
            appendLine(buildQuoteContext(activeQuote))
            appendLine()
            appendLine("Pertanyaan Trader: $userMessage")
        }

        return try {
            val fullText = runWithFallback(primaryChat, fallbackChat) { model ->
                val chat = model.startChat(history = chatHistory)
                val sb = StringBuilder()
                chat.sendMessageStream(contextualPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        onPartial(sb.toString())
                    }
                }
                sb.toString()
            }

            if (fullText.isBlank()) {
                Result.failure(IllegalStateException("AI mengembalikan jawaban kosong."))
            } else {
                Result.success(fullText)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Chat streaming timed out", e)
            Result.failure(IllegalStateException("Waktu respons AI habis. Silakan kirim ulang."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Chat streaming failed", e)
            Result.failure(e)
        }
    }
}
