package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ShowChart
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.InvoiceEntity
import com.example.ui.AllouUiState
import com.example.ui.AppTab
import com.example.ui.MoreSubScreen
import com.example.ui.SalesFilterRange
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.util.AppLang
import com.example.ui.util.FormatUtils
import com.example.ui.util.LocalAppLang
import com.example.ui.util.tr
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DashboardScreen(
    uiState: AllouUiState,
    onNavigate: (AppTab) -> Unit,
    onOpenSubScreen: (MoreSubScreen) -> Unit,
    onOpenInvoice: (InvoiceEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current
    var chartRange by remember { mutableStateOf(SalesFilterRange.WEEK) }

    val chartPoints = remember(uiState.confirmedInvoices, chartRange, lang) {
        buildSalesSeries(uiState.confirmedInvoices, chartRange, lang)
    }
    val hasSales = uiState.confirmedInvoices.isNotEmpty()
    val rangeTotal = remember(chartPoints) { chartPoints.sumOf { it.value } }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        val isWide = maxWidth >= 600.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Subtle Demo Data Notice ONLY if legacy demo invoices still exist
            if (uiState.demoInvoicesCount > 0) {
                item {
                    ErpCard(
                        backgroundColor = AmberSoftBg,
                        borderColor = AmberBorder,
                        onClick = { onOpenSubScreen(MoreSubScreen.SETTINGS) },
                        contentPadding = 12.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = AmberTextDark, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = tr(
                                        "تم العثور على ${uiState.demoInvoicesCount} فاتورة تجريبية. اضغط لتنظيفها من الإعدادات.",
                                        "${uiState.demoInvoicesCount} facture(s) démo détectée(s). Nettoyer dans Paramètres."
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberTextDark
                                )
                            }
                            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = AmberTextDark)
                        }
                    }
                }
            }

            // Highlighted Net Profit Hero Card (clean soft green tint — inspired by ERP reference)
            item {
                ErpCard(
                    backgroundColor = palette.soft,
                    borderColor = palette.border,
                    contentPadding = 16.dp,
                    onClick = { onOpenSubScreen(MoreSubScreen.EXPENSES) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kpi_net_profit_hero")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("صافي الأرباح الحقيقي", "Bénéfice Net Réel"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = if (!hasSales || uiState.hasCompleteCostData) {
                                        FormatUtils.formatDh(uiState.netProfitDh)
                                    } else {
                                        "—"
                                    },
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontWeight = FontWeight.Black,
                                        fontSize = 27.sp
                                    ),
                                    color = when {
                                        hasSales && !uiState.hasCompleteCostData -> AmberTextDark
                                        uiState.netProfitDh < 0 -> AlertRed
                                        else -> palette.primary
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = when {
                                    !hasSales -> tr("لم تُسجل أي معاملات بعد", "Aucune transaction enregistrée")
                                    !uiState.hasCompleteCostData -> tr(
                                        "بيانات التكلفة غير مكتملة (${uiState.missingCostItemsCount} سطر بدون ثمن شراء)",
                                        "Coûts incomplets (${uiState.missingCostItemsCount} ligne(s) sans prix d'achat)"
                                    )
                                    else -> tr(
                                        "المبيعات − تكلفة السلع − المصاريف (${FormatUtils.formatDh(uiState.totalExpensesDh)})",
                                        "Ventes − Coût produits − Dépenses (${FormatUtils.formatDh(uiState.totalExpensesDh)})"
                                    )
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasSales && !uiState.hasCompleteCostData) AmberTextDark else palette.primary.copy(alpha = 0.8f)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceWhite),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (hasSales && !uiState.hasCompleteCostData) Icons.Outlined.Info else Icons.AutoMirrored.Filled.TrendingUp,
                                contentDescription = null,
                                tint = if (hasSales && !uiState.hasCompleteCostData) AmberTextDark else palette.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Quick ERP Actions Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionButton(
                        label = tr("بيع جديد", "Vente POS"),
                        icon = Icons.Outlined.PointOfSale,
                        primary = true,
                        onClick = { onNavigate(AppTab.SALES) },
                        modifier = Modifier.weight(1f).testTag("dash_action_pos")
                    )
                    QuickActionButton(
                        label = tr("إضافة منتج", "Produit"),
                        icon = Icons.Outlined.AddBox,
                        primary = false,
                        onClick = { onNavigate(AppTab.PRODUCTS) },
                        modifier = Modifier.weight(1f).testTag("dash_action_products")
                    )
                    QuickActionButton(
                        label = tr("حركة مخزون", "Stock"),
                        icon = Icons.Outlined.Inventory2,
                        primary = false,
                        onClick = { onNavigate(AppTab.INVENTORY) },
                        modifier = Modifier.weight(1f).testTag("dash_action_stock")
                    )
                }
            }

            // Clean White 2-Column (or 3-Column Tablet) Real Business Statistics Grid
            item {
                val stats = listOf(
                    StatSpec(tr("مبيعات اليوم", "Ventes du jour"), FormatUtils.formatDh(uiState.todaySalesDh), null, Icons.Outlined.Today, palette.primary, true) { onOpenSubScreen(MoreSubScreen.INVOICES) },
                    StatSpec(tr("مبيعات الشهر", "Ventes du mois"), FormatUtils.formatDh(uiState.monthlySalesDh), null, Icons.Outlined.CalendarMonth, TextPrimary, true) { onOpenSubScreen(MoreSubScreen.REPORTS) },
                    StatSpec(tr("الديون والمستحقات", "Créances clients"), FormatUtils.formatDh(uiState.totalReceivablesDh), tr("${uiState.customers.size} زبون", "${uiState.customers.size} client(s)"), Icons.Outlined.AccountBalance, if (uiState.totalReceivablesDh > 0.01) AlertRed else palette.primary, true) { onOpenSubScreen(MoreSubScreen.CUSTOMERS) },
                    StatSpec(tr("عدد الفواتير", "Nb. Factures"), uiState.totalInvoicesCount.toString(), tr("المجموع: ${FormatUtils.formatWhole(uiState.totalSalesDh)} DH", "Total : ${FormatUtils.formatWhole(uiState.totalSalesDh)} DH"), Icons.AutoMirrored.Outlined.ReceiptLong, TextPrimary, true) { onOpenSubScreen(MoreSubScreen.INVOICES) },
                    StatSpec(tr("إجمالي المبيعات", "Total des ventes"), FormatUtils.formatDh(uiState.totalSalesDh), null, Icons.Outlined.Payments, palette.primary, true) { onOpenSubScreen(MoreSubScreen.INVOICES) },
                    StatSpec(tr("عدد المنتجات", "Produits"), uiState.products.size.toString(), tr("${uiState.categories.size} فئات", "${uiState.categories.size} catégories"), Icons.Outlined.Category, TextPrimary, true) { onNavigate(AppTab.PRODUCTS) },
                    StatSpec(tr("منتجات منخفضة المخزون", "Stock faible"), uiState.lowStockProducts.size.toString(), if (uiState.lowStockProducts.isNotEmpty()) tr("تحتاج تزويداً", "À réapprovisionner") else tr("المخزون مستقر", "Stock normal"), Icons.Outlined.WarningAmber, if (uiState.lowStockProducts.isNotEmpty()) AlertRed else palette.primary, true) { onNavigate(AppTab.INVENTORY) },
                    StatSpec(tr("قيمة المخزون المتاح", "Valeur du stock"), FormatUtils.formatDh(uiState.inventoryValueDh), if (uiState.productsMissingCostCount > 0) tr("${uiState.productsMissingCostCount} بدون ثمن شراء", "${uiState.productsMissingCostCount} sans coût d'achat") else tr("بتكلفة الشراء", "Au prix d'achat"), Icons.Outlined.AccountBalanceWallet, TextPrimary, true) { onNavigate(AppTab.INVENTORY) }
                )

                val cols = if (isWide) 4 else 2
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    stats.chunked(cols).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { s ->
                                ErpKpiMetricCard(
                                    label = s.label,
                                    value = s.value,
                                    subtext = s.subtext,
                                    icon = s.icon,
                                    accentColor = s.accentColor,
                                    isLtrValue = s.isLtr,
                                    onClick = s.onClick,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(cols - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Sales Analytics Chart Card with Filter Chips
            item {
                ErpCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("تحليلات المبيعات", "Évolution des ventes"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = TextPrimary
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = FormatUtils.formatDh(rangeTotal),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                    color = palette.primary
                                )
                            }
                        }
                        TextButton(onClick = { onOpenSubScreen(MoreSubScreen.REPORTS) }) {
                            Text(tr("التقارير", "Rapports"), color = palette.primary)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val filters = listOf(
                            SalesFilterRange.TODAY to tr("اليوم", "Aujourd'hui"),
                            SalesFilterRange.WEEK to tr("هذا الأسبوع", "Semaine"),
                            SalesFilterRange.MONTH to tr("هذا الشهر", "Mois"),
                            SalesFilterRange.YEAR to tr("هذه السنة", "Année")
                        )
                        filters.forEach { (range, label) ->
                            val selected = chartRange == range
                            FilterChip(
                                selected = selected,
                                onClick = { chartRange = range },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.soft,
                                    selectedLabelColor = palette.primary,
                                    containerColor = SurfaceMuted,
                                    labelColor = TextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = BorderHairline,
                                    selectedBorderColor = palette.primary
                                ),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (!hasSales || rangeTotal <= 0.0) {
                        ErpEmptyState(
                            icon = Icons.AutoMirrored.Outlined.ShowChart,
                            title = tr("0.00 DH — لا توجد مبيعات في هذه الفترة", "0.00 DH — Aucune vente sur cette période"),
                            subtitle = tr(
                                "ابدأ بتسجيل أول عملية بيع حقيقية من تبويب المبيعات لعرض الرسم البياني.",
                                "Enregistrez votre première vente depuis l'onglet Ventes pour afficher la courbe."
                            ),
                            actionLabel = tr("تسجيل بيع", "Nouvelle vente"),
                            onAction = { onNavigate(AppTab.SALES) }
                        )
                    } else {
                        ErpLineChart(points = chartPoints)
                    }
                }
            }

            // Recent Activity Section (Real DB entries)
            item {
                ErpSectionHeader(
                    title = tr("آخر النشاطات والتنبيهات", "Activité récente & alertes"),
                    actionText = tr("كل الفواتير", "Factures"),
                    onActionClick = { onOpenSubScreen(MoreSubScreen.INVOICES) }
                )
            }

            item {
                ErpCard(modifier = Modifier.fillMaxWidth(), contentPadding = 0.dp) {
                    val hasAnyActivity = uiState.confirmedInvoices.isNotEmpty() ||
                        uiState.stockMovements.isNotEmpty() ||
                        uiState.lowStockProducts.isNotEmpty()

                    if (!hasAnyActivity) {
                        ErpEmptyState(
                            icon = Icons.Outlined.History,
                            title = tr("لا توجد حركات مسجلة بعد", "Aucune activité enregistrée"),
                            subtitle = tr(
                                "ستظهر هنا آخر المبيعات، الفواتير، حركات المخزون، والتنبيهات بمجرد بدء العمل.",
                                "Les ventes, factures et mouvements de stock apparaîtront ici."
                            )
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Low-stock product alerts first (real alerts)
                            uiState.lowStockProducts.take(3).forEachIndexed { idx, prod ->
                                ActivityRowItem(
                                    icon = Icons.Outlined.WarningAmber,
                                    iconTint = AmberTextDark,
                                    iconBg = AmberSoftBg,
                                    title = tr(
                                        "مخزون منخفض: ${prod.nameAr}",
                                        "Stock bas : ${prod.nameFr}"
                                    ),
                                    subtitle = tr(
                                        "المتوفر: ${FormatUtils.formatQty(prod.currentStock)} / الحد الأدنى: ${FormatUtils.formatQty(prod.minimumStock)}",
                                        "Dispo : ${FormatUtils.formatQty(prod.currentStock)} / Min : ${FormatUtils.formatQty(prod.minimumStock)}"
                                    ),
                                    trailing = tr("تزويد", "Ajuster"),
                                    trailingColor = AmberTextDark,
                                    onClick = { onNavigate(AppTab.INVENTORY) }
                                )
                                HorizontalDivider(color = BorderHairline, thickness = 0.8.dp)
                            }

                            // Latest invoices
                            uiState.invoices.take(4).forEach { inv ->
                                val cust = uiState.customersMap[inv.customerId]?.name ?: tr("زبون مباشر", "Client comptoir")
                                val cancelled = inv.status == "cancelled"
                                val invHasCost = uiState.invoiceHasCompleteCostData(inv.id)
                                val invProfit = uiState.invoiceProfitDh(inv)
                                val sign = if (invProfit > 0.005) "+" else ""
                                val profitNote = when {
                                    cancelled -> tr(" • ملغاة", " • Annulée")
                                    !invHasCost -> tr(" • بدون تكلفة", " • Coût manquant")
                                    else -> tr(
                                        " • الربح: $sign${FormatUtils.formatDh(invProfit)}",
                                        " • Bén: $sign${FormatUtils.formatDh(invProfit)}"
                                    )
                                }
                                ActivityRowItem(
                                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                                    iconTint = if (cancelled) AlertRed else palette.primary,
                                    iconBg = if (cancelled) AlertRedSoft else palette.soft,
                                    title = "${inv.invoiceNumber} — $cust",
                                    subtitle = inv.invoiceDate + profitNote,
                                    trailing = FormatUtils.formatDh(inv.totalDh),
                                    trailingColor = if (cancelled) AlertRed else TextPrimary,
                                    onClick = { onOpenInvoice(inv) }
                                )
                                HorizontalDivider(color = BorderHairline, thickness = 0.8.dp)
                            }

                            // Latest stock movements
                            uiState.stockMovements.take(3).forEachIndexed { idx, mov ->
                                val itemName = if (mov.itemType == "product") {
                                    uiState.productsMap[mov.productId]?.let { if (lang == AppLang.FR) it.nameFr else it.nameAr } ?: "Product"
                                } else {
                                    uiState.rawMaterialsMap[mov.rawMaterialId]?.let { if (lang == AppLang.FR) (it.nameFr ?: it.nameAr) else it.nameAr } ?: "Material"
                                }
                                ActivityRowItem(
                                    icon = Icons.Outlined.SwapVert,
                                    iconTint = InfoBlue,
                                    iconBg = InfoBlueSoft,
                                    title = "${mov.movementType.uppercase(Locale.US)} — $itemName",
                                    subtitle = "${mov.movementDate} • ${mov.reason ?: mov.notes ?: ""}",
                                    trailing = "${FormatUtils.formatQty(mov.quantity)} ${mov.unit}",
                                    trailingColor = TextPrimary,
                                    onClick = { onNavigate(AppTab.INVENTORY) }
                                )
                                if (idx < minOf(2, uiState.stockMovements.lastIndex)) {
                                    HorizontalDivider(color = BorderHairline, thickness = 0.8.dp)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
}

private data class StatSpec(
    val label: String,
    val value: String,
    val subtext: String?,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val accentColor: Color,
    val isLtr: Boolean,
    val onClick: () -> Unit
)

@Composable
private fun QuickActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (primary) palette.primary else SurfaceWhite,
        border = if (primary) null else BorderStroke(1.dp, BorderHairline),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (primary) Color.White else palette.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (primary) Color.White else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ActivityRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    trailing: String,
    trailingColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = trailingColor,
                maxLines = 1
            )
        }
    }
}

private fun buildSalesSeries(
    invoices: List<InvoiceEntity>,
    range: SalesFilterRange,
    lang: AppLang
): List<ChartSeriesPoint> {
    val cal = Calendar.getInstance()
    val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val shortDay = SimpleDateFormat("EEE", if (lang == AppLang.FR) Locale.FRENCH else Locale.forLanguageTag("ar"))
    val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
    val shortMonth = SimpleDateFormat("MMM", if (lang == AppLang.FR) Locale.FRENCH else Locale.forLanguageTag("ar"))

    val arabicDays = mapOf(
        Calendar.SUNDAY to "أحد",
        Calendar.MONDAY to "إثن",
        Calendar.TUESDAY to "ثلا",
        Calendar.WEDNESDAY to "أرب",
        Calendar.THURSDAY to "خمي",
        Calendar.FRIDAY to "جمع",
        Calendar.SATURDAY to "سبت"
    )
    val arabicMonths = listOf(
        "ينا", "فبر", "مار", "أبر", "ماي", "يون",
        "يول", "أغس", "سبت", "أكت", "نوف", "ديس"
    )

    return when (range) {
        SalesFilterRange.TODAY -> {
            val today = dayFmt.format(cal.time)
            val buckets = listOf("08h" to 0..10, "12h" to 11..13, "16h" to 14..17, "20h" to 18..23)
            buckets.map { (lbl, hrs) ->
                val sum = invoices.filter { inv ->
                    if (!inv.invoiceDate.startsWith(today)) false
                    else {
                        val hr = inv.invoiceDate.drop(11).take(2).toIntOrNull() ?: 12
                        hr in hrs
                    }
                }.sumOf { it.totalDh }
                ChartSeriesPoint(lbl, sum)
            }
        }
        SalesFilterRange.WEEK -> {
            (6 downTo 0).map { offset ->
                val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
                val key = dayFmt.format(c.time)
                val label = if (lang == AppLang.FR) {
                    shortDay.format(c.time).take(3)
                } else {
                    arabicDays[c.get(Calendar.DAY_OF_WEEK)] ?: ""
                }
                ChartSeriesPoint(label, invoices.filter { it.invoiceDate.startsWith(key) }.sumOf { it.totalDh })
            }
        }
        SalesFilterRange.MONTH -> {
            (3 downTo 0).map { wk ->
                val startC = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -(wk * 7 + 6)) }
                val endC = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -(wk * 7)) }
                val startKey = dayFmt.format(startC.time)
                val endKey = dayFmt.format(endC.time)
                val sum = invoices.filter {
                    val d = it.invoiceDate.take(10)
                    d >= startKey && d <= endKey
                }.sumOf { it.totalDh }
                ChartSeriesPoint(if (lang == AppLang.FR) "S${4 - wk}" else "أ${4 - wk}", sum)
            }
        }
        SalesFilterRange.YEAR -> {
            (5 downTo 0).map { mOffset ->
                val c = Calendar.getInstance().apply { add(Calendar.MONTH, -mOffset) }
                val key = monthFmt.format(c.time)
                val label = if (lang == AppLang.FR) {
                    shortMonth.format(c.time).take(3)
                } else {
                    arabicMonths.getOrElse(c.get(Calendar.MONTH)) { "" }
                }
                ChartSeriesPoint(label, invoices.filter { it.invoiceDate.startsWith(key) }.sumOf { it.totalDh })
            }
        }
    }
}
