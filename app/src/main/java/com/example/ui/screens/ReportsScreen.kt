package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.AllouUiState
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.util.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class ReportPeriod { DAILY, WEEKLY, MONTHLY, ANNUAL }

@Composable
fun ReportsScreen(
    uiState: AllouUiState,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current

    var period by remember { mutableStateOf(ReportPeriod.MONTHLY) }

    val datePrefix = remember(period) {
        val now = Date()
        when (period) {
            ReportPeriod.DAILY -> SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
            ReportPeriod.WEEKLY -> {
                val cal = Calendar.getInstance()
                cal.add(Calendar.DAY_OF_YEAR, -6)
                SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            }
            ReportPeriod.MONTHLY -> SimpleDateFormat("yyyy-MM", Locale.US).format(now)
            ReportPeriod.ANNUAL -> SimpleDateFormat("yyyy", Locale.US).format(now)
        }
    }

    val periodInvoices = remember(uiState.confirmedInvoices, period, datePrefix) {
        uiState.confirmedInvoices.filter { inv ->
            when (period) {
                ReportPeriod.WEEKLY -> inv.invoiceDate.take(10) >= datePrefix
                else -> inv.invoiceDate.startsWith(datePrefix)
            }
        }
    }

    val periodExpenses = remember(uiState.expenses, period, datePrefix) {
        uiState.expenses.filter { exp ->
            when (period) {
                ReportPeriod.WEEKLY -> exp.expenseDate.take(10) >= datePrefix
                else -> exp.expenseDate.startsWith(datePrefix)
            }
        }
    }

    val periodInvoiceIds = remember(periodInvoices) { periodInvoices.map { it.id }.toSet() }
    val periodSalesDh = periodInvoices.sumOf { it.totalDh }
    val periodExpDh = periodExpenses.sumOf { it.amountDh }
    val periodCogsDh = uiState.invoiceItems
        .filter { periodInvoiceIds.contains(it.invoiceId) }
        .sumOf { (uiState.productsMap[it.productId]?.purchasePriceDh ?: 0.0) * it.quantity }
    val periodNetProfitDh = periodSalesDh - periodCogsDh - periodExpDh

    // Product sales ranking
    val productPerformance = remember(uiState.products, uiState.invoiceItems, periodInvoiceIds) {
        uiState.products.map { prod ->
            val items = uiState.invoiceItems.filter { periodInvoiceIds.contains(it.invoiceId) && it.productId == prod.id }
            Triple(prod, items.sumOf { it.quantity }, items.sumOf { it.lineTotalDh })
        }.sortedByDescending { it.third }
    }

    // Customer ranking
    val customerPerformance = remember(uiState.customers, periodInvoices) {
        uiState.customers.map { cust ->
            val invs = periodInvoices.filter { it.customerId == cust.id }
            Triple(cust, invs.size, invs.sumOf { it.totalDh })
        }.filter { it.second > 0 }.sortedByDescending { it.third }
    }

    val periodLabel = when (period) {
        ReportPeriod.DAILY -> tr("يومي", "Jour")
        ReportPeriod.WEEKLY -> tr("أسبوعي", "Semaine")
        ReportPeriod.MONTHLY -> tr("شهري", "Mois")
        ReportPeriod.ANNUAL -> tr("سنوي", "Année")
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .testTag("reports_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Period Selector
        item {
            CleanSegmentedTabs(
                tabs = listOf(
                    tr("يومي", "Jour"),
                    tr("أسبوعي", "Semaine"),
                    tr("شهري", "Mois"),
                    tr("سنوي", "Année")
                ),
                selectedIndex = period.ordinal,
                onSelect = { period = ReportPeriod.entries[it] },
                testTagPrefix = "report_period"
            )
        }

        // Export Actions Card (Real PDF + Excel CSV)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        runCatching {
                            val file = ReportExporter.exportPdfSummaryReport(
                                context = context,
                                title = "Rapport $periodLabel",
                                subtitle = "Période : $datePrefix • Généré depuis SQLite local",
                                kpis = listOf(
                                    "Chiffre d'affaires" to FormatUtils.formatDh(periodSalesDh),
                                    "Bénéfice Net" to FormatUtils.formatDh(periodNetProfitDh),
                                    "Dépenses" to FormatUtils.formatDh(periodExpDh),
                                    "Factures" to "${periodInvoices.size}"
                                ),
                                tableHeaders = listOf("Produit", "Qté", "Ventes DH", "Stock"),
                                tableRows = productPerformance.map { (p, qty, rev) ->
                                    listOf(p.nameFr, FormatUtils.formatQty(qty), FormatUtils.formatDh(rev), FormatUtils.formatQty(p.currentStock))
                                }
                            )
                            InvoicePdfExporter.shareFile(context, file, "application/pdf", "Rapport ALLOU FOOD ($periodLabel)")
                        }.onFailure { onShowMessage(it.localizedMessage ?: "PDF error") }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("report_export_pdf")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("تصدير PDF", "Exporter PDF"), maxLines = 1)
                }

                OutlinedButton(
                    onClick = {
                        runCatching {
                            val file = ReportExporter.exportCsvReport(
                                context = context,
                                reportName = "Ventes_${period.name}",
                                headers = listOf("Facture", "Date", "Client", "Total DH", "Payé DH", "Reste DH", "Paiement", "Statut"),
                                rows = periodInvoices.map { inv ->
                                    listOf(
                                        inv.invoiceNumber,
                                        inv.invoiceDate,
                                        uiState.customersMap[inv.customerId]?.name ?: "Client comptoir",
                                        String.format(Locale.US, "%.2f", inv.totalDh),
                                        String.format(Locale.US, "%.2f", inv.paidDh),
                                        String.format(Locale.US, "%.2f", (inv.totalDh - inv.paidDh).coerceAtLeast(0.0)),
                                        inv.paymentMethod ?: "cash",
                                        inv.status
                                    )
                                }
                            )
                            InvoicePdfExporter.shareFile(context, file, "text/csv", "Rapport CSV ALLOU FOOD")
                        }.onFailure { onShowMessage(it.localizedMessage ?: "CSV error") }
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.primary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.primary),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("report_export_csv")
                ) {
                    Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("Excel / CSV", "Excel / CSV"), maxLines = 1)
                }
            }
        }

        // KPI Summary Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ErpKpiMetricCard(
                        label = tr("مبيعات الفترة", "Ventes ($periodLabel)"),
                        value = FormatUtils.formatDh(periodSalesDh),
                        subtext = tr("${periodInvoices.size} فاتورة", "${periodInvoices.size} factures"),
                        modifier = Modifier.weight(1f)
                    )
                    ErpKpiMetricCard(
                        label = tr("صافي الربح", "Bénéfice Net"),
                        value = FormatUtils.formatDh(periodNetProfitDh),
                        highlighted = true,
                        accentColor = if (periodNetProfitDh >= 0) palette.primary else AlertRed,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ErpKpiMetricCard(
                        label = tr("المصاريف", "Dépenses"),
                        value = FormatUtils.formatDh(periodExpDh),
                        accentColor = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    ErpKpiMetricCard(
                        label = tr("قيمة المخزون الحالي", "Valeur stock"),
                        value = FormatUtils.formatDh(uiState.inventoryValueDh),
                        accentColor = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Best-Selling & Low-Performing Products Report
        item { ErpSectionHeader(title = tr("أداء المنتجات (الأكثر / الأقل مبيعاً)", "Performance des produits")) }
        item {
            ErpCard(contentPadding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    productPerformance.forEachIndexed { idx, (prod, qty, revenue) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Text(
                                    "${idx + 1}.",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                    color = if (qty > 0) palette.primary else TextMuted,
                                    modifier = Modifier.width(22.dp)
                                )
                                Column {
                                    Text(
                                        if (lang == AppLang.FR) prod.nameFr else prod.nameAr,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        tr(
                                            "مباع: ${FormatUtils.formatQty(qty)} • متبقي: ${FormatUtils.formatQty(prod.currentStock)}",
                                            "Vendu : ${FormatUtils.formatQty(qty)} • Stock : ${FormatUtils.formatQty(prod.currentStock)}"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    FormatUtils.formatDh(revenue),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = if (revenue > 0) palette.primary else TextMuted
                                )
                            }
                        }
                        if (idx < productPerformance.lastIndex) {
                            HorizontalDivider(color = BorderHairline, thickness = 0.6.dp)
                        }
                    }
                }
            }
        }

        // Customer Purchase Report
        item { ErpSectionHeader(title = tr("تقرير مشتريات الزبناء", "Rapport clients")) }
        item {
            if (customerPerformance.isEmpty()) {
                ErpCard {
                    Text(
                        tr("لا توجد مشتريات مسجلة في هذه الفترة.", "Aucun achat enregistré sur cette période."),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            } else {
                ErpCard(contentPadding = 12.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        customerPerformance.forEachIndexed { idx, (cust, count, total) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cust.name, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                                    Text(tr("$count فاتورة", "$count facture(s)"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        FormatUtils.formatDh(total),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                        color = palette.primary
                                    )
                                }
                            }
                            if (idx < customerPerformance.lastIndex) {
                                HorizontalDivider(color = BorderHairline, thickness = 0.6.dp)
                            }
                        }
                    }
                }
            }
        }

        // Quick Inventory CSV Export
        item {
            OutlinedButton(
                onClick = {
                    runCatching {
                        val file = ReportExporter.exportCsvReport(
                            context = context,
                            reportName = "Inventaire",
                            headers = listOf("SKU", "Produit FR", "Produit AR", "Stock", "Stock Min", "Prix Achat DH", "Prix Gros DH", "Prix Détail DH"),
                            rows = uiState.products.map { p ->
                                listOf(
                                    p.sku, p.nameFr, p.nameAr,
                                    FormatUtils.formatQty(p.currentStock),
                                    FormatUtils.formatQty(p.minimumStock),
                                    String.format(Locale.US, "%.2f", p.purchasePriceDh),
                                    String.format(Locale.US, "%.2f", p.wholesalePriceDh),
                                    String.format(Locale.US, "%.2f", p.retailPriceDh)
                                )
                            }
                        )
                        InvoicePdfExporter.shareFile(context, file, "text/csv", "Inventaire ALLOU FOOD")
                    }.onFailure { onShowMessage(it.localizedMessage ?: "CSV error") }
                },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, BorderStrong),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("تصدير جرد المخزون الكامل (CSV / Excel)", "Exporter l'inventaire complet (CSV)"), color = TextPrimary)
            }
        }
    }
}
