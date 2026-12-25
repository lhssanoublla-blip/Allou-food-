package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.InvoiceEntity
import com.example.ui.AllouUiState
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.ErpStatusBadge
import com.example.ui.theme.*
import com.example.ui.util.AppLang
import com.example.ui.util.FormatUtils
import com.example.ui.util.InvoicePdfExporter
import com.example.ui.util.LocalAppLang
import com.example.ui.util.tr

private enum class InvoiceFilter { ALL, CONFIRMED, UNPAID, CANCELLED, DEMO }

@Composable
fun InvoicesScreen(
    uiState: AllouUiState,
    onOpenReceipt: (InvoiceEntity) -> Unit,
    onCancelInvoice: (invoiceId: Long, reason: String) -> Unit,
    onDeleteInvoice: (invoiceId: Long) -> Unit,
    onRecordPayment: (invoiceId: Long, amountDh: Double, method: String, reference: String?, notes: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current

    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(InvoiceFilter.ALL) }
    var cancelTarget by remember { mutableStateOf<InvoiceEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<InvoiceEntity?>(null) }
    var paymentTarget by remember { mutableStateOf<InvoiceEntity?>(null) }

    val filteredInvoices = remember(uiState.invoices, uiState.customersMap, searchQuery, filter) {
        uiState.invoices.filter { inv ->
            val custName = uiState.customersMap[inv.customerId]?.name.orEmpty()
            val matchesQuery = searchQuery.isBlank() ||
                inv.invoiceNumber.contains(searchQuery, ignoreCase = true) ||
                custName.contains(searchQuery, ignoreCase = true) ||
                inv.invoiceDate.contains(searchQuery, ignoreCase = true)

            val matchesFilter = when (filter) {
                InvoiceFilter.ALL -> true
                InvoiceFilter.CONFIRMED -> inv.status == "confirmed"
                InvoiceFilter.UNPAID -> inv.status == "confirmed" && (inv.totalDh - inv.paidDh) > 0.01
                InvoiceFilter.CANCELLED -> inv.status == "cancelled"
                InvoiceFilter.DEMO -> inv.isDemo == 1
            }
            matchesQuery && matchesFilter
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .testTag("invoices_screen")
    ) {
        // Search & Filter header
        Surface(
            color = SurfaceWhite,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            tr("بحث برقم الفاتورة أو اسم الزبون...", "Rechercher par N° ou client..."),
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.Search, contentDescription = null, tint = TextSecondary)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = tr("مسح", "Effacer"), tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceMuted,
                        unfocusedContainerColor = SurfaceMuted,
                        focusedBorderColor = palette.primary,
                        unfocusedBorderColor = BorderHairline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoices_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val chips = listOf(
                        InvoiceFilter.ALL to tr("الكل (${uiState.invoices.size})", "Toutes (${uiState.invoices.size})"),
                        InvoiceFilter.CONFIRMED to tr("مؤكدة", "Confirmées"),
                        InvoiceFilter.UNPAID to tr("باقي مستحق", "Impayées"),
                        InvoiceFilter.CANCELLED to tr("ملغاة", "Annulées"),
                        InvoiceFilter.DEMO to tr("تجريبية (${uiState.demoInvoicesCount})", "Démo (${uiState.demoInvoicesCount})")
                    )
                    chips.forEach { (f, label) ->
                        val selected = filter == f
                        FilterChip(
                            selected = selected,
                            onClick = { filter = f },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.primary,
                                selectedLabelColor = Color.White,
                                containerColor = SurfaceMuted,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = BorderHairline,
                                selectedBorderColor = palette.primary
                            ),
                            modifier = Modifier.testTag("invoice_filter_${f.name.lowercase()}")
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = BorderHairline, thickness = 1.dp)

        // Invoices summary strip (Total Sales + Product Profit for filtered confirmed invoices)
        val confirmedFiltered = filteredInvoices.filter { it.status == "confirmed" }
        val filteredSalesTotal = confirmedFiltered.sumOf { it.totalDh }
        val filteredProductSalesTotal = confirmedFiltered.sumOf { uiState.invoiceProductSalesDh(it) }
        val filteredProfitTotal = confirmedFiltered.sumOf { uiState.invoiceProfitDh(it) }
        val filteredHasIncompleteCost = confirmedFiltered.any { !uiState.invoiceHasCompleteCostData(it.id) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr("${filteredInvoices.size} فاتورة", "${filteredInvoices.size} facture(s)"),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = TextSecondary
            )
            Column(horizontalAlignment = Alignment.End) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = FormatUtils.formatDh(filteredSalesTotal),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = TextPrimary
                    )
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    if (confirmedFiltered.isNotEmpty() && filteredHasIncompleteCost) {
                        Text(
                            text = tr("الربح: غير مكتمل", "Bénéfice: incomplet"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = AlertRed,
                            modifier = Modifier.testTag("invoices_total_profit")
                        )
                    } else {
                        val sign = if (filteredProfitTotal > 0.005) "+" else ""
                        val totalMarginPct = if (filteredProductSalesTotal > 0.009) (filteredProfitTotal / filteredProductSalesTotal) * 100.0 else 0.0
                        val pctText = String.format(java.util.Locale.US, "%.1f%%", totalMarginPct)
                        Text(
                            text = tr(
                                "الربح: $sign${FormatUtils.formatDh(filteredProfitTotal)} ($pctText)",
                                "Bénéfice: $sign${FormatUtils.formatDh(filteredProfitTotal)} ($pctText)"
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (filteredProfitTotal >= 0) palette.primary else AlertRed,
                            modifier = Modifier.testTag("invoices_total_profit")
                        )
                    }
                }
            }
        }

        if (filteredInvoices.isEmpty()) {
            ErpEmptyState(
                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                title = tr("لا توجد فواتير مطابقة", "Aucune facture trouvée"),
                subtitle = tr(
                    "أصدر فاتورة جديدة من تبويب المبيعات لتظهر هنا.",
                    "Émettez une facture depuis l'onglet Ventes."
                )
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredInvoices, key = { it.id }) { inv ->
                    val customer = uiState.customersMap[inv.customerId]
                    val remaining = (inv.totalDh - inv.paidDh).coerceAtLeast(0.0)
                    val itemsCount = uiState.invoiceItems.count { it.invoiceId == inv.id }
                    val isCancelled = inv.status == "cancelled"

                    ErpCard(
                        onClick = { onOpenReceipt(inv) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("invoice_card_${inv.invoiceNumber}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = inv.invoiceNumber,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = if (isCancelled) TextMuted else TextPrimary
                                        )
                                    }
                                    if (inv.isDemo == 1) {
                                        ErpStatusBadge(tr("تجريبية", "DÉMO"), AmberSoftBg, AmberTextDark)
                                    }
                                    when {
                                        isCancelled -> ErpStatusBadge(tr("ملغاة", "Annulée"), AlertRedSoft, AlertRed)
                                        remaining > 0.01 && inv.paidDh > 0 -> ErpStatusBadge(tr("جزئي", "Partiel"), AmberSoftBg, AmberTextDark)
                                        remaining > 0.01 -> ErpStatusBadge(tr("غير مدفوع", "Impayé"), AlertRedSoft, AlertRed)
                                        else -> ErpStatusBadge(tr("مدفوع", "Payé"), palette.soft, palette.primary)
                                    }
                                }
                                Text(
                                    text = customer?.name ?: tr("زبون مباشر", "Client comptoir"),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = "${inv.invoiceDate} • $itemsCount art. • ${InvoicePdfExporter.paymentMethodLabel(inv.paymentMethod)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = FormatUtils.formatDh(inv.totalDh),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                        color = if (isCancelled) TextMuted else palette.primary
                                    )
                                }
                                if (remaining > 0.01 && !isCancelled) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = tr("الباقي: ${FormatUtils.formatDh(remaining)}", "Reste: ${FormatUtils.formatDh(remaining)}"),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = AlertRed
                                        )
                                    }
                                }
                            }
                        }

                        val profitSummary = uiState.invoiceProfitSummary(inv)
                        val invoiceCost = profitSummary.totalPurchaseCostDh
                        val invoiceProductSales = profitSummary.totalSalesDh
                        val invoiceProfit = profitSummary.totalProfitDh
                        val hasCompleteCost = profitSummary.hasCompleteCostData
                        val hasLegacyCost = profitSummary.hasLegacyFallback
                        if (!isCancelled) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    !hasCompleteCost -> SurfaceMuted
                                    invoiceProfit >= 0 -> palette.soft
                                    else -> AlertRedSoft
                                },
                                border = BorderStroke(
                                    0.7.dp,
                                    when {
                                        !hasCompleteCost -> BorderStrong
                                        invoiceProfit >= 0 -> palette.primary.copy(alpha = 0.22f)
                                        else -> AlertRed.copy(alpha = 0.25f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("invoice_profit_strip_${inv.invoiceNumber}")
                            ) {
                                if (!hasCompleteCost) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tr("حساب الربح غير مكتمل (ثمن الشراء مفقود)", "Calcul incomplet (prix d'achat manquant)"),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = AlertRed
                                        )
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                text = FormatUtils.formatDh(invoiceProductSales),
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = TextSecondary
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = tr("إجمالي الشراء", "Achat"),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                                color = TextSecondary
                                            )
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                Text(
                                                    text = FormatUtils.formatDh(invoiceCost) + if (hasLegacyCost) " *" else "",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = TextPrimary
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = tr("إجمالي البيع", "Vente"),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                                color = TextSecondary
                                            )
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                Text(
                                                    text = FormatUtils.formatDh(invoiceProductSales),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = TextPrimary
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = tr("إجمالي الربح", "Bénéfice"),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                                color = TextSecondary
                                            )
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                val sign = if (invoiceProfit > 0.005) "+" else ""
                                                Text(
                                                    text = "$sign${FormatUtils.formatDh(invoiceProfit)}",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                                    color = if (invoiceProfit >= 0) palette.primary else AlertRed
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = BorderHairline, thickness = 0.8.dp)
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onOpenReceipt(inv) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, BorderHairline),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 42.dp).weight(1f)
                            ) {
                                Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("80mm / A4", "80mm / A4"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = palette.primary, maxLines = 1)
                            }

                            if (!isCancelled && remaining > 0.01) {
                                Button(
                                    onClick = { paymentTarget = inv },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 42.dp).weight(1f)
                                ) {
                                    Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(tr("تسديد", "Payer"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                                }
                            }

                            if (!isCancelled) {
                                IconButton(onClick = { cancelTarget = inv }) {
                                    Icon(
                                        Icons.Outlined.Cancel,
                                        contentDescription = tr("إلغاء الفاتورة", "Annuler la facture"),
                                        tint = AmberTextDark,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            if (inv.isDemo == 1 || isCancelled) {
                                IconButton(onClick = { deleteTarget = inv }) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = tr("حذف نهائي", "Supprimer"),
                                        tint = AlertRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Cancel Invoice Dialog (restores stock)
    cancelTarget?.let { inv ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = {
                Text(
                    tr("إلغاء الفاتورة ${inv.invoiceNumber}؟", "Annuler ${inv.invoiceNumber} ?"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = AlertRed
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(
                            "سيتم استرجاع جميع الكميات المباعة تلقائياً إلى المخزون وتحديث التقارير.",
                            "Toutes les quantités vendues seront automatiquement restaurées en stock."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(tr("سبب الإلغاء (اختياري)", "Motif d'annulation (optionnel)")) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val defaultCancelReason = tr("إلغاء من سجل الفواتير", "Annulée depuis les factures")
                Button(
                    onClick = {
                        onCancelInvoice(inv.id, reason.ifBlank { defaultCancelReason })
                        cancelTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                    shape = RoundedCornerShape(12.dp)
                ) { Text(tr("تأكيد الإلغاء", "Confirmer")) }
            },
            dismissButton = {
                TextButton(onClick = { cancelTarget = null }) { Text(tr("تراجع", "Fermer"), color = TextSecondary) }
            }
        )
    }

    // Delete Demo / Cancelled Invoice Dialog
    deleteTarget?.let { inv ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = {
                Text(
                    tr("حذف الفاتورة نهائياً؟", "Supprimer définitivement ?"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = AlertRed
                )
            },
            text = {
                Text(
                    tr("سيتم حذف الفاتورة ${inv.invoiceNumber} من قاعدة البيانات.", "La facture ${inv.invoiceNumber} sera supprimée."),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteInvoice(inv.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                    shape = RoundedCornerShape(12.dp)
                ) { Text(tr("حذف", "Supprimer")) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(tr("إلغاء", "Annuler"), color = TextSecondary) }
            }
        )
    }

    // Record Payment Dialog
    paymentTarget?.let { inv ->
        val remaining = (inv.totalDh - inv.paidDh).coerceAtLeast(0.0)
        var amountText by remember { mutableStateOf(FormatUtils.formatInputDecimal(remaining)) }
        var method by remember { mutableStateOf("cash") }
        var reference by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { paymentTarget = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = {
                Text(
                    tr("تسجيل دفعة — ${inv.invoiceNumber}", "Enregistrer paiement — ${inv.invoiceNumber}"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = palette.primary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tr("الباقي المستحق: ${FormatUtils.formatDh(remaining)}", "Reste dû : ${FormatUtils.formatDh(remaining)}"),
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = FormatUtils.filterDecimalInput(it) },
                        label = { Text(tr("المبلغ المدفوع (DH)", "Montant (DH)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = method == "cash",
                            onClick = { method = "cash" },
                            label = { Text(tr("نقداً", "Espèces")) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = method == "bank_transfer",
                            onClick = { method = "bank_transfer" },
                            label = { Text(tr("تحويل", "Virement")) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = reference,
                        onValueChange = { reference = it },
                        label = { Text(tr("مرجع / ملاحظة (اختياري)", "Référence (optionnel)")) },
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
                            onRecordPayment(inv.id, amt, method, reference.ifBlank { null }, null)
                        }
                        paymentTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    shape = RoundedCornerShape(12.dp)
                ) { Text(tr("حفظ الدفعة", "Enregistrer")) }
            },
            dismissButton = {
                TextButton(onClick = { paymentTarget = null }) { Text(tr("إلغاء", "Annuler"), color = TextSecondary) }
            }
        )
    }
}
