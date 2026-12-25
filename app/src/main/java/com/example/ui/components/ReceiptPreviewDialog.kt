package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.CustomerEntity
import com.example.data.local.ProductEntity
import com.example.ui.ReceiptPreviewState
import com.example.ui.calculateInvoiceProfit
import com.example.ui.resolveItemUnitCostDh
import com.example.ui.theme.*
import com.example.ui.util.*
import kotlinx.coroutines.launch
import java.util.Locale

private data class ProfitLineBreakdown(
    val name: String,
    val qty: Double,
    val unitCost: Double,
    val unitSell: Double,
    val unitProfit: Double,
    val lineCost: Double,
    val lineProfit: Double,
    val isLegacyFallback: Boolean
)

@Composable
fun ReceiptPreviewDialog(
    receipt: ReceiptPreviewState,
    company: CompanyInvoiceInfo,
    customer: CustomerEntity?,
    productsMap: Map<Long, ProductEntity>,
    onDismiss: () -> Unit,
    onPrinted: (Long) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current

    var selectedDocType by remember { mutableStateOf(DocumentType.INVOICE) }
    var selectedFormat by remember { mutableStateOf(InvoiceFormat.THERMAL_80MM) }
    var isPrinting by remember { mutableStateOf(false) }

    val receiptText = remember(receipt, company, customer, selectedDocType) {
        BluetoothPrinterHelper.formatReceiptText(
            company = company,
            invoice = receipt.invoice,
            items = receipt.items,
            productsMap = productsMap,
            customer = customer,
            paperWidthMm = 80,
            documentType = selectedDocType
        )
    }

    val noPairedMsg = tr(
        "لا توجد طابعة Bluetooth مقترنة — يمكنك الطباعة أو التصدير كـ PDF.",
        "Aucune imprimante Bluetooth appairée — utilisez PDF ou Impression Android."
    )
    val btPermMsg = tr("صلاحية Bluetooth مطلوبة للطباعة المباشرة.", "Permission Bluetooth requise.")

    fun executeBluetoothPrint() {
        val devices = BluetoothPrinterHelper.getPairedDevices(context)
        if (devices.isEmpty()) {
            onShowMessage(noPairedMsg)
            return
        }
        isPrinting = true
        scope.launch {
            val result = BluetoothPrinterHelper.printViaBluetooth(
                context = context,
                deviceAddress = devices.first().address,
                receiptText = receiptText
            )
            isPrinting = false
            result.onSuccess {
                onPrinted(receipt.invoice.id)
                onShowMessage("OK — ${devices.first().name}")
            }.onFailure { err ->
                onShowMessage("Bluetooth: ${err.localizedMessage ?: "error"}")
            }
        }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) executeBluetoothPrint() else onShowMessage(btPermMsg)
    }

    fun generateCurrentPdf() = if (selectedFormat == InvoiceFormat.THERMAL_80MM) {
        InvoicePdfExporter.generateThermal80mmPdf(
            context = context,
            company = company,
            invoice = receipt.invoice,
            items = receipt.items,
            productsMap = productsMap,
            customer = customer,
            documentType = selectedDocType
        )
    } else {
        InvoicePdfExporter.generateA4Pdf(
            context = context,
            company = company,
            invoice = receipt.invoice,
            items = receipt.items,
            productsMap = productsMap,
            customer = customer,
            documentType = selectedDocType
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceWhite,
            border = BorderStroke(1.dp, BorderHairline),
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .testTag("receipt_preview_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedDocType == DocumentType.DELIVERY_NOTE) {
                                tr("معاينة وصل التسليم", "Aperçu Bon de livraison")
                            } else {
                                tr("معاينة وطباعة الفاتورة", "Aperçu & Impression Facture")
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = TextPrimary
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "${receipt.invoice.invoiceNumber} • ${receipt.invoice.invoiceDate}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = tr("إغلاق", "Fermer"),
                            tint = TextSecondary
                        )
                    }
                }

                // Document Type Selector: INVOICE (FACTURE) vs DELIVERY NOTE (BON DE LIVRAISON)
                CleanSegmentedTabs(
                    tabs = listOf(
                        tr("فاتورة (FACTURE)", "FACTURE"),
                        tr("وصل تسليم (BL)", "BON DE LIVRAISON")
                    ),
                    selectedIndex = if (selectedDocType == DocumentType.INVOICE) 0 else 1,
                    onSelect = { idx ->
                        selectedDocType = if (idx == 0) DocumentType.INVOICE else DocumentType.DELIVERY_NOTE
                    },
                    testTagPrefix = "document_type_tab"
                )

                // MANDATORY Dual Format Selector: Thermal 80mm vs Standard A4
                CleanSegmentedTabs(
                    tabs = listOf(
                        tr("طابعة حرارية 80mm", "Thermique 80mm"),
                        tr("ورقة قياسية A4", "Format A4")
                    ),
                    selectedIndex = if (selectedFormat == InvoiceFormat.THERMAL_80MM) 0 else 1,
                    onSelect = { idx ->
                        selectedFormat = if (idx == 0) InvoiceFormat.THERMAL_80MM else InvoiceFormat.A4
                    },
                    testTagPrefix = "invoice_format_tab"
                )

                // Live Preview Body
                if (selectedFormat == InvoiceFormat.THERMAL_80MM) {
                    Thermal80mmPreviewCard(
                        company = company,
                        receipt = receipt,
                        customer = customer,
                        productsMap = productsMap,
                        lang = lang,
                        documentType = selectedDocType
                    )
                } else {
                    StandardA4PreviewCard(
                        company = company,
                        receipt = receipt,
                        customer = customer,
                        productsMap = productsMap,
                        lang = lang,
                        documentType = selectedDocType
                    )
                }

                // Internal-only profit summary (business owner only — NEVER printed, exported, or shared to customers)
                if (receipt.invoice.status != "cancelled") {
                    val profitSummary = remember(receipt, productsMap) {
                        calculateInvoiceProfit(receipt.invoice, receipt.items, productsMap)
                    }
                    val lineBreakdowns = remember(receipt, productsMap, lang) {
                        receipt.items.map { item ->
                            val prod = productsMap[item.productId]
                            val name = if (lang == AppLang.FR) (prod?.nameFr ?: "Produit") else (prod?.nameAr ?: prod?.nameFr ?: "منتج")
                            val (unitCost, usedFallback) = resolveItemUnitCostDh(item, productsMap)
                            val unitProfit = item.unitPriceDh - unitCost
                            val lineProfit = item.lineTotalDh - (unitCost * item.quantity)
                            val lineCost = unitCost * item.quantity
                            ProfitLineBreakdown(
                                name = name,
                                qty = item.quantity,
                                unitCost = unitCost,
                                unitSell = item.unitPriceDh,
                                unitProfit = unitProfit,
                                lineCost = lineCost,
                                lineProfit = lineProfit,
                                isLegacyFallback = usedFallback
                            )
                        }
                    }
                    val hasCompleteCost = profitSummary.hasCompleteCostData
                    val isGain = profitSummary.totalProfitDh >= 0.0
                    val accentColor = when {
                        !hasCompleteCost -> AlertRed
                        isGain -> StatusPaidFg
                        else -> AlertRed
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceWhite,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("receipt_internal_profit_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tr(
                                        "ملخص الربح الداخلي (خاص بصاحب العمل — لا يُطبع)",
                                        "Résumé bénéfice interne (non imprimé)"
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = CorporateNavy,
                                    modifier = Modifier.weight(1f)
                                )
                                if (hasCompleteCost) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = String.format(Locale.US, "%.1f%%", profitSummary.marginPercent),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                                            color = accentColor
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = NavyBorder, thickness = 0.8.dp)

                            if (!hasCompleteCost) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = AlertRedSoft,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("receipt_incomplete_cost_warning")
                                ) {
                                    Text(
                                        text = tr(
                                            "تنبيه: حساب الربح غير مكتمل لأن ثمن الشراء مفقود لبعض المنتجات (${profitSummary.missingCostItemsCount}). لا يُفترض أن التكلفة صفر.",
                                            "Attention : calcul incomplet, prix d'achat manquant pour ${profitSummary.missingCostItemsCount} article(s). Le coût n'est jamais supposé égal à zéro."
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = AlertRed,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            // Exactly three core owner-only figures: Total Purchase Cost / Total Sales / Total Profit
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(NavyZebra, RoundedCornerShape(6.dp))
                                    .border(0.7.dp, NavyBorder, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tr("إجمالي الشراء", "Total achat"),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        color = NavyMuted
                                    )
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = if (hasCompleteCost) FormatUtils.formatDh(profitSummary.totalPurchaseCostDh) else "—",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                            color = NavyInk,
                                            modifier = Modifier.testTag("receipt_internal_purchase_total")
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = tr("إجمالي البيع", "Total vente"),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        color = NavyMuted
                                    )
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = FormatUtils.formatDh(profitSummary.totalSalesDh),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                            color = CorporateNavy,
                                            modifier = Modifier.testTag("receipt_internal_sales_total")
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = tr("إجمالي الربح", "Total bénéfice"),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        color = NavyMuted
                                    )
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        val sign = if (profitSummary.totalProfitDh > 0.005) "+" else ""
                                        Text(
                                            text = if (hasCompleteCost) "$sign${FormatUtils.formatDh(profitSummary.totalProfitDh)}" else tr("غير مكتمل", "Incomplet"),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                                            color = accentColor,
                                            modifier = Modifier.testTag("receipt_internal_profit_total")
                                        )
                                    }
                                }
                            }

                            // Per-item purchase vs selling breakdown
                            lineBreakdowns.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = "${FormatUtils.formatQty(row.qty)} × ${row.name}" + if (row.isLegacyFallback) " *" else "",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp),
                                            color = NavyInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                text = if (row.unitCost > 0.0) {
                                                    "${String.format(Locale.US, "%.2f", row.unitCost)} → ${String.format(Locale.US, "%.2f", row.unitSell)} DH"
                                                } else {
                                                    tr("ثمن الشراء مفقود", "Coût manquant") + " → ${String.format(Locale.US, "%.2f", row.unitSell)} DH"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                                color = if (row.unitCost > 0.0) NavyMuted else AlertRed
                                            )
                                        }
                                    }
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        val lineSign = if (row.lineProfit > 0.005) "+" else ""
                                        Text(
                                            text = if (row.unitCost > 0.0) "$lineSign${FormatUtils.formatDh(row.lineProfit)}" else "—",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                            color = when {
                                                row.unitCost <= 0.0 -> AlertRed
                                                row.lineProfit >= 0.0 -> StatusPaidFg
                                                else -> AlertRed
                                            }
                                        )
                                    }
                                }
                            }

                            if (receipt.invoice.discountDh > 0.005) {
                                ReceiptLine(
                                    label = tr("خصم المنتجات", "Remise produits"),
                                    value = "-${FormatUtils.formatDh(receipt.invoice.discountDh)}",
                                    bold = false,
                                    valueColor = AlertRed
                                )
                            }

                            Text(
                                text = tr(
                                    "مصاريف التوصيل والنقل والمصاريف العامة لا تؤثر على ربح المنتجات.",
                                    "Livraison, transport et charges générales exclus du bénéfice produit."
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = NavyMuted
                            )
                        }
                    }
                }

                // Action Buttons Row 1: Print & PDF Export
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            runCatching {
                                val pdf = generateCurrentPdf()
                                onPrinted(receipt.invoice.id)
                                InvoicePdfExporter.printPdfFile(
                                    context = context,
                                    pdfFile = pdf,
                                    jobName = if (selectedDocType == DocumentType.DELIVERY_NOTE) {
                                        "ALLOU_BL_${receipt.invoice.invoiceNumber}"
                                    } else {
                                        "ALLOU_${receipt.invoice.invoiceNumber}"
                                    },
                                    format = selectedFormat
                                )
                            }.onFailure { err ->
                                onShowMessage("Print error: ${err.localizedMessage}")
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("invoice_print_button")
                    ) {
                        Icon(
                            imageVector = if (selectedFormat == InvoiceFormat.THERMAL_80MM) Icons.AutoMirrored.Filled.ReceiptLong else Icons.Filled.Print,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("طباعة", "Imprimer"), maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val pdf = generateCurrentPdf()
                                val docLabel = if (selectedDocType == DocumentType.DELIVERY_NOTE) "Bon de livraison" else "Facture"
                                InvoicePdfExporter.shareFile(
                                    context = context,
                                    file = pdf,
                                    mimeType = "application/pdf",
                                    title = "$docLabel ${receipt.invoice.invoiceNumber}"
                                )
                            }.onFailure { err ->
                                onShowMessage("PDF error: ${err.localizedMessage}")
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.primary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.primary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("invoice_export_pdf_button")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("تصدير PDF", "PDF / Partager"), maxLines = 1)
                    }
                }

                // Action Buttons Row 2: Bluetooth Direct (for 80mm) & Text Share
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedFormat == InvoiceFormat.THERMAL_80MM) {
                        OutlinedButton(
                            enabled = !isPrinting,
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                    !BluetoothPrinterHelper.hasBluetoothPermission(context)
                                ) {
                                    btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                } else {
                                    executeBluetoothPrint()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, BorderStrong),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("receipt_bt_print_button")
                        ) {
                            Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isPrinting) "..." else tr("Bluetooth 80mm", "BT 80mm"), maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            BluetoothPrinterHelper.shareReceiptText(
                                context,
                                receipt.invoice.invoiceNumber,
                                receiptText,
                                selectedDocType
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("receipt_share_print_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("مشاركة نص", "Partager texte"), maxLines = 1)
                    }
                }
            }
        }
    }
}

private val CorporateNavy = Color(0xFF1B365D)
private val NavySoftBg = Color(0xFFF1F5F9)
private val NavyZebra = Color(0xFFF8FAFC)
private val NavyBorder = Color(0xFFCBD5E1)
private val NavyInk = Color(0xFF0F172A)
private val NavyMuted = Color(0xFF475569)
private val StatusPaidFg = Color(0xFF147A31)

// Elegant status label colors (no yellow/amber banner background)
private fun invoiceStatusLabelColor(status: String, remaining: Double, paid: Double): Color {
    return when {
        status == "cancelled" -> AlertRed
        remaining <= 0.009 -> StatusPaidFg
        paid > 0.009 -> CorporateNavy
        else -> AlertRed
    }
}

@Composable
private fun invoiceStatusLocalized(status: String, remaining: Double, paid: Double, isDeliveryNote: Boolean): String {
    return when {
        status == "cancelled" -> if (isDeliveryNote) tr("تسليم ملغى", "LIVRAISON ANNULÉE") else tr("فاتورة ملغاة", "ANNULÉE")
        remaining <= 0.009 -> tr("مؤداة", "PAYÉE")
        paid > 0.009 -> tr("أداء جزئي", "PAIEMENT PARTIEL")
        else -> tr("آجل / غير مؤدى", "CRÉDIT / IMPAYÉ")
    }
}

@Composable
private fun Thermal80mmPreviewCard(
    company: CompanyInvoiceInfo,
    receipt: ReceiptPreviewState,
    customer: CustomerEntity?,
    productsMap: Map<Long, ProductEntity>,
    lang: AppLang,
    documentType: DocumentType
) {
    val isDeliveryNote = documentType == DocumentType.DELIVERY_NOTE
    val remaining = (receipt.invoice.totalDh - receipt.invoice.paidDh).coerceAtLeast(0.0)
    val includedVat = InvoicePdfExporter.calculateIncludedVatDh(receipt.invoice.totalDh, company.taxRatePercent)
    val statusColor = invoiceStatusLabelColor(receipt.invoice.status, remaining, receipt.invoice.paidDh)

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = ReceiptPaper,
            border = BorderStroke(1.dp, NavyBorder),
            shadowElevation = 2.dp,
            modifier = Modifier
                .widthIn(max = 304.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NavyZebra, RoundedCornerShape(6.dp))
                        .border(0.6.dp, NavyBorder, RoundedCornerShape(6.dp))
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AllouBrandLogo(height = 44.dp)
                }

                Text(
                    text = company.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                    color = NavyInk,
                    textAlign = TextAlign.Center
                )
                if (company.address.isNotBlank()) {
                    Text(company.address, style = MaterialTheme.typography.labelSmall, color = NavyMuted, textAlign = TextAlign.Center)
                }
                if (company.phone.isNotBlank()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text("Tél : ${company.phone}", style = MaterialTheme.typography.labelSmall, color = NavyMuted)
                    }
                }
                if (company.email.isNotBlank()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(company.email, style = MaterialTheme.typography.labelSmall, color = NavyMuted, textAlign = TextAlign.Center)
                    }
                }
                if (company.ice.isNotBlank()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text("ICE : ${company.ice}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = NavyInk)
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Dark navy document type band (strict FACTURE vs BON DE LIVRAISON)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CorporateNavy, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isDeliveryNote) "BON DE LIVRAISON" else "FACTURE",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.6.sp
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (isDeliveryNote) "وصل تسليم" else "فاتورة",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = Color.White.copy(alpha = 0.88f),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ThermalMetaRow(
                        label = tr("الرقم", "N°"),
                        value = receipt.invoice.invoiceNumber,
                        ltrValue = true,
                        boldValue = true
                    )
                    ThermalMetaRow(
                        label = tr("التاريخ", "Date"),
                        value = receipt.invoice.invoiceDate,
                        ltrValue = true
                    )
                    ThermalMetaRow(
                        label = tr("البيع", "Mode"),
                        value = if (receipt.invoice.saleMode == "retail") tr("تقسيط", "Détail") else tr("جملة", "Gros")
                    )
                    ThermalMetaRow(
                        label = tr("الدفع", "Paiement"),
                        value = InvoicePdfExporter.paymentMethodLabel(receipt.invoice.paymentMethod),
                        boldValue = true
                    )
                }

                // Subtle green accent line directly below navy document title band
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.5.dp)
                        .background(StatusPaidFg)
                )

                // Small, bold, elegant payment-status label (no yellow banner)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("الحالة : ", "Statut : "),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = NavyMuted
                    )
                    Text(
                        text = invoiceStatusLocalized(receipt.invoice.status, remaining, receipt.invoice.paidDh, isDeliveryNote),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 9.sp, letterSpacing = 0.4.sp),
                        color = statusColor
                    )
                }

                if (customer != null) {
                    HorizontalDivider(color = NavyBorder, thickness = 0.8.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NavyZebra, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (isDeliveryNote) tr("مُسلَّم إلى", "LIVRÉ À") else tr("الزبون", "CLIENT"),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                            color = CorporateNavy
                        )
                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = NavyInk,
                            textAlign = TextAlign.Center
                        )
                        val addr = listOfNotNull(customer.address, customer.city).filter { it.isNotBlank() }.joinToString(" - ")
                        if (addr.isNotBlank()) {
                            Text(addr, style = MaterialTheme.typography.labelSmall, color = NavyMuted, textAlign = TextAlign.Center)
                        }
                        if (!customer.phone.isNullOrBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text("Tél : ${customer.phone}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = NavyInk)
                            }
                        }
                    }
                }

                HorizontalDivider(color = CorporateNavy, thickness = 1.dp)

                // Items header
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        tr("المنتج / الكمية × السعر", "DÉSIGNATION / QTÉ × P.U"),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp),
                        color = CorporateNavy
                    )
                    Text(
                        tr("المجموع", "TOTAL"),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp),
                        color = CorporateNavy
                    )
                }
                HorizontalDivider(color = NavyBorder, thickness = 0.6.dp)

                receipt.items.forEachIndexed { idx, item ->
                    val prod = productsMap[item.productId]
                    val name = if (lang == AppLang.FR) {
                        prod?.nameFr?.takeIf { it.isNotBlank() } ?: prod?.nameAr ?: "Produit"
                    } else {
                        prod?.nameAr?.takeIf { it.isNotBlank() } ?: prod?.nameFr ?: "منتج"
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        // Full wrapped product name — never clipped with ellipsis
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, lineHeight = 13.sp),
                            color = NavyInk,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "${FormatUtils.formatQty(item.quantity)} × ${FormatUtils.formatDh(item.unitPriceDh)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    color = NavyMuted
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = FormatUtils.formatDh(item.lineTotalDh),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                                    color = NavyInk
                                )
                            }
                        }
                    }
                    if (idx < receipt.items.lastIndex) {
                        HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 0.5.dp)
                    }
                }

                HorizontalDivider(color = CorporateNavy, thickness = 1.dp)

                ReceiptLine(tr("المجموع الفرعي", "Sous-total"), FormatUtils.formatDh(receipt.invoice.subtotalDh), false)
                if (receipt.invoice.discountDh > 0.005) {
                    ReceiptLine(tr("الخصم", "Remise"), "-${FormatUtils.formatDh(receipt.invoice.discountDh)}", false)
                }
                if (receipt.invoice.extraExpenseDh > 0.005) {
                    ReceiptLine(tr("مصاريف إضافية", "Frais suppl."), "+${FormatUtils.formatDh(receipt.invoice.extraExpenseDh)}", false)
                }
                if (includedVat != null) {
                    ReceiptLine(
                        tr("منها الضريبة (${FormatUtils.formatQty(company.taxRatePercent)}%)", "TVA incluse (${FormatUtils.formatQty(company.taxRatePercent)}%)"),
                        FormatUtils.formatDh(includedVat),
                        false
                    )
                }

                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = CorporateNavy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isDeliveryNote) tr("مجموع التسليم", "TOTAL LIVRAISON") else tr("المبلغ الواجب أداؤه", "TOTAL TTC"),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                            color = Color.White
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                FormatUtils.formatDh(receipt.invoice.totalDh),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black, fontSize = 17.sp),
                                color = Color.White
                            )
                        }
                    }
                }

                ReceiptLine(tr("المدفوع", "Montant payé"), FormatUtils.formatDh(receipt.invoice.paidDh), false)
                if (remaining > 0.009) {
                    ReceiptLine(
                        if (isDeliveryNote) tr("الباقي للتحصيل", "Reste à encaisser") else tr("الباقي المستحق", "Reste dû"),
                        FormatUtils.formatDh(remaining),
                        true,
                        valueColor = AlertRed
                    )
                }

                if (isDeliveryNote) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .border(0.8.dp, NavyBorder, RoundedCornerShape(4.dp))
                            .padding(6.dp)
                    ) {
                        Text(
                            tr("توقيع المستلم", "Signature destinataire"),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = NavyMuted
                        )
                    }
                }

                HorizontalDivider(color = NavyBorder, thickness = 0.8.dp)
                if (company.footer.isNotBlank()) {
                    Text(
                        text = company.footer,
                        style = MaterialTheme.typography.labelSmall,
                        color = NavyMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun ThermalMetaRow(
    label: String,
    value: String,
    ltrValue: Boolean = false,
    boldValue: Boolean = false
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = NavyMuted)
        if (ltrValue) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    value,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (boldValue) FontWeight.Black else FontWeight.Medium),
                    color = if (boldValue) NavyInk else NavyMuted
                )
            }
        } else {
            Text(
                value,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (boldValue) FontWeight.Bold else FontWeight.Medium),
                color = if (boldValue) NavyInk else NavyMuted
            )
        }
    }
}

@Composable
private fun StandardA4PreviewCard(
    company: CompanyInvoiceInfo,
    receipt: ReceiptPreviewState,
    customer: CustomerEntity?,
    productsMap: Map<Long, ProductEntity>,
    lang: AppLang,
    documentType: DocumentType
) {
    val isDeliveryNote = documentType == DocumentType.DELIVERY_NOTE
    val remaining = (receipt.invoice.totalDh - receipt.invoice.paidDh).coerceAtLeast(0.0)
    val includedVat = InvoicePdfExporter.calculateIncludedVatDh(receipt.invoice.totalDh, company.taxRatePercent)
    val statusColor = invoiceStatusLabelColor(receipt.invoice.status, remaining, receipt.invoice.paidDh)
    val contactFooter = remember(company) {
        buildList {
            if (company.name.isNotBlank()) add(company.name)
            if (company.address.isNotBlank()) add(company.address)
            if (company.phone.isNotBlank()) add("Tél : ${company.phone}")
            if (company.email.isNotBlank()) add(company.email)
            if (company.ice.isNotBlank()) add("ICE : ${company.ice}")
        }.joinToString("  •  ")
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, NavyBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Dual-tone top corporate rule: Navy + crisp ALLOU green accent
            Row(modifier = Modifier.fillMaxWidth().height(4.dp)) {
                Box(modifier = Modifier.weight(0.72f).fillMaxHeight().background(CorporateNavy))
                Box(modifier = Modifier.weight(0.28f).fillMaxHeight().background(StatusPaidFg))
            }
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header: Large FACTURE / BON DE LIVRAISON at top-left, unmodified ALLOU FOOD logo + company info at top-right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (isDeliveryNote) "BON DE LIVRAISON" else "FACTURE",
                            style = (if (isDeliveryNote) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall).copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            ),
                            color = CorporateNavy
                        )
                        if (lang == AppLang.AR) {
                            Text(
                                text = if (isDeliveryNote) "وصل تسليم" else "فاتورة",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = NavyMuted
                            )
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "N° ${receipt.invoice.invoiceNumber}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = NavyInk
                            )
                            Text(
                                text = receipt.invoice.invoiceDate,
                                style = MaterialTheme.typography.labelSmall,
                                color = NavyMuted
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        // Small, bold, elegant payment-status label (no yellow banner)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(statusColor, RoundedCornerShape(50))
                            )
                            Text(
                                text = invoiceStatusLocalized(receipt.invoice.status, remaining, receipt.invoice.paidDh, isDeliveryNote),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 9.sp,
                                    letterSpacing = 0.5.sp
                                ),
                                color = statusColor
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(1.5.dp)
                    ) {
                        AllouBrandLogo(height = 38.dp)
                        Text(
                            text = company.name,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                            color = NavyInk,
                            textAlign = TextAlign.End
                        )
                        if (company.address.isNotBlank()) {
                            Text(company.address, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = NavyMuted, textAlign = TextAlign.End)
                        }
                        if (company.phone.isNotBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text("Tél : ${company.phone}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = NavyMuted)
                            }
                        }
                        if (company.email.isNotBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(company.email, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = NavyMuted, textAlign = TextAlign.End)
                            }
                        }
                        if (company.ice.isNotBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text("ICE : ${company.ice}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold), color = NavyInk)
                            }
                        }
                    }
                }

                // Elegant dual-accent horizontal separator (Navy + crisp ALLOU green)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    HorizontalDivider(color = CorporateNavy, thickness = 1.4.dp)
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.weight(0.22f).height(1.dp).background(StatusPaidFg))
                        Box(modifier = Modifier.weight(0.78f).height(0.6.dp).background(NavyBorder))
                    }
                }

                // Separate bordered Customer panel & Document Details panel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1.15f)
                            .fillMaxHeight()
                            .border(0.8.dp, NavyBorder, RoundedCornerShape(3.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NavySoftBg)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (isDeliveryNote) tr("مُسلَّم إلى / المستلم", "LIVRÉ À / DESTINATAIRE") else tr("الزبون / المفوتر له", "FACTURÉ À / CLIENT"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp, letterSpacing = 0.3.sp),
                                color = CorporateNavy
                            )
                        }
                        HorizontalDivider(color = NavyBorder, thickness = 0.6.dp)
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = customer?.name ?: receipt.customerName,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = NavyInk
                            )
                            val addr = listOfNotNull(customer?.address, customer?.city).filter { it.isNotBlank() }.joinToString(" - ")
                            if (addr.isNotBlank()) {
                                Text(addr, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = NavyMuted)
                            }
                            if (!customer?.phone.isNullOrBlank()) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text("Tél : ${customer.phone}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold), color = NavyInk)
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                            .border(0.8.dp, NavyBorder, RoundedCornerShape(3.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NavySoftBg)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = tr("معلومات الوثيقة", "DÉTAILS"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp, letterSpacing = 0.3.sp),
                                color = CorporateNavy
                            )
                        }
                        HorizontalDivider(color = NavyBorder, thickness = 0.6.dp)
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            ThermalMetaRow(
                                label = tr("التاريخ", "Date"),
                                value = receipt.invoice.invoiceDate,
                                ltrValue = true
                            )
                            ThermalMetaRow(
                                label = tr("الدفع", "Paiement"),
                                value = InvoicePdfExporter.paymentMethodLabel(receipt.invoice.paymentMethod),
                                boldValue = true
                            )
                            ThermalMetaRow(
                                label = tr("الصنف", "Mode"),
                                value = if (receipt.invoice.saleMode == "retail") tr("تقسيط", "Détail") else tr("جملة", "Gros")
                            )
                            ThermalMetaRow(
                                label = tr("الحالة", "Statut"),
                                value = InvoicePdfExporter.paymentStatusLabelFr(receipt.invoice),
                                boldValue = true
                            )
                        }
                    }
                }

                // Professional bordered 4-column product table with dark navy header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.8.dp, NavyBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CorporateNavy)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tr("البيان / المنتج", "DÉSIGNATION"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp),
                            color = Color.White,
                            modifier = Modifier.weight(InvoicePdfExporter.A4_COL_DESC_RATIO)
                        )
                        Text(
                            tr("الكمية", "QTÉ"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(InvoicePdfExporter.A4_COL_QTY_RATIO)
                        )
                        Text(
                            tr("س. الوحدة", "P.U"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 8.5.sp),
                            color = Color.White,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(InvoicePdfExporter.A4_COL_PU_RATIO)
                        )
                        Text(
                            tr("المجموع", "TOTAL"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 8.5.sp),
                            color = Color.White,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(InvoicePdfExporter.A4_COL_TOT_RATIO)
                        )
                    }

                    receipt.items.forEachIndexed { idx, item ->
                        val prod = productsMap[item.productId]
                        val name = if (lang == AppLang.FR) {
                            prod?.nameFr?.takeIf { it.isNotBlank() } ?: prod?.nameAr ?: "Produit"
                        } else {
                            prod?.nameAr?.takeIf { it.isNotBlank() } ?: prod?.nameFr ?: "منتج"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (idx % 2 == 1) NavyZebra else SurfaceWhite)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(InvoicePdfExporter.A4_COL_DESC_RATIO).padding(end = 4.dp)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, lineHeight = 13.sp),
                                    color = NavyInk
                                )
                                if (!prod?.sku.isNullOrBlank()) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = prod.sku.orEmpty(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                            color = NavyMuted
                                        )
                                    }
                                }
                            }
                            Text(
                                text = FormatUtils.formatQty(item.quantity),
                                style = MaterialTheme.typography.labelSmall,
                                color = NavyInk,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(InvoicePdfExporter.A4_COL_QTY_RATIO)
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = String.format(Locale.US, "%.2f", item.unitPriceDh),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NavyMuted,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(InvoicePdfExporter.A4_COL_PU_RATIO)
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = String.format(Locale.US, "%.2f", item.lineTotalDh),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = NavyInk,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(InvoicePdfExporter.A4_COL_TOT_RATIO)
                                )
                            }
                        }
                        if (idx < receipt.items.lastIndex) {
                            HorizontalDivider(color = NavyBorder, thickness = 0.6.dp)
                        }
                    }
                }

                // Bottom corporate section: Signature & Stamp (left) + Financial Summary (right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!receipt.invoice.notes.isNullOrBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(NavyZebra, RoundedCornerShape(3.dp))
                                    .border(0.7.dp, NavyBorder, RoundedCornerShape(3.dp))
                                    .padding(6.dp)
                            ) {
                                Text(
                                    tr("ملاحظات", "Notes"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 8.5.sp),
                                    color = CorporateNavy
                                )
                                Text(
                                    receipt.invoice.notes,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    color = NavyMuted
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .border(0.7.dp, NavyBorder, RoundedCornerShape(3.dp))
                                    .padding(5.dp)
                            ) {
                                Text(
                                    if (isDeliveryNote) tr("توقيع المستلم", "Signature\ndestinataire") else tr("توقيع الزبون", "Signature\nclient"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp),
                                    color = NavyMuted
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .border(0.7.dp, NavyBorder, RoundedCornerShape(3.dp))
                                    .padding(5.dp)
                            ) {
                                Text(
                                    if (isDeliveryNote) tr("الموزع والختم", "Livreur &\nCachet") else tr("ختم الشركة", "Cachet &\nSignature"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp),
                                    color = NavyMuted
                                )
                            }
                        }
                    }

                    // Financial summary box (bottom right)
                    Column(
                        modifier = Modifier
                            .weight(1.05f)
                            .border(0.8.dp, NavyBorder, RoundedCornerShape(3.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            ReceiptLine(tr("المجموع الفرعي", "Sous-total"), FormatUtils.formatDh(receipt.invoice.subtotalDh), false)
                            if (receipt.invoice.discountDh > 0.005) {
                                ReceiptLine(tr("الخصم", "Remise"), "-${FormatUtils.formatDh(receipt.invoice.discountDh)}", false)
                            }
                            if (receipt.invoice.extraExpenseDh > 0.005) {
                                ReceiptLine(tr("مصاريف", "Frais suppl."), "+${FormatUtils.formatDh(receipt.invoice.extraExpenseDh)}", false)
                            }
                            if (includedVat != null) {
                                ReceiptLine(
                                    tr("منها الضريبة (${FormatUtils.formatQty(company.taxRatePercent)}%)", "TVA incluse (${FormatUtils.formatQty(company.taxRatePercent)}%)"),
                                    FormatUtils.formatDh(includedVat),
                                    false
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CorporateNavy)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isDeliveryNote) tr("مجموع التسليم", "TOTAL LIVR.") else tr("الإجمالي", "TOTAL TTC"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 9.5.sp),
                                color = Color.White
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = FormatUtils.formatDh(receipt.invoice.totalDh),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                                    color = Color.White
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NavyZebra)
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ReceiptLine(tr("المدفوع", "Montant payé"), FormatUtils.formatDh(receipt.invoice.paidDh), false)
                            ReceiptLine(
                                if (isDeliveryNote) tr("الباقي للتحصيل", "Reste à enc.") else tr("الباقي المستحق", "Reste dû"),
                                FormatUtils.formatDh(remaining),
                                remaining > 0.009,
                                valueColor = if (remaining > 0.009) AlertRed else StatusPaidFg
                            )
                        }
                    }
                }

                // Corporate contact footer & page numbering
                HorizontalDivider(color = NavyBorder, thickness = 0.8.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = contactFooter.ifBlank { company.footer },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                        color = NavyMuted,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = "Page 1 / 1",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                            color = CorporateNavy
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptLine(
    label: String,
    value: String,
    bold: Boolean,
    valueColor: Color = NavyInk
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal),
            color = if (bold) NavyInk else NavyMuted
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (bold) FontWeight.Black else FontWeight.Bold),
                color = valueColor
            )
        }
    }
}

