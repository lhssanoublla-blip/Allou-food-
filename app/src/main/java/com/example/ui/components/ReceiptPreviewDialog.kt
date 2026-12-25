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
import com.example.ui.theme.*
import com.example.ui.util.*
import kotlinx.coroutines.launch
import java.util.Locale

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

    var selectedFormat by remember { mutableStateOf(InvoiceFormat.THERMAL_80MM) }
    var isPrinting by remember { mutableStateOf(false) }

    val receiptText = remember(receipt, company, customer) {
        BluetoothPrinterHelper.formatReceiptText(
            company = company,
            invoice = receipt.invoice,
            items = receipt.items,
            productsMap = productsMap,
            customer = customer,
            paperWidthMm = 80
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
            customer = customer
        )
    } else {
        InvoicePdfExporter.generateA4Pdf(
            context = context,
            company = company,
            invoice = receipt.invoice,
            items = receipt.items,
            productsMap = productsMap,
            customer = customer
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
                            text = tr("معاينة وطباعة الفاتورة", "Aperçu & Impression Facture"),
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

                // MANDATORY Dual Format Selector: Thermal 80mm vs Standard A4
                CleanSegmentedTabs(
                    tabs = listOf(
                        tr("طابعة حرارية 80mm", "Thermique 80mm"),
                        tr("ورقة قياسية A4", "Facture A4")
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
                        lang = lang
                    )
                } else {
                    StandardA4PreviewCard(
                        company = company,
                        receipt = receipt,
                        customer = customer,
                        productsMap = productsMap,
                        lang = lang
                    )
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
                                    jobName = "ALLOU_${receipt.invoice.invoiceNumber}",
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
                                InvoicePdfExporter.shareFile(
                                    context = context,
                                    file = pdf,
                                    mimeType = "application/pdf",
                                    title = "Facture ${receipt.invoice.invoiceNumber}"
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
                                receiptText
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

@Composable
private fun Thermal80mmPreviewCard(
    company: CompanyInvoiceInfo,
    receipt: ReceiptPreviewState,
    customer: CustomerEntity?,
    productsMap: Map<Long, ProductEntity>,
    lang: AppLang
) {
    val palette = LocalBrandPalette.current
    val remaining = (receipt.invoice.totalDh - receipt.invoice.paidDh).coerceAtLeast(0.0)

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = ReceiptPaper,
            border = BorderStroke(1.dp, Color(0xFFCCD5CF)),
            shadowElevation = 2.dp,
            modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceMuted, RoundedCornerShape(6.dp))
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AllouBrandLogo(height = 46.dp)
                }

                Text(
                    text = company.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                    color = ReceiptInk
                )
                if (company.address.isNotBlank()) {
                    Text(company.address, style = MaterialTheme.typography.labelSmall, color = ReceiptMuted, textAlign = TextAlign.Center)
                }
                if (company.phone.isNotBlank()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text("Tel: ${company.phone}", style = MaterialTheme.typography.labelSmall, color = ReceiptMuted)
                    }
                }

                HorizontalDivider(color = Color(0xFFD5DDD7), thickness = 1.dp)

                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tr("رقم الفاتورة", "FACTURE"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = ReceiptInk)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(receipt.invoice.invoiceNumber, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black), color = ReceiptInk)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tr("التاريخ", "Date"), style = MaterialTheme.typography.labelSmall, color = ReceiptMuted)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(receipt.invoice.invoiceDate, style = MaterialTheme.typography.labelSmall, color = ReceiptMuted)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tr("الدفع", "Paiement"), style = MaterialTheme.typography.labelSmall, color = ReceiptMuted)
                        Text(InvoicePdfExporter.paymentMethodLabel(receipt.invoice.paymentMethod), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = ReceiptInk)
                    }
                }

                if (customer != null) {
                    HorizontalDivider(color = Color(0xFFD5DDD7), thickness = 1.dp)
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(customer.name, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = ReceiptInk)
                        val addr = listOfNotNull(customer.address, customer.city).joinToString(" - ")
                        if (addr.isNotBlank()) Text(addr, style = MaterialTheme.typography.labelSmall, color = ReceiptMuted, textAlign = TextAlign.Center)
                        if (!customer.phone.isNullOrBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(customer.phone, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = ReceiptInk)
                            }
                        }
                    }
                }

                if (receipt.invoice.status == "cancelled") {
                    ErpStatusBadge(
                        text = tr("فاتورة ملغاة", "ANNULÉE"),
                        containerColor = AlertRedSoft,
                        contentColor = AlertRed
                    )
                }

                HorizontalDivider(color = Color(0xFF9AA79E), thickness = 1.dp)

                // Items header
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(tr("المنتج", "QTE × ARTICLE"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = ReceiptInk, modifier = Modifier.weight(1f))
                    Text(tr("المجموع", "TOTAL"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = ReceiptInk)
                }

                receipt.items.forEach { item ->
                    val prod = productsMap[item.productId]
                    val name = if (lang == AppLang.FR) (prod?.nameFr ?: "Produit") else (prod?.nameAr ?: prod?.nameFr ?: "منتج")
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text(
                                text = "${FormatUtils.formatQty(item.quantity)} × $name",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = ReceiptInk,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "P.U: ${FormatUtils.formatDh(item.unitPriceDh)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = ReceiptMuted
                                )
                            }
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = FormatUtils.formatDh(item.lineTotalDh),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                                color = ReceiptInk
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFF9AA79E), thickness = 1.dp)

                ReceiptLine(tr("المجموع الفرعي", "Sous-total"), FormatUtils.formatDh(receipt.invoice.subtotalDh), false)
                if (receipt.invoice.discountDh > 0.0) {
                    ReceiptLine(tr("الخصم", "Remise"), "-${FormatUtils.formatDh(receipt.invoice.discountDh)}", false)
                }
                if (receipt.invoice.extraExpenseDh > 0.0) {
                    ReceiptLine(tr("مصاريف إضافية", "Frais suppl."), "+${FormatUtils.formatDh(receipt.invoice.extraExpenseDh)}", false)
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = palette.soft,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tr("المبلغ الواجب أداؤه", "TOTAL À PAYER"),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                            color = palette.primary
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                FormatUtils.formatDh(receipt.invoice.totalDh),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black, fontSize = 18.sp),
                                color = palette.primary
                            )
                        }
                    }
                }

                ReceiptLine(tr("المدفوع", "Payé"), FormatUtils.formatDh(receipt.invoice.paidDh), false)
                if (remaining > 0.009) {
                    ReceiptLine(tr("الباقي", "Reste dû"), FormatUtils.formatDh(remaining), true)
                }

                HorizontalDivider(color = Color(0xFFD5DDD7), thickness = 1.dp)
                Text(
                    text = company.footer,
                    style = MaterialTheme.typography.labelSmall,
                    color = ReceiptMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun StandardA4PreviewCard(
    company: CompanyInvoiceInfo,
    receipt: ReceiptPreviewState,
    customer: CustomerEntity?,
    productsMap: Map<Long, ProductEntity>,
    lang: AppLang
) {
    val palette = LocalBrandPalette.current
    val remaining = (receipt.invoice.totalDh - receipt.invoice.paidDh).coerceAtLeast(0.0)

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, BorderStrong),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Green corporate stripe
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(palette.primary)
            )
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        AllouBrandLogo(height = 38.dp)
                        Text(company.name, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black), color = TextPrimary)
                        if (company.address.isNotBlank()) Text(company.address, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        if (company.phone.isNotBlank()) Text(company.phone, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = tr("فاتورة", "FACTURE"),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                            color = palette.primary
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(receipt.invoice.invoiceNumber, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                            Text(receipt.invoice.invoiceDate, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Text(
                            text = "${InvoicePdfExporter.paymentMethodLabel(receipt.invoice.paymentMethod)} • ${receipt.invoice.saleMode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                // Customer box
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SurfaceMuted,
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(tr("فاتورة موجهة إلى", "FACTURÉ À"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = palette.primary)
                        Text(customer?.name ?: receipt.customerName, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = TextPrimary)
                        val info = listOfNotNull(customer?.address, customer?.city, customer?.phone).joinToString(" • ")
                        if (info.isNotBlank()) Text(info, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }

                // Product table header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.primary)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(tr("المنتج", "Produit"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White, modifier = Modifier.weight(2f))
                    Text(tr("ك", "Qté"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(0.6f))
                    Text(tr("السعر", "P.U"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                    Text(tr("المجموع", "Total"), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                }

                receipt.items.forEachIndexed { idx, item ->
                    val prod = productsMap[item.productId]
                    val name = if (lang == AppLang.FR) (prod?.nameFr ?: "Produit") else (prod?.nameAr ?: prod?.nameFr ?: "منتج")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (idx % 2 == 1) SurfaceMuted else Color.Transparent)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(name, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(2f))
                        Text(FormatUtils.formatQty(item.quantity), style = MaterialTheme.typography.labelSmall, color = TextPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.6f))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(String.format(Locale.US, "%.2f", item.unitPriceDh), style = MaterialTheme.typography.labelSmall, color = TextSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(String.format(Locale.US, "%.2f", item.lineTotalDh), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = TextPrimary, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                        }
                    }
                    HorizontalDivider(color = BorderHairline, thickness = 0.6.dp)
                }

                // Totals summary right-aligned box
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SurfaceMuted,
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.widthIn(min = 180.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            ReceiptLine(tr("المجموع الفرعي", "Sous-total"), FormatUtils.formatDh(receipt.invoice.subtotalDh), false)
                            if (receipt.invoice.discountDh > 0) ReceiptLine(tr("الخصم", "Remise"), "-${FormatUtils.formatDh(receipt.invoice.discountDh)}", false)
                            if (receipt.invoice.extraExpenseDh > 0) ReceiptLine(tr("مصاريف", "Frais"), "+${FormatUtils.formatDh(receipt.invoice.extraExpenseDh)}", false)
                            HorizontalDivider(color = BorderStrong, thickness = 0.8.dp)
                            ReceiptLine(tr("الإجمالي", "TOTAL TTC"), FormatUtils.formatDh(receipt.invoice.totalDh), true, valueColor = palette.primary)
                            if (remaining > 0.009) ReceiptLine(tr("الباقي", "Reste dû"), FormatUtils.formatDh(remaining), true, valueColor = AlertRed)
                        }
                    }
                }

                // Signature & Stamp area preview
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .border(1.dp, BorderHairline, RoundedCornerShape(6.dp))
                            .padding(6.dp)
                    ) {
                        Text(tr("توقيع الزبون", "Signature client"), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .border(1.dp, BorderHairline, RoundedCornerShape(6.dp))
                            .padding(6.dp)
                    ) {
                        Text(tr("ختم وتوقيع الشركة", "Cachet & Signature"), style = MaterialTheme.typography.labelSmall, color = TextMuted)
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
    valueColor: Color = ReceiptInk
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal),
            color = if (bold) TextPrimary else ReceiptMuted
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
