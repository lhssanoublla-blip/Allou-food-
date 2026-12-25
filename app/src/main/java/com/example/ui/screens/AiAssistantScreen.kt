package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.AiInsightReport
import com.example.ui.*
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpStatusBadge
import com.example.ui.theme.*
import com.example.ui.util.AppLang
import com.example.ui.util.FormatUtils
import com.example.ui.util.tr

@Composable
fun AiAssistantScreen(
    uiState: AllouUiState,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    aiViewModel: AiAssistantViewModel = viewModel()
) {
    val palette = LocalBrandPalette.current
    val context = LocalContext.current
    val aiState by aiViewModel.state.collectAsStateWithLifecycle()
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val isBusy = aiState.chatState is AiChatUiState.Loading || aiState.chatState is AiChatUiState.Streaming

    LaunchedEffect(aiState.messages.size, aiState.chatState) {
        val lastIdx = listState.layoutInfo.totalItemsCount - 1
        if (lastIdx > 0 && (aiState.messages.isNotEmpty() || aiState.chatState is AiChatUiState.Streaming)) {
            listState.animateScrollToItem(lastIdx)
        }
    }

    val quickPrompts = remember(uiState.language) {
        if (uiState.language == AppLang.AR) {
            listOf(
                "ما هي المنتجات التي يجب إعادة تزويدها أولاً؟",
                "لخّص المبيعات وصافي الربح الحقيقي",
                "من هم الزبناء الأعلى مديونية وكيف أتابعهم؟",
                "اكتب رسالة تذكير لطيفة بأداء الفواتير غير المؤداة"
            )
        } else {
            listOf(
                "Quels produits réapprovisionner en priorité ?",
                "Résume mes ventes et mon bénéfice net réel",
                "Quels clients ont les plus grosses créances ?",
                "Rédige un message poli de relance client"
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .testTag("ai_assistant_screen")
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Compact live context indicator + executive analysis trigger
            item {
                ExecutiveInsightCard(
                    uiState = uiState,
                    insightState = aiState.insightState,
                    onGenerate = { aiViewModel.generateExecutiveInsight(uiState) },
                    onDismissError = { aiViewModel.dismissError() }
                )
            }

            // Quick prompts strip
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("أسئلة سريعة", "Questions rapides"),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextSecondary
                        )
                        if (aiState.messages.isNotEmpty()) {
                            TextButton(
                                onClick = { aiViewModel.clearChat() },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("ai_clear_chat_button")
                            ) {
                                Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("مسح المحادثة", "Effacer"))
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickPrompts) { prompt ->
                            SuggestionChip(
                                onClick = { aiViewModel.sendMessage(prompt, uiState) },
                                enabled = !isBusy,
                                label = {
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                },
                                icon = {
                                    Icon(
                                        Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = palette.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = SurfaceWhite,
                                    labelColor = TextPrimary
                                ),
                                border = BorderStroke(1.dp, BorderHairline),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // Empty state helper
            if (aiState.messages.isEmpty() && aiState.chatState is AiChatUiState.Idle) {
                item {
                    ErpCard(contentPadding = 18.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(palette.soft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                text = tr("اسأل Gemini حول نشاط ALLOU FOOD", "Interrogez Gemini sur ALLOU FOOD"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = TextPrimary
                            )
                            Text(
                                text = tr(
                                    "تُحلَّل الأسئلة مباشرةً انطلاقاً من أرقامك الحقيقية في قاعدة البيانات المحلية (المبيعات، الأرباح، المخزون، والديون).",
                                    "Les réponses s'appuient directement sur vos données locales réelles (ventes, bénéfices, stock et créances)."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // Chat transcript
            items(aiState.messages, key = { it.id }) { message ->
                ChatBubble(
                    isUser = message.isUser,
                    text = message.text,
                    onCopy = {
                        copyText(context, message.text)
                        onShowMessage(if (uiState.language == AppLang.AR) "تم نسخ الرد" else "Réponse copiée")
                    },
                    onShare = { shareText(context, message.text) }
                )
            }

            // Live loading / streaming / error bubble
            when (val chatState = aiState.chatState) {
                is AiChatUiState.Loading -> item(key = "chat_loading") {
                    Surface(
                        color = SurfaceWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.testTag("ai_chat_loading")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = palette.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = tr("جاري تحليل البيانات…", "Analyse en cours…"),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                is AiChatUiState.Streaming -> item(key = "chat_streaming") {
                    ChatBubble(
                        isUser = false,
                        text = chatState.partialText,
                        isStreaming = true,
                        onCopy = {},
                        onShare = {}
                    )
                }

                is AiChatUiState.Error -> item(key = "chat_error") {
                    AiErrorBanner(
                        message = chatState.message,
                        onDismiss = { aiViewModel.dismissError() }
                    )
                }

                is AiChatUiState.Idle -> Unit
            }
        }

        // Bottom composer bar
        Surface(
            color = SurfaceWhite,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column {
                HorizontalDivider(color = BorderHairline, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                tr("اكتب سؤالك هنا…", "Posez votre question…"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (!isBusy && inputText.isNotBlank()) {
                                    aiViewModel.sendMessage(inputText, uiState)
                                    inputText = ""
                                }
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_prompt_input")
                    )

                    FilledIconButton(
                        onClick = {
                            aiViewModel.sendMessage(inputText, uiState)
                            inputText = ""
                        },
                        enabled = !isBusy && inputText.isNotBlank(),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = palette.primary,
                            contentColor = Color.White,
                            disabledContainerColor = SurfaceMuted,
                            disabledContentColor = TextMuted
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = tr("إرسال", "Envoyer"),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExecutiveInsightCard(
    uiState: AllouUiState,
    insightState: AiInsightUiState,
    onGenerate: () -> Unit,
    onDismissError: () -> Unit
) {
    val palette = LocalBrandPalette.current
    ErpCard(contentPadding = 16.dp, modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.soft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = tr("التقرير الذكي الفوري", "Analyse exécutive IA"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = TextPrimary
                        )
                        Text(
                            text = tr(
                                "${uiState.totalInvoicesCount} فاتورة • ${uiState.lowStockProducts.size} نقص • ${FormatUtils.formatDh(uiState.totalReceivablesDh)} مستحقات",
                                "${uiState.totalInvoicesCount} fact. • ${uiState.lowStockProducts.size} bas • ${FormatUtils.formatDh(uiState.totalReceivablesDh)} dû"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                Button(
                    onClick = onGenerate,
                    enabled = insightState !is AiInsightUiState.Loading,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_generate_insight_button")
                ) {
                    if (insightState is AiInsightUiState.Loading) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = tr("تحليل الآن", "Analyser"),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            when (insightState) {
                is AiInsightUiState.Idle -> {
                    Text(
                        text = tr(
                            "اضغط «تحليل الآن» للحصول على تقييم شامل للمبيعات والأرباح الحقيقية وأولويات إعادة التزويد والديون.",
                            "Appuyez sur « Analyser » pour un diagnostic des ventes, marges réelles, réapprovisionnements et créances."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                is AiInsightUiState.Loading -> {
                    LinearProgressIndicator(
                        color = palette.primary,
                        trackColor = palette.soft,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                    )
                }

                is AiInsightUiState.Error -> {
                    AiErrorBanner(message = insightState.message, onDismiss = onDismissError)
                }

                is AiInsightUiState.Success -> {
                    InsightReportBody(report = insightState.report)
                }
            }
        }
    }
}

@Composable
private fun InsightReportBody(report: AiInsightReport) {
    val palette = LocalBrandPalette.current
    val (badgeText, badgeBg, badgeFg) = when (report.healthLevel) {
        "critical" -> Triple(tr("حرج", "Critique"), AlertRedSoft, AlertRed)
        "warning" -> Triple(tr("يتطلب متابعة", "Attention"), AmberSoftBg, AmberTextDark)
        else -> Triple(tr("جيد", "Sain"), palette.soft, palette.primary)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("ai_insight_report")) {
        HorizontalDivider(color = BorderHairline, thickness = 1.dp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ErpStatusBadge(text = badgeText, containerColor = badgeBg, contentColor = badgeFg)
            Text(
                text = tr("مدعوم بـ Gemini AI", "Généré par Gemini AI"),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
        Text(
            text = report.summary,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = TextPrimary
        )
        InsightSection(title = tr("أهم الملاحظات", "Constats clés"), items = report.keyFindings, accent = palette.primary)
        InsightSection(title = tr("أولويات إعادة التزويد", "Priorités réapprovisionnement"), items = report.restockPriorities, accent = AmberTextDark)
        InsightSection(title = tr("متابعة المستحقات", "Suivi des créances"), items = report.debtFollowUps, accent = AlertRed)
        InsightSection(title = tr("الخطوات المقترحة", "Actions recommandées"), items = report.nextActions, accent = palette.primary)
    }
}

@Composable
private fun InsightSection(title: String, items: List<String>, accent: Color) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = accent
        )
        items.forEach { line ->
            Text(
                text = "• $line",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )
        }
    }
}

@Composable
private fun ChatBubble(
    isUser: Boolean,
    text: String,
    isStreaming: Boolean = false,
    onCopy: () -> Unit,
    onShare: () -> Unit
) {
    val palette = LocalBrandPalette.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = if (isUser) palette.primary else SurfaceWhite,
            shape = RoundedCornerShape(14.dp),
            border = if (isUser) null else BorderStroke(1.dp, BorderHairline),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) Color.White else TextPrimary
                )
                if (!isUser && !isStreaming) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Outlined.ContentCopy,
                                contentDescription = tr("نسخ", "Copier"),
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Share,
                                contentDescription = tr("مشاركة", "Partager"),
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiErrorBanner(message: String, onDismiss: () -> Unit) {
    Surface(
        color = AlertRedSoft,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_error_banner")
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = AlertRed, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = AlertRed
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = tr("إغلاق", "Fermer"), tint = AlertRed, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("ALLOU FOOD AI", text))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "ALLOU FOOD AI"))
}
