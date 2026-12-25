package com.example.ai

import android.util.Log
import com.example.ui.util.AppLang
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

private const val TAG = "AllouAiRepo"
const val AI_PRIMARY_MODEL = "gemini-4-hydrogen"
const val AI_FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiInsightReport(
    val summary: String,
    val healthLevel: String, // "good" | "warning" | "critical"
    val keyFindings: List<String>,
    val restockPriorities: List<String>,
    val debtFollowUps: List<String>,
    val nextActions: List<String>
) {
    companion object {
        fun fromJson(rawJson: String): AiInsightReport {
            val json = JSONObject(rawJson)
            fun readStringList(key: String): List<String> {
                val arr = json.optJSONArray(key) ?: return emptyList()
                return (0 until arr.length())
                    .mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
            }
            return AiInsightReport(
                summary = json.optString("summary").trim(),
                healthLevel = json.optString("healthLevel", "good").lowercase(),
                keyFindings = readStringList("keyFindings"),
                restockPriorities = readStringList("restockPriorities"),
                debtFollowUps = readStringList("debtFollowUps"),
                nextActions = readStringList("nextActions")
            )
        }
    }
}

object AiErrorClassifier {
    fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }
}

class AllouAiRepository {

    private val sharedSystemInstruction = content {
        text(
            "You are the concise commercial ERP & POS advisor for ALLOU FOOD (sales, invoices, " +
                "customers, receivables, products, inventory, distribution, and expenses in Morocco, " +
                "currency DH). Base every number strictly on the live business snapshot supplied by the app. " +
                "Never invent invoices, prices, customers, or stock counts. If data is empty, say so clearly " +
                "and suggest a practical first step. Reply in the exact language requested (Arabic or French). " +
                "Do not suggest manufacturing or recipe features. Keep answers crisp, actionable, and readable on a phone."
        )
    }

    private val insightSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "2-3 sentence executive summary grounded in the supplied figures."),
            "healthLevel" to Schema.enumeration(
                values = listOf("good", "warning", "critical"),
                description = "Overall commercial health based on cash flow, margins, debt, and stock alerts."
            ),
            "keyFindings" to Schema.array(
                items = Schema.string(),
                description = "Up to 4 short factual findings using exact DH or quantity figures."
            ),
            "restockPriorities" to Schema.array(
                items = Schema.string(),
                description = "Specific low-stock or out-of-stock products to reorder first."
            ),
            "debtFollowUps" to Schema.array(
                items = Schema.string(),
                description = "Specific customers with unpaid balances to follow up with."
            ),
            "nextActions" to Schema.array(
                items = Schema.string(),
                description = "Up to 4 concrete next steps for the manager today."
            )
        )
    )

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun insightConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = insightSchema
        // maxOutputTokens is shared with internal thinking tokens; 4096 avoids ResponseStoppedException.
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryChatModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency low safely.
        Firebase.ai.generativeModel(
            modelName = AI_PRIMARY_MODEL,
            generationConfig = chatConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AI_FALLBACK_MODEL,
            generationConfig = chatConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val primaryInsightModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AI_PRIMARY_MODEL,
            generationConfig = insightConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackInsightModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AI_FALLBACK_MODEL,
            generationConfig = insightConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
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
            Log.w(TAG, "Primary model ($AI_PRIMARY_MODEL) timed out; failing over to $AI_FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!AiErrorClassifier.isTransient(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($AI_PRIMARY_MODEL) hit transient error; failing over to $AI_FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamBusinessChatReply(
        history: List<Content>,
        userQuestion: String,
        businessSnapshot: String,
        lang: AppLang,
        onPartialText: (String) -> Unit
    ): String {
        val langLabel = if (lang == AppLang.AR) "Arabic" else "French"
        val promptWithContext = buildString {
            appendLine("Respond in $langLabel.")
            appendLine("LIVE ALLOU FOOD SNAPSHOT:")
            appendLine(businessSnapshot)
            appendLine()
            appendLine("MANAGER QUESTION:")
            append(userQuestion.trim())
        }

        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            chat.sendMessageStream(promptWithContext).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartialText(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    suspend fun generateExecutiveInsight(
        businessSnapshot: String,
        lang: AppLang
    ): AiInsightReport {
        val langLabel = if (lang == AppLang.AR) "Arabic" else "French"
        val prompt = buildString {
            appendLine("Analyze this ALLOU FOOD commercial ERP/POS snapshot and produce a structured executive JSON report in $langLabel.")
            appendLine("Use exact figures from the snapshot. If lists have no issues, return a single brief note stating no action is needed.")
            appendLine()
            append(businessSnapshot)
        }

        val jsonString = runWithFallback(primaryInsightModel, fallbackInsightModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            error("Model returned empty JSON insight.")
        }
        return AiInsightReport.fromJson(jsonString)
    }
}
