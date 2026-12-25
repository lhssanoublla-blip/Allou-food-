package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.AllouUiState
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.ErpSectionHeader
import com.example.ui.theme.*
import com.example.ui.util.FormatUtils
import com.example.ui.util.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val EXPENSE_CATEGORIES = listOf(
    "transport" to Pair("النقل والتوصيل", "Transport"),
    "production" to Pair("الإنتاج والتصنيع", "Production"),
    "packaging" to Pair("التغليف والتعبئة", "Emballage"),
    "employee" to Pair("الموظفون والأجور", "Employés"),
    "other" to Pair("مصاريف أخرى", "Autres")
)

@Composable
fun ExpensesScreen(
    uiState: AllouUiState,
    onAddExpense: (category: String, amountDh: Double, description: String, date: String) -> Unit,
    onDeleteExpense: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    var showAddDialog by remember { mutableStateOf(false) }

    val byCategory = remember(uiState.expenses) {
        EXPENSE_CATEGORIES.associate { (key, _) ->
            key to uiState.expenses.filter { it.category == key }.sumOf { it.amountDh }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .testTag("expenses_screen")
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Real Profit & Loss Breakdown Card
            item {
                ErpCard(
                    backgroundColor = palette.soft,
                    borderColor = palette.border,
                    contentPadding = 16.dp
                ) {
                    Text(
                        text = tr("حساب الأرباح والخسائر الحقيقي", "Compte de Résultat Réel (P&L)"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = palette.primary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    PnlLine(tr("إجمالي مبيعات المنتجات (صافي الخصومات)", "Ventes produits (net remises)"), FormatUtils.formatDh(uiState.totalProductSalesDh), TextPrimary)
                    PnlLine(tr("تكلفة البضاعة المباعة (COGS)", "Coût des ventes (COGS)"), "-${FormatUtils.formatDh(uiState.totalCogsDh)}", TextSecondary)
                    PnlLine(tr("الربح الإجمالي (الهامش)", "Marge brute"), FormatUtils.formatDh(uiState.grossMarginDh), palette.primary, bold = true)
                    PnlLine(tr("المصاريف التشغيلية", "Charges / Dépenses"), "-${FormatUtils.formatDh(uiState.totalExpensesDh)}", AlertRed)
                    if (uiState.confirmedInvoices.isNotEmpty() && !uiState.hasCompleteCostData) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = tr(
                                "تنبيه: بيانات تكلفة الشراء غير مكتملة (${uiState.missingCostItemsCount} سطر بدون ثمن شراء).",
                                "Attention : coût d'achat manquant pour ${uiState.missingCostItemsCount} ligne(s)."
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AlertRed,
                            modifier = Modifier.testTag("expenses_incomplete_cost_warning")
                        )
                    }
                    HorizontalDivider(color = palette.border, thickness = 1.dp, modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tr("صافي الربح الفعلي", "Bénéfice Net Réel"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                            color = palette.primary
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = if (uiState.confirmedInvoices.isEmpty() || uiState.hasCompleteCostData) {
                                    FormatUtils.formatDh(uiState.netProfitDh)
                                } else {
                                    tr("غير مكتمل", "Incomplet")
                                },
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                                color = when {
                                    uiState.confirmedInvoices.isNotEmpty() && !uiState.hasCompleteCostData -> AlertRed
                                    uiState.netProfitDh >= 0 -> palette.primary
                                    else -> AlertRed
                                }
                            )
                        }
                    }
                }
            }

            // Breakdown by the 5 Expense Categories
            item { ErpSectionHeader(title = tr("المصاريف حسب الفئة", "Dépenses par catégorie")) }
            item {
                ErpCard(contentPadding = 12.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val total = uiState.totalExpensesDh.coerceAtLeast(1.0)
                        EXPENSE_CATEGORIES.forEach { (key, labels) ->
                            val amt = byCategory[key] ?: 0.0
                            val frac = (amt / total).toFloat().coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(tr(labels.first, labels.second), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            FormatUtils.formatDh(amt),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (amt > 0) TextPrimary else TextMuted
                                        )
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { frac },
                                    color = palette.primary,
                                    trackColor = SurfaceMuted,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }
            }

            // Expense List
            item { ErpSectionHeader(title = tr("سجل المصاريف (${uiState.expenses.size})", "Journal des dépenses (${uiState.expenses.size})")) }

            if (uiState.expenses.isEmpty()) {
                item {
                    ErpEmptyState(
                        icon = Icons.Outlined.AccountBalanceWallet,
                        title = tr("لا توجد مصاريف مسجلة", "Aucune dépense enregistrée"),
                        subtitle = tr("سجل مصاريف النقل، الإنتاج، التغليف والموظفين لحساب صافي الربح بدقة.", "Enregistrez vos frais pour calculer le bénéfice net réel."),
                        actionLabel = tr("تسجيل مصروف", "Ajouter une dépense"),
                        onAction = { showAddDialog = true }
                    )
                }
            } else {
                items(uiState.expenses, key = { it.id }) { exp ->
                    val labelPair = EXPENSE_CATEGORIES.firstOrNull { it.first == exp.category }?.second
                        ?: (exp.category to exp.category)
                    ErpCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr(labelPair.first, labelPair.second), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = TextPrimary)
                                if (!exp.description.isNullOrBlank()) {
                                    Text(exp.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        "${exp.expenseDate}${exp.userName?.let { " • $it" }.orEmpty()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        "-${FormatUtils.formatDh(exp.amountDh)}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                                        color = AlertRed
                                    )
                                }
                                IconButton(onClick = { onDeleteExpense(exp.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = tr("حذف", "Supprimer"), tint = TextMuted, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = palette.primary,
            contentColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_expense_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = tr("إضافة مصروف", "Ajouter dépense"))
        }
    }

    if (showAddDialog) {
        var category by remember { mutableStateOf("transport") }
        var amountText by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
        var date by remember { mutableStateOf(today) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = {
                Text(
                    tr("إضافة مصروف جديد", "Nouvelle dépense"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = palette.primary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EXPENSE_CATEGORIES.forEach { (key, labels) ->
                            FilterChip(
                                selected = category == key,
                                onClick = { category = key },
                                label = { Text(tr(labels.first, labels.second), style = MaterialTheme.typography.labelSmall) },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.primary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = FormatUtils.filterDecimalInput(it) },
                        label = { Text(tr("المبلغ (DH) *", "Montant (DH) *")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(tr("الوصف / البيان", "Description")) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text(tr("التاريخ (YYYY-MM-DD)", "Date (YYYY-MM-DD)")) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = FormatUtils.parseDecimal(amountText) ?: 0.0
                        if (amt > 0.0) {
                            onAddExpense(category, amt, description.trim(), date.ifBlank { today })
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    shape = RoundedCornerShape(12.dp)
                ) { Text(tr("حفظ", "Enregistrer")) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(tr("إلغاء", "Annuler"), color = TextSecondary) }
            }
        )
    }
}

@Composable
private fun PnlLine(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal),
            color = if (bold) TextPrimary else TextSecondary
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                value,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (bold) FontWeight.Black else FontWeight.Bold),
                color = color
            )
        }
    }
}
