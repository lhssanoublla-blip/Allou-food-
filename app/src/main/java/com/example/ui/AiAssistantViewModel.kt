package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiInsightReport
import com.example.ai.AllouAiRepository
import com.example.ui.util.AppLang
import com.example.ui.util.FormatUtils
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "AiAssistantVM"

data class AiChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String
)

sealed interface AiInsightUiState {
    data object Idle : AiInsightUiState
    data object Loading : AiInsightUiState
    data class Success(val report: AiInsightReport) : AiInsightUiState
    data class Error(val message: String) : AiInsightUiState
}

sealed interface AiChatUiState {
    data object Idle : AiChatUiState
    data object Loading : AiChatUiState
    data class Streaming(val partialText: String) : AiChatUiState
    data class Error(val message: String) : AiChatUiState
}

data class AiAssistantScreenState(
    val insightState: AiInsightUiState = AiInsightUiState.Idle,
    val chatState: AiChatUiState = AiChatUiState.Idle,
    val messages: List<AiChatMessage> = emptyList()
)

object BusinessSnapshotBuilder {
    fun build(uiState: AllouUiState): String {
        val customersMap = uiState.customersMap
        val confirmed = uiState.confirmedInvoices
        val topDebtors = confirmed
            .mapNotNull { inv ->
                val rem = (inv.totalDh - inv.paidDh).coerceAtLeast(0.0)
                if (rem <= 0.01 || inv.customerId == null) null
                else (customersMap[inv.customerId]?.name ?: "#${inv.customerId}") to rem
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, list) -> list.sum() }
            .entries
            .sortedByDescending { it.value }
            .take(6)

        val lowStock = uiState.lowStockProducts
            .sortedBy { it.currentStock - it.minimumStock }
            .take(8)

        val topProducts = uiState.inventoryAnalytics.topSellingProducts.take(5)
        val recentExpenses = uiState.expenses.take(5)

        return buildString {
            appendLine("Company: ${uiState.companyInfo.name} (${uiState.companyInfo.address})")
            appendLine("Confirmed Invoices: ${uiState.totalInvoicesCount}")
            appendLine("Today Sales: ${FormatUtils.formatDh(uiState.todaySalesDh)}")
            appendLine("Monthly Sales: ${FormatUtils.formatDh(uiState.monthlySalesDh)}")
            appendLine("Total Sales: ${FormatUtils.formatDh(uiState.totalSalesDh)}")
            appendLine("Total Discounts: ${FormatUtils.formatDh(uiState.totalDiscountsDh)}")
            appendLine("Real COGS (cost snapshots): ${FormatUtils.formatDh(uiState.totalCogsDh)}")
            appendLine("Gross Margin: ${FormatUtils.formatDh(uiState.grossMarginDh)}")
            appendLine("Operating Expenses: ${FormatUtils.formatDh(uiState.totalExpensesDh)}")
            appendLine("Net Profit: ${FormatUtils.formatDh(uiState.netProfitDh)}")
            appendLine("Total Receivables (unpaid): ${FormatUtils.formatDh(uiState.totalReceivablesDh)}")
            appendLine("Active Products: ${uiState.products.size}, Low-stock products: ${uiState.lowStockProducts.size}")
            appendLine("Inventory Value: ${FormatUtils.formatDh(uiState.inventoryValueDh)}")

            if (lowStock.isNotEmpty()) {
                appendLine("Low Stock Products:")
                lowStock.forEach { p ->
                    appendLine("- ${p.nameFr} / ${p.nameAr} (SKU ${p.sku}): stock=${FormatUtils.formatQty(p.currentStock)} ${p.saleUnit}, min=${FormatUtils.formatQty(p.minimumStock)}, cost=${FormatUtils.formatDh(p.purchasePriceDh)}")
                }
            } else {
                appendLine("Low Stock Products: none")
            }

            if (topDebtors.isNotEmpty()) {
                appendLine("Top Unpaid Customers:")
                topDebtors.forEach { (name, due) ->
                    appendLine("- $name: due ${FormatUtils.formatDh(due)}")
                }
            } else {
                appendLine("Top Unpaid Customers: none")
            }

            if (topProducts.isNotEmpty()) {
                appendLine("Top Selling Products:")
                topProducts.forEach { tp ->
                    appendLine("- ${tp.nameFr} / ${tp.nameAr}: qty=${FormatUtils.formatQty(tp.totalQty)}, revenue=${FormatUtils.formatDh(tp.totalDh)}")
                }
            }

            if (recentExpenses.isNotEmpty()) {
                appendLine("Recent Expenses:")
                recentExpenses.forEach { e ->
                    appendLine("- ${e.expenseDate} ${e.category}: ${FormatUtils.formatDh(e.amountDh)} (${e.description.orEmpty()})")
                }
            }

            if (uiState.legacyCostFallbackItemsCount > 0) {
                appendLine("Note: ${uiState.legacyCostFallbackItemsCount} legacy invoice item(s) used fallback purchase price for COGS.")
            }
        }
    }
}

class AiAssistantViewModel(
    private val aiRepository: AllouAiRepository = AllouAiRepository()
) : ViewModel() {

    private val _state = MutableStateFlow(AiAssistantScreenState())
    val state: StateFlow<AiAssistantScreenState> = _state.asStateFlow()

    private var nextMessageId = 1L
    private val conversationHistory = mutableListOf<Content>()

    fun generateExecutiveInsight(uiState: AllouUiState) {
        if (_state.value.insightState is AiInsightUiState.Loading) return
        val snapshot = BusinessSnapshotBuilder.build(uiState)
        val lang = uiState.language

        viewModelScope.launch {
            _state.update { it.copy(insightState = AiInsightUiState.Loading) }
            try {
                val report = aiRepository.generateExecutiveInsight(snapshot, lang)
                _state.update { it.copy(insightState = AiInsightUiState.Success(report)) }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Executive insight timed out after fallback", e)
                val msg = if (lang == AppLang.AR) {
                    "انتهت مهلة التحليل. يرجى المحاولة مرة أخرى."
                } else {
                    "Délai d'analyse dépassé. Veuillez réessayer."
                }
                _state.update { it.copy(insightState = AiInsightUiState.Error(msg)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Executive insight generation failed", e)
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (lang == AppLang.AR) "تعذر إنشاء التحليل الذكي." else "Échec de la génération de l'analyse."
                _state.update { it.copy(insightState = AiInsightUiState.Error(msg)) }
            }
        }
    }

    fun sendMessage(question: String, uiState: AllouUiState) {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return
        if (_state.value.chatState is AiChatUiState.Loading || _state.value.chatState is AiChatUiState.Streaming) return

        val snapshot = BusinessSnapshotBuilder.build(uiState)
        val lang = uiState.language
        val userMsg = AiChatMessage(id = nextMessageId++, isUser = true, text = trimmed)

        _state.update {
            it.copy(
                messages = it.messages + userMsg,
                chatState = AiChatUiState.Loading
            )
        }

        viewModelScope.launch {
            try {
                val fullReply = aiRepository.streamBusinessChatReply(
                    history = conversationHistory.toList(),
                    userQuestion = trimmed,
                    businessSnapshot = snapshot,
                    lang = lang,
                    onPartialText = { partial ->
                        _state.update { it.copy(chatState = AiChatUiState.Streaming(partial)) }
                    }
                )

                if (fullReply.isNotBlank()) {
                    conversationHistory.add(content("user") { text(trimmed) })
                    conversationHistory.add(content("model") { text(fullReply) })
                    val assistantMsg = AiChatMessage(id = nextMessageId++, isUser = false, text = fullReply)
                    _state.update {
                        it.copy(
                            messages = it.messages + assistantMsg,
                            chatState = AiChatUiState.Idle
                        )
                    }
                } else {
                    val emptyMsg = if (lang == AppLang.AR) {
                        "لم يُرجع المساعد أي رد. حاول إعادة صياغة السؤال."
                    } else {
                        "L'assistant n'a renvoyé aucune réponse. Réessayez."
                    }
                    _state.update { it.copy(chatState = AiChatUiState.Error(emptyMsg)) }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat streaming timed out after fallback", e)
                val msg = if (lang == AppLang.AR) {
                    "انتهت مهلة الاتصال بـ Gemini. يرجى المحاولة مجدداً."
                } else {
                    "Délai d'attente dépassé avec Gemini. Veuillez réessayer."
                }
                _state.update { it.copy(chatState = AiChatUiState.Error(msg)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat streaming failed", e)
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (lang == AppLang.AR) "فشل الاتصال بـ Gemini AI." else "Échec de la requête Gemini AI."
                _state.update { it.copy(chatState = AiChatUiState.Error(msg)) }
            }
        }
    }

    fun clearChat() {
        conversationHistory.clear()
        _state.update {
            it.copy(
                messages = emptyList(),
                chatState = AiChatUiState.Idle
            )
        }
    }

    fun dismissError() {
        _state.update {
            it.copy(
                chatState = if (it.chatState is AiChatUiState.Error) AiChatUiState.Idle else it.chatState,
                insightState = if (it.insightState is AiInsightUiState.Error) AiInsightUiState.Idle else it.insightState
            )
        }
    }
}
