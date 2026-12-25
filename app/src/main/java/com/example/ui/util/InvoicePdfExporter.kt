package com.example.ui.util

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.local.CustomerEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.ProductEntity
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.ceil

enum class InvoiceFormat { THERMAL_80MM, A4 }

enum class DocumentType { INVOICE, DELIVERY_NOTE }

data class CompanyInvoiceInfo(
    val name: String = "ALLOU FOOD",
    val address: String = "Tanger, Maroc",
    val phone: String = "",
    val email: String = "",
    val ice: String = "",
    val footer: String = "Merci pour votre confiance en ALLOU FOOD",
    val taxRatePercent: Double = 0.0
)

/**
 * Planned page slices for the corporate A4 PDF so total page count ("Page X / N")
 * is known accurately before page 1 is finalized.
 */
internal data class A4PaginationPlan(
    val itemRanges: List<IntRange>,
    val totalsOnSeparatePage: Boolean
) {
    val totalPages: Int get() = itemRanges.size + if (totalsOnSeparatePage) 1 else 0
}

object InvoicePdfExporter {

    // A4 4-column table ratios (sum strictly equals 1.00)
    internal const val A4_COL_DESC_RATIO = 0.48f
    internal const val A4_COL_QTY_RATIO = 0.13f
    internal const val A4_COL_PU_RATIO = 0.20f
    internal const val A4_COL_TOT_RATIO = 0.19f

    // Corporate A4 Palette (dark navy blue headers & grey-blue hairline borders)
    private val corporateNavy = Color.parseColor("#1B365D")
    private val navySoftBg = Color.parseColor("#F1F5F9")
    private val zebraRowBg = Color.parseColor("#F8FAFC")
    private val gridBorder = Color.parseColor("#CBD5E1")
    private val inkDark = Color.parseColor("#0F172A")
    private val inkMuted = Color.parseColor("#475569")

    // Semantic Status & Brand Accents
    private val brandGreen = Color.parseColor("#147A31")
    private val alertRed = Color.parseColor("#B91C1C")

    private val arabicRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")

    internal fun containsArabic(text: String): Boolean = arabicRegex.containsMatchIn(text)

    /**
     * Computes included VAT ONLY when a positive tax rate is explicitly configured in Settings.
     * Never modifies or invents invoice totals (Total TTC always equals saved invoice.totalDh).
     */
    internal fun calculateIncludedVatDh(totalDh: Double, taxRatePercent: Double): Double? {
        if (taxRatePercent <= 0.001 || totalDh <= 0.001) return null
        val netHt = totalDh / (1.0 + taxRatePercent / 100.0)
        return (totalDh - netHt).coerceAtLeast(0.0)
    }

    internal fun calculateAmountHtDh(totalDh: Double, taxRatePercent: Double): Double? {
        val vat = calculateIncludedVatDh(totalDh, taxRatePercent) ?: return null
        return (totalDh - vat).coerceAtLeast(0.0)
    }

    /**
     * Pure Kotlin A4 pagination planner so every page prints accurate "Page X / N" numbering
     * and the totals + signature/stamp block never overlap item rows.
     */
    internal fun planA4Pagination(
        rowHeightsPt: List<Float>,
        firstPageAvailablePt: Float,
        continuationAvailablePt: Float,
        summaryBlockHeightPt: Float
    ): A4PaginationPlan {
        if (rowHeightsPt.isEmpty()) {
            return A4PaginationPlan(
                itemRanges = listOf(IntRange.EMPTY),
                totalsOnSeparatePage = summaryBlockHeightPt > firstPageAvailablePt
            )
        }
        val ranges = mutableListOf<IntRange>()
        var pageStart = 0
        var usedHeight = 0f
        var pageCap = firstPageAvailablePt

        for (i in rowHeightsPt.indices) {
            val h = rowHeightsPt[i]
            if (i > pageStart && usedHeight + h > pageCap) {
                ranges.add(pageStart until i)
                pageStart = i
                usedHeight = h
                pageCap = continuationAvailablePt
            } else {
                usedHeight += h
            }
        }
        ranges.add(pageStart until rowHeightsPt.size)
        val totalsOnSeparatePage = usedHeight + summaryBlockHeightPt > pageCap
        return A4PaginationPlan(ranges, totalsOnSeparatePage)
    }

    private fun loadLogoBitmap(context: Context): Bitmap? {
        return runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.logo_allou_food_final)
        }.getOrNull()
    }

    internal fun buildStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        widthPx: Int,
        align: Layout.Alignment = if (containsArabic(text.toString())) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        val safeWidth = widthPx.coerceAtLeast(16)
        val direction = if (containsArabic(text.toString())) {
            TextDirectionHeuristics.RTL
        } else {
            TextDirectionHeuristics.FIRSTSTRONG_LTR
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(align)
            .setTextDirection(direction)
            .setLineSpacing(1.5f, 1.05f)
            .setIncludePad(false)
            .build()
    }

    internal fun calculateThermalHeightPt(
        itemCount: Int,
        hasCustomer: Boolean,
        isCancelled: Boolean,
        hasDiscount: Boolean,
        hasExtraExpense: Boolean
    ): Int {
        val headerHeight = 148
        val metaHeight = (if (hasCustomer) 104 else 66) + (if (isCancelled) 18 else 0)
        val itemsHeight = (itemCount * 32).coerceAtLeast(32) + 36
        val totalsHeight = 136 + (if (hasDiscount) 16 else 0) + (if (hasExtraExpense) 16 else 0)
        val footerHeight = 82
        return (headerHeight + metaHeight + itemsHeight + totalsHeight + footerHeight).coerceAtLeast(400)
    }

    internal fun documentTitleFr(documentType: DocumentType): String = when (documentType) {
        DocumentType.INVOICE -> "FACTURE"
        DocumentType.DELIVERY_NOTE -> "BON DE LIVRAISON"
    }

    internal fun documentTitleAr(documentType: DocumentType): String = when (documentType) {
        DocumentType.INVOICE -> "فاتورة"
        DocumentType.DELIVERY_NOTE -> "وصل تسليم"
    }

    internal fun documentNumberLabelFr(documentType: DocumentType): String = when (documentType) {
        DocumentType.INVOICE -> "FACTURE N°"
        DocumentType.DELIVERY_NOTE -> "BON DE LIVRAISON N°"
    }

    internal fun recipientHeaderFr(documentType: DocumentType): String = when (documentType) {
        DocumentType.INVOICE -> "FACTURÉ À / CLIENT"
        DocumentType.DELIVERY_NOTE -> "LIVRÉ À / DESTINATAIRE"
    }

    internal fun paymentStatusLabelFr(invoice: InvoiceEntity): String {
        val rem = (invoice.totalDh - invoice.paidDh).coerceAtLeast(0.0)
        return when {
            invoice.status == "cancelled" -> "ANNULÉE"
            rem <= 0.009 -> "PAYÉE"
            invoice.paidDh > 0.009 -> "PAIEMENT PARTIEL"
            else -> "CRÉDIT / IMPAYÉ"
        }
    }

    internal fun thermalPdfFileName(
        invoiceNumber: String,
        documentType: DocumentType = DocumentType.INVOICE
    ): String {
        val prefix = if (documentType == DocumentType.DELIVERY_NOTE) "ALLOU_BL_80mm_" else "ALLOU_80mm_"
        return "$prefix${FormatUtils.sanitizeFileName(invoiceNumber)}.pdf"
    }

    internal fun a4PdfFileName(
        invoiceNumber: String,
        documentType: DocumentType = DocumentType.INVOICE
    ): String {
        val prefix = if (documentType == DocumentType.DELIVERY_NOTE) "ALLOU_BL_A4_" else "ALLOU_A4_"
        return "$prefix${FormatUtils.sanitizeFileName(invoiceNumber)}.pdf"
    }

    private fun buildCompanyContactFooterLine(company: CompanyInvoiceInfo): String {
        return buildList {
            if (company.name.isNotBlank()) add(company.name)
            if (company.address.isNotBlank()) add(company.address)
            if (company.phone.isNotBlank()) add("Tél : ${company.phone}")
            if (company.email.isNotBlank()) add(company.email)
            if (company.ice.isNotBlank()) add("ICE : ${company.ice}")
        }.joinToString("  •  ")
    }

    private fun drawTextLayout(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun itemDisplayName(product: ProductEntity?, fallbackId: Long): String {
        val fr = product?.nameFr?.trim().orEmpty()
        val ar = product?.nameAr?.trim().orEmpty()
        return when {
            fr.isNotBlank() && ar.isNotBlank() && !fr.equals(ar, ignoreCase = true) -> fr
            fr.isNotBlank() -> fr
            ar.isNotBlank() -> ar
            else -> "Produit #$fallbackId"
        }
    }

    /**
     * Generates a dedicated 80mm thermal PDF roll receipt (227 PDF points wide) with dynamic
     * height measured from wrapped StaticLayout blocks so long Arabic or French product names
     * never clip or overlap monetary totals.
     */
    fun generateThermal80mmPdf(
        context: Context,
        company: CompanyInvoiceInfo,
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity>,
        productsMap: Map<Long, ProductEntity>,
        customer: CustomerEntity?,
        documentType: DocumentType = DocumentType.INVOICE
    ): File {
        val widthPt = 227
        val margin = 10f
        val contentWidth = (widthPt - margin * 2).toInt()
        val isDeliveryNote = documentType == DocumentType.DELIVERY_NOTE
        val includedVat = calculateIncludedVatDh(invoice.totalDh, company.taxRatePercent)
        val remaining = (invoice.totalDh - invoice.paidDh).coerceAtLeast(0.0)

        val logoBmp = loadLogoBitmap(context)
        val logoHeight = logoBmp?.let { bmp ->
            val maxW = 108f
            val ratio = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
            (maxW * ratio).coerceAtMost(56f)
        } ?: 0f

        val itemNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 7.4f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtleWrapPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 6.5f
            typeface = Typeface.DEFAULT
        }
        val footerWrapPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 6.2f
            typeface = Typeface.DEFAULT
        }

        val itemLayouts = items.map { item ->
            val name = itemDisplayName(productsMap[item.productId], item.productId)
            buildStaticLayout(name, itemNamePaint, contentWidth)
        }
        val companyAddrLayout = company.address.takeIf { it.isNotBlank() }?.let {
            buildStaticLayout(it, subtleWrapPaint, contentWidth, Layout.Alignment.ALIGN_CENTER)
        }
        val customerAddrText = listOfNotNull(customer?.address, customer?.city)
            .filter { it.isNotBlank() }
            .joinToString(" - ")
        val customerAddrLayout = customerAddrText.takeIf { it.isNotBlank() }?.let {
            buildStaticLayout(it, subtleWrapPaint, contentWidth)
        }
        val footerLayout = company.footer.takeIf { it.isNotBlank() }?.let {
            buildStaticLayout(it, footerWrapPaint, contentWidth, Layout.Alignment.ALIGN_CENTER)
        }

        // Exact vertical measurement so nothing is clipped
        var calcH = 12f
        if (logoBmp != null) calcH += logoHeight + 6f
        calcH += 13f // company name
        companyAddrLayout?.let { calcH += it.height + 3f }
        if (company.phone.isNotBlank()) calcH += 9f
        if (company.email.isNotBlank()) calcH += 9f
        if (company.ice.isNotBlank()) calcH += 9f
        calcH += 10f // divider
        calcH += 28.5f // document title banner
        calcH += 11f + 9.5f + 9.5f + 9.5f + 10.5f // N°, date, mode, paiement, statut
        if (customer != null) {
            calcH += 10f + 10f
            customerAddrLayout?.let { calcH += it.height + 3f }
            if (!customer.phone.isNullOrBlank()) calcH += 9f
        }
        calcH += 12f + 14f // items divider + header
        itemLayouts.forEach { layout ->
            calcH += layout.height + 14f
        }
        calcH += 10f // divider before totals
        calcH += 12f // subtotal
        if (invoice.discountDh > 0.005) calcH += 12f
        if (invoice.extraExpenseDh > 0.005) calcH += 12f
        if (includedVat != null) calcH += 12f
        calcH += 29f // total bar
        calcH += 12f // paid
        if (remaining > 0.009) calcH += 14f
        if (isDeliveryNote) calcH += 38f
        calcH += 12f // bottom divider
        footerLayout?.let { calcH += it.height + 4f }
        calcH += 12f // contact footer
        val totalHeight = ceil(calcH + 10f).toInt().coerceAtLeast(360)

        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(widthPt, totalHeight, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                strokeWidth = 0.7f
                pathEffect = DashPathEffect(floatArrayOf(2.8f, 2.2f), 0f)
            }

            var y = 12f

            // Original ALLOU FOOD Logo centered
            logoBmp?.let { bmp ->
                val maxW = 108f
                val ratio = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
                val h = (maxW * ratio).coerceAtMost(56f)
                val w = h / ratio
                val dst = RectF((widthPt - w) / 2f, y, (widthPt + w) / 2f, y + h)
                canvas.drawBitmap(bmp, null, dst, paint)
                y += h + 6f
            }

            // Company identity centered (strictly real Settings values)
            paint.textAlign = Paint.Align.CENTER
            paint.color = inkDark
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 9.5f
            canvas.drawText(company.name, widthPt / 2f, y + 7f, paint)
            y += 12f

            companyAddrLayout?.let {
                drawTextLayout(canvas, it, margin, y)
                y += it.height + 2.5f
            }
            paint.typeface = Typeface.DEFAULT
            paint.textSize = 6.5f
            paint.color = inkMuted
            if (company.phone.isNotBlank()) {
                canvas.drawText("Tél : ${company.phone}", widthPt / 2f, y + 6f, paint)
                y += 9f
            }
            if (company.email.isNotBlank()) {
                canvas.drawText(company.email, widthPt / 2f, y + 6f, paint)
                y += 9f
            }
            if (company.ice.isNotBlank()) {
                canvas.drawText("ICE : ${company.ice}", widthPt / 2f, y + 6f, paint)
                y += 9f
            }

            y += 3f
            canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
            y += 5f

            // Dedicated document header band (FACTURE vs BON DE LIVRAISON) with subtle green bottom accent
            val titleBand = RectF(margin, y, widthPt - margin, y + 16.5f)
            paint.color = corporateNavy
            canvas.drawRoundRect(titleBand, 2.5f, 2.5f, paint)
            paint.color = brandGreen
            canvas.drawRect(margin + 2f, y + 15f, widthPt - margin - 2f, y + 17f, paint)
            paint.textAlign = Paint.Align.CENTER
            paint.color = Color.WHITE
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 8.0f
            canvas.drawText(documentTitleFr(documentType), widthPt / 2f, y + 11.0f, paint)
            y += 28.5f

            // Metadata rows
            fun drawMetaPair(label: String, value: String, boldValue: Boolean = false, valColor: Int = inkDark) {
                paint.textAlign = Paint.Align.LEFT
                paint.typeface = Typeface.DEFAULT
                paint.textSize = 6.5f
                paint.color = inkMuted
                canvas.drawText(label, margin, y, paint)
                paint.textAlign = Paint.Align.RIGHT
                paint.typeface = if (boldValue) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
                paint.color = valColor
                canvas.drawText(value, widthPt - margin, y, paint)
                y += 9.2f
            }

            drawMetaPair("N° :", invoice.invoiceNumber, boldValue = true)
            drawMetaPair("Date :", invoice.invoiceDate)
            drawMetaPair("Mode :", if (invoice.saleMode == "retail") "Détail" else "Gros")
            drawMetaPair("Paiement :", paymentMethodLabel(invoice.paymentMethod))

            // Small, bold, elegant payment-status label (no loud/yellow banner)
            val statusLabel = paymentStatusLabelFr(invoice)
            val statusColor = when {
                invoice.status == "cancelled" -> alertRed
                remaining <= 0.009 -> brandGreen
                invoice.paidDh > 0.009 -> corporateNavy
                else -> alertRed
            }
            drawMetaPair("Statut :", statusLabel, boldValue = true, valColor = statusColor)

            // Customer block
            if (customer != null) {
                canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
                y += 8f
                paint.textAlign = Paint.Align.LEFT
                paint.color = corporateNavy
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 6.6f
                val custTag = if (isDeliveryNote) "LIVRÉ À :" else "CLIENT :"
                canvas.drawText("$custTag ${customer.name}", margin, y, paint)
                y += 9f
                customerAddrLayout?.let {
                    drawTextLayout(canvas, it, margin, y - 5f)
                    y += it.height + 2f
                }
                if (!customer.phone.isNullOrBlank()) {
                    paint.color = inkMuted
                    paint.typeface = Typeface.DEFAULT
                    paint.textSize = 6.5f
                    canvas.drawText("Tél : ${customer.phone}", margin, y, paint)
                    y += 8f
                }
            }

            y += 2f
            canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
            y += 9f

            // Table header
            paint.color = inkDark
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 6.6f
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText("DÉSIGNATION", margin, y, paint)
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText("TOTAL DH", widthPt - margin, y, paint)
            y += 4f
            canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
            y += 6f

            // Items (full wrapped names, separate aligned qty × price / line total row)
            items.forEachIndexed { idx, item ->
                val layout = itemLayouts[idx]
                drawTextLayout(canvas, layout, margin, y)
                y += layout.height + 2f

                paint.textAlign = Paint.Align.LEFT
                paint.color = inkMuted
                paint.typeface = Typeface.DEFAULT
                paint.textSize = 6.6f
                val qtyStr = FormatUtils.formatQty(item.quantity)
                val puStr = String.format(Locale.US, "%.2f", item.unitPriceDh)
                canvas.drawText("  $qtyStr × $puStr DH", margin, y + 6f, paint)

                paint.textAlign = Paint.Align.RIGHT
                paint.color = inkDark
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 7.2f
                canvas.drawText(String.format(Locale.US, "%.2f DH", item.lineTotalDh), widthPt - margin, y + 6f, paint)
                y += 12f
            }

            canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
            y += 9f

            fun drawTotalLine(label: String, value: String, bold: Boolean = false, size: Float = 7.1f, valColor: Int = inkDark) {
                paint.typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
                paint.textSize = size
                paint.color = if (bold) inkDark else inkMuted
                paint.textAlign = Paint.Align.LEFT
                canvas.drawText(label, margin, y, paint)
                paint.textAlign = Paint.Align.RIGHT
                paint.color = valColor
                canvas.drawText(value, widthPt - margin, y, paint)
                y += size + 4.5f
            }

            drawTotalLine("Sous-total :", FormatUtils.formatDh(invoice.subtotalDh))
            if (invoice.discountDh > 0.005) {
                drawTotalLine("Remise :", "-${FormatUtils.formatDh(invoice.discountDh)}")
            }
            if (invoice.extraExpenseDh > 0.005) {
                drawTotalLine("Frais suppl. :", "+${FormatUtils.formatDh(invoice.extraExpenseDh)}")
            }
            if (includedVat != null) {
                drawTotalLine(
                    "TVA incluse (${FormatUtils.formatQty(company.taxRatePercent)}%) :",
                    FormatUtils.formatDh(includedVat)
                )
            }

            y += 1f
            val totalBox = RectF(margin, y - 4f, widthPt - margin, y + 18f)
            paint.color = corporateNavy
            canvas.drawRoundRect(totalBox, 3f, 3f, paint)
            paint.color = brandGreen
            canvas.drawRect(margin + 2f, y + 16f, widthPt - margin - 2f, y + 18f, paint)
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 8.4f
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText(
                if (isDeliveryNote) "TOTAL LIVRAISON :" else "TOTAL TTC :",
                margin + 5f,
                y + 10.0f,
                paint
            )
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText(FormatUtils.formatDh(invoice.totalDh), widthPt - margin - 5f, y + 10.0f, paint)
            y += 29f

            drawTotalLine("Montant payé :", FormatUtils.formatDh(invoice.paidDh), size = 6.9f)
            if (remaining > 0.009) {
                drawTotalLine(
                    if (isDeliveryNote) "Reste à encaisser :" else "Reste dû :",
                    FormatUtils.formatDh(remaining),
                    bold = true,
                    size = 7.4f,
                    valColor = alertRed
                )
            }

            if (isDeliveryNote) {
                y += 4f
                paint.textAlign = Paint.Align.LEFT
                paint.color = inkMuted
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 6.6f
                canvas.drawText("Signature destinataire :", margin, y, paint)
                y += 20f
                canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
                y += 5f
            }

            y += 4f
            canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
            y += 8f

            footerLayout?.let {
                drawTextLayout(canvas, it, margin, y)
                y += it.height + 3f
            }
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.DEFAULT
            paint.color = inkMuted
            paint.textSize = 5.9f
            val compactContact = listOfNotNull(
                company.name.takeIf { it.isNotBlank() },
                company.phone.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            if (compactContact.isNotBlank()) {
                canvas.drawText(compactContact, widthPt / 2f, y + 5f, paint)
            }

            doc.finishPage(page)
            val outDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(outDir, thermalPdfFileName(invoice.invoiceNumber, documentType))
            FileOutputStream(file).use { doc.writeTo(it) }
            return file
        } finally {
            doc.close()
        }
    }

    /**
     * Generates a corporate wholesale-distribution A4 PDF invoice or delivery note (595 x 842 pt):
     * - Large FACTURE / BON DE LIVRAISON title top-left in dark navy blue
     * - Unmodified ALLOU FOOD logo top-right with company & legal details beneath
     * - Bordered customer info panel & separate invoice details panel
     * - 4-column table (Désignation | Quantité | Prix unitaire | Total) with dark navy header
     *   and thin grey-blue borders
     * - Bottom-right financial summary (optional VAT ONLY if configured in Settings)
     * - Bottom-left signature & company stamp boxes
     * - Professional footer with actual company contacts & exact "Page X / N" numbering
     */
    fun generateA4Pdf(
        context: Context,
        company: CompanyInvoiceInfo,
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity>,
        productsMap: Map<Long, ProductEntity>,
        customer: CustomerEntity?,
        documentType: DocumentType = DocumentType.INVOICE
    ): File {
        val pageW = 595
        val pageH = 842
        val margin = 36f
        val contentW = pageW - margin * 2 // 523pt
        val isDeliveryNote = documentType == DocumentType.DELIVERY_NOTE
        val remaining = (invoice.totalDh - invoice.paidDh).coerceAtLeast(0.0)
        val includedVat = calculateIncludedVatDh(invoice.totalDh, company.taxRatePercent)

        // Exact 4-column boundaries: Désignation (0.48) | Quantité (0.13) | Prix unitaire (0.20) | Total (0.19)
        val colDescX = margin
        val colDescW = contentW * A4_COL_DESC_RATIO
        val colQtyX = colDescX + colDescW
        val colQtyW = contentW * A4_COL_QTY_RATIO
        val colPuX = colQtyX + colQtyW
        val colPuW = contentW * A4_COL_PU_RATIO
        val colTotX = colPuX + colPuW
        val colTotW = contentW - (colDescW + colQtyW + colPuW) // 0.19f

        val logoBmp = loadLogoBitmap(context)

        val itemTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 9.0f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val itemSkuPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 7.4f
            typeface = Typeface.DEFAULT
        }

        // Measure every item row before starting pages so pagination & "Page X / N" are exact
        val rowLayouts = items.map { item ->
            val prod = productsMap[item.productId]
            val name = itemDisplayName(prod, item.productId)
            val layout = buildStaticLayout(name, itemTextPaint, (colDescW - 14f).toInt())
            val skuText = prod?.sku?.takeIf { it.isNotBlank() }
            val extraSkuH = if (skuText != null) 11f else 0f
            val rowH = maxOf(26f, layout.height + 12f + extraSkuH)
            Triple(layout, skuText, rowH)
        }

        val summaryExtraRows =
            (if (invoice.discountDh > 0.005) 1 else 0) +
                (if (invoice.extraExpenseDh > 0.005) 1 else 0) +
                (if (includedVat != null) 1 else 0)
        val summaryBlockHeight = 148f + summaryExtraRows * 18f

        val headerBottomPage1 = 286f // top header + divider + bordered customer/meta panels + table header
        val footerReservedH = 58f
        val contHeaderBottom = 86f // continuation header + table header

        val firstPageAvail = (pageH - footerReservedH) - headerBottomPage1
        val contPageAvail = (pageH - footerReservedH) - contHeaderBottom
        val plan = planA4Pagination(
            rowHeightsPt = rowLayouts.map { it.third },
            firstPageAvailablePt = firstPageAvail,
            continuationAvailablePt = contPageAvail,
            summaryBlockHeightPt = summaryBlockHeight
        )
        val totalPages = plan.totalPages.coerceAtLeast(1)

        val doc = PdfDocument()
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            fun drawA4Footer(canvas: Canvas, pageNum: Int) {
                val fy = pageH - 44f
                paint.style = Paint.Style.STROKE
                paint.color = gridBorder
                paint.strokeWidth = 0.8f
                canvas.drawLine(margin, fy, pageW - margin, fy, paint)
                paint.style = Paint.Style.FILL

                paint.textAlign = Paint.Align.CENTER
                paint.color = inkMuted
                paint.typeface = Typeface.DEFAULT
                paint.textSize = 7.4f
                val contactLine = buildCompanyContactFooterLine(company)
                if (contactLine.isNotBlank()) {
                    canvas.drawText(contactLine, pageW / 2f, fy + 13f, paint)
                }
                if (company.footer.isNotBlank()) {
                    paint.textSize = 7.2f
                    canvas.drawText(company.footer.take(96), pageW / 2f, fy + 24f, paint)
                }

                paint.textAlign = Paint.Align.RIGHT
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 7.6f
                paint.color = corporateNavy
                canvas.drawText("Page $pageNum / $totalPages", pageW - margin, fy + 24f, paint)
            }

            fun drawTableHeader(canvas: Canvas, topY: Float): Float {
                val headerH = 26f
                paint.style = Paint.Style.FILL
                paint.color = corporateNavy
                canvas.drawRect(margin, topY, pageW - margin, topY + headerH, paint)

                paint.style = Paint.Style.STROKE
                paint.color = corporateNavy
                paint.strokeWidth = 0.8f
                canvas.drawRect(margin, topY, pageW - margin, topY + headerH, paint)
                paint.style = Paint.Style.FILL

                paint.color = Color.WHITE
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 7.8f
                paint.textAlign = Paint.Align.LEFT
                canvas.drawText("DÉSIGNATION", colDescX + 8f, topY + 16.2f, paint)
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText("QTÉ", colQtyX + colQtyW / 2f, topY + 16.2f, paint)
                paint.textAlign = Paint.Align.RIGHT
                canvas.drawText("P.U", colPuX + colPuW - 8f, topY + 16.2f, paint)
                canvas.drawText("TOTAL", colTotX + colTotW - 8f, topY + 16.2f, paint)
                return topY + headerH
            }

            fun drawItemRow(canvas: Canvas, idx: Int, item: InvoiceItemEntity, rowY: Float): Float {
                val (nameLayout, skuText, rowH) = rowLayouts[idx]
                if (idx % 2 == 1) {
                    paint.style = Paint.Style.FILL
                    paint.color = zebraRowBg
                    canvas.drawRect(margin, rowY, pageW - margin, rowY + rowH, paint)
                }

                // Thin grey-blue outer border + column dividers
                paint.style = Paint.Style.STROKE
                paint.color = gridBorder
                paint.strokeWidth = 0.65f
                canvas.drawRect(margin, rowY, pageW - margin, rowY + rowH, paint)
                canvas.drawLine(colQtyX, rowY, colQtyX, rowY + rowH, paint)
                canvas.drawLine(colPuX, rowY, colPuX, rowY + rowH, paint)
                canvas.drawLine(colTotX, rowY, colTotX, rowY + rowH, paint)
                paint.style = Paint.Style.FILL

                // Designation (wrapped multi-line, RTL/LTR aware)
                val descTop = rowY + 6f
                drawTextLayout(canvas, nameLayout, colDescX + 8f, descTop)
                if (skuText != null) {
                    canvas.drawText("Réf: $skuText", colDescX + 8f, descTop + nameLayout.height + 8.5f, itemSkuPaint)
                }

                // Qty, Unit Price, Line Total vertically centered
                val midTextY = rowY + (rowH / 2f) + 3f
                paint.color = inkDark
                paint.textSize = 8.8f
                paint.typeface = Typeface.DEFAULT
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText(FormatUtils.formatQty(item.quantity), colQtyX + colQtyW / 2f, midTextY, paint)

                paint.textAlign = Paint.Align.RIGHT
                canvas.drawText(String.format(Locale.US, "%.2f", item.unitPriceDh), colPuX + colPuW - 8f, midTextY, paint)

                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText(String.format(Locale.US, "%.2f", item.lineTotalDh), colTotX + colTotW - 8f, midTextY, paint)
                return rowY + rowH
            }

            fun drawFirstPageHeader(canvas: Canvas): Float {
                // Dual-tone top corporate rule: Navy + crisp ALLOU green accent
                paint.color = corporateNavy
                canvas.drawRect(0f, 0f, pageW * 0.72f, 4.5f, paint)
                paint.color = brandGreen
                canvas.drawRect(pageW * 0.72f, 0f, pageW.toFloat(), 4.5f, paint)

                // TOP LEFT: Crisp corporate FACTURE / BON DE LIVRAISON title + number + date + small bold status label
                paint.textAlign = Paint.Align.LEFT
                paint.color = corporateNavy
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = if (isDeliveryNote) 19f else 24f
                canvas.drawText(documentTitleFr(documentType), margin, 48f, paint)

                paint.color = inkDark
                paint.textSize = 9.4f
                canvas.drawText("N° ${invoice.invoiceNumber}", margin, 67f, paint)

                paint.typeface = Typeface.DEFAULT
                paint.color = inkMuted
                paint.textSize = 8.2f
                canvas.drawText("Date : ${invoice.invoiceDate}", margin, 81f, paint)

                // Small, bold, elegant payment-status label (NO yellow banner!)
                val statusText = paymentStatusLabelFr(invoice)
                val statusColor = when {
                    invoice.status == "cancelled" -> alertRed
                    remaining <= 0.009 -> brandGreen
                    invoice.paidDh > 0.009 -> corporateNavy
                    else -> alertRed
                }
                paint.color = statusColor
                canvas.drawCircle(margin + 3.2f, 95.5f, 2.8f, paint)
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 7.4f
                canvas.drawText(statusText, margin + 10f, 98.2f, paint)

                // TOP RIGHT: Unmodified ALLOU FOOD logo + company name & legal details beneath
                var ry = 22f
                logoBmp?.let { bmp ->
                    val maxW = 132f
                    val ratio = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
                    val h = (maxW * ratio).coerceAtMost(48f)
                    val w = h / ratio
                    canvas.drawBitmap(bmp, null, RectF(pageW - margin - w, ry, pageW - margin, ry + h), paint)
                    ry += h + 5f
                }

                paint.textAlign = Paint.Align.RIGHT
                paint.color = inkDark
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 9.5f
                canvas.drawText(company.name, pageW - margin, ry + 7f, paint)
                ry += 14.5f

                paint.typeface = Typeface.DEFAULT
                paint.textSize = 7.6f
                paint.color = inkMuted
                if (company.address.isNotBlank()) {
                    canvas.drawText(company.address, pageW - margin, ry + 4.5f, paint); ry += 10.5f
                }
                if (company.phone.isNotBlank()) {
                    canvas.drawText("Tél : ${company.phone}", pageW - margin, ry + 4.5f, paint); ry += 10.5f
                }
                if (company.email.isNotBlank()) {
                    canvas.drawText(company.email, pageW - margin, ry + 4.5f, paint); ry += 10.5f
                }
                if (company.ice.isNotBlank()) {
                    canvas.drawText("ICE : ${company.ice}", pageW - margin, ry + 4.5f, paint); ry += 10.5f
                }

                // Elegant dual-accent horizontal separator (Navy + crisp ALLOU green)
                val sepY = maxOf(ry + 10f, 134f)
                paint.color = corporateNavy
                paint.strokeWidth = 1.4f
                canvas.drawLine(margin, sepY, pageW - margin, sepY, paint)
                paint.color = brandGreen
                paint.strokeWidth = 0.8f
                canvas.drawLine(margin, sepY + 2.8f, margin + 88f, sepY + 2.8f, paint)
                paint.color = gridBorder
                paint.strokeWidth = 0.55f
                canvas.drawLine(margin + 88f, sepY + 2.8f, pageW - margin, sepY + 2.8f, paint)

                // Separate Bordered Sections: Customer Details (Left) | Document Details (Right)
                val panelTop = sepY + 16f
                val panelH = 84f
                val gap = 14f
                val leftW = (contentW - gap) * 0.56f
                val rightX = margin + leftW + gap
                val rightW = contentW - leftW - gap

                // Customer Panel
                val leftRect = RectF(margin, panelTop, margin + leftW, panelTop + panelH)
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                canvas.drawRect(leftRect, paint)
                paint.color = navySoftBg
                canvas.drawRect(margin, panelTop, margin + leftW, panelTop + 20f, paint)
                paint.style = Paint.Style.STROKE
                paint.color = gridBorder
                paint.strokeWidth = 0.85f
                canvas.drawRect(leftRect, paint)
                canvas.drawLine(margin, panelTop + 20f, margin + leftW, panelTop + 20f, paint)
                paint.style = Paint.Style.FILL

                paint.textAlign = Paint.Align.LEFT
                paint.color = corporateNavy
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 7.8f
                canvas.drawText(recipientHeaderFr(documentType), margin + 10f, panelTop + 13.5f, paint)

                paint.color = inkDark
                paint.textSize = 10.5f
                canvas.drawText((customer?.name ?: "Client comptoir").take(42), margin + 10f, panelTop + 37f, paint)

                paint.typeface = Typeface.DEFAULT
                paint.color = inkMuted
                paint.textSize = 8.4f
                val custAddr = listOfNotNull(customer?.address, customer?.city).filter { it.isNotBlank() }.joinToString(", ")
                if (custAddr.isNotBlank()) {
                    canvas.drawText(custAddr.take(52), margin + 10f, panelTop + 53f, paint)
                }
                if (!customer?.phone.isNullOrBlank()) {
                    canvas.drawText("Tél : ${customer.phone}", margin + 10f, panelTop + 68f, paint)
                }

                // Invoice Metadata Panel
                val rightRect = RectF(rightX, panelTop, rightX + rightW, panelTop + panelH)
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                canvas.drawRect(rightRect, paint)
                paint.color = navySoftBg
                canvas.drawRect(rightX, panelTop, rightX + rightW, panelTop + 20f, paint)
                paint.style = Paint.Style.STROKE
                paint.color = gridBorder
                paint.strokeWidth = 0.85f
                canvas.drawRect(rightRect, paint)
                canvas.drawLine(rightX, panelTop + 20f, rightX + rightW, panelTop + 20f, paint)
                paint.style = Paint.Style.FILL

                paint.textAlign = Paint.Align.LEFT
                paint.color = corporateNavy
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 7.8f
                canvas.drawText("INFORMATIONS", rightX + 10f, panelTop + 13.5f, paint)

                var my = panelTop + 34f
                fun drawInfoPair(k: String, v: String) {
                    paint.textAlign = Paint.Align.LEFT
                    paint.typeface = Typeface.DEFAULT
                    paint.textSize = 8.0f
                    paint.color = inkMuted
                    canvas.drawText(k, rightX + 10f, my, paint)
                    paint.textAlign = Paint.Align.RIGHT
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    paint.color = inkDark
                    canvas.drawText(v, rightX + rightW - 10f, my, paint)
                    my += 14.5f
                }
                drawInfoPair("Date :", invoice.invoiceDate)
                drawInfoPair("Paiement :", paymentMethodLabel(invoice.paymentMethod))
                drawInfoPair("Type :", if (invoice.saleMode == "retail") "Détail" else "Gros")

                val tableTop = panelTop + panelH + 14f
                return drawTableHeader(canvas, tableTop)
            }

            fun drawContinuationHeader(canvas: Canvas): Float {
                paint.color = corporateNavy
                canvas.drawRect(0f, 0f, pageW.toFloat(), 5f, paint)
                paint.textAlign = Paint.Align.LEFT
                paint.color = corporateNavy
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 10f
                canvas.drawText("${documentNumberLabelFr(documentType)} ${invoice.invoiceNumber} — Suite", margin, 32f, paint)
                paint.textAlign = Paint.Align.RIGHT
                paint.color = inkMuted
                paint.typeface = Typeface.DEFAULT
                paint.textSize = 8.5f
                canvas.drawText(company.name, pageW - margin, 32f, paint)
                return drawTableHeader(canvas, 46f)
            }

            fun drawSummaryAndSignatures(canvas: Canvas, startY: Float) {
                val topY = maxOf(startY + 18f, 120f)
                val gap = 18f
                val leftBlockW = contentW * 0.50f
                val rightBoxX = margin + leftBlockW + gap
                val rightBoxW = contentW - leftBlockW - gap

                // BOTTOM RIGHT: Bordered Financial Summary Table
                var sy = topY
                val rowH = 20f
                val sumRows = mutableListOf<Triple<String, String, Int>>()
                sumRows.add(Triple("Sous-total :", FormatUtils.formatDh(invoice.subtotalDh), inkDark))
                if (invoice.discountDh > 0.005) {
                    sumRows.add(Triple("Remise :", "-${FormatUtils.formatDh(invoice.discountDh)}", alertRed))
                }
                if (invoice.extraExpenseDh > 0.005) {
                    sumRows.add(Triple("Frais suppl. :", "+${FormatUtils.formatDh(invoice.extraExpenseDh)}", inkDark))
                }
                if (includedVat != null) {
                    val vatLabel = "TVA incluse (${FormatUtils.formatQty(company.taxRatePercent)}%) :"
                    sumRows.add(Triple(vatLabel, FormatUtils.formatDh(includedVat), inkMuted))
                }

                // Draw pre-total rows
                sumRows.forEachIndexed { idx, (lbl, valStr, valColor) ->
                    paint.style = Paint.Style.FILL
                    paint.color = if (idx % 2 == 1) zebraRowBg else Color.WHITE
                    canvas.drawRect(rightBoxX, sy, rightBoxX + rightBoxW, sy + rowH, paint)
                    paint.style = Paint.Style.STROKE
                    paint.color = gridBorder
                    paint.strokeWidth = 0.7f
                    canvas.drawRect(rightBoxX, sy, rightBoxX + rightBoxW, sy + rowH, paint)
                    paint.style = Paint.Style.FILL

                    paint.textAlign = Paint.Align.LEFT
                    paint.typeface = Typeface.DEFAULT
                    paint.textSize = 8.6f
                    paint.color = inkMuted
                    canvas.drawText(lbl, rightBoxX + 10f, sy + 13.5f, paint)
                    paint.textAlign = Paint.Align.RIGHT
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    paint.color = valColor
                    canvas.drawText(valStr, rightBoxX + rightBoxW - 10f, sy + 13.5f, paint)
                    sy += rowH
                }

                // Dark navy TOTAL TTC / TOTAL LIVRAISON bar with crisp green bottom accent
                val totalBarH = 25f
                paint.style = Paint.Style.FILL
                paint.color = corporateNavy
                canvas.drawRect(rightBoxX, sy, rightBoxX + rightBoxW, sy + totalBarH, paint)
                paint.color = brandGreen
                canvas.drawRect(rightBoxX, sy + totalBarH - 2f, rightBoxX + rightBoxW, sy + totalBarH, paint)
                paint.textAlign = Paint.Align.LEFT
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 8.8f
                paint.color = Color.WHITE
                canvas.drawText(if (isDeliveryNote) "TOTAL LIVRAISON" else "TOTAL TTC", rightBoxX + 10f, sy + 16f, paint)
                paint.textAlign = Paint.Align.RIGHT
                paint.textSize = 10.2f
                canvas.drawText(FormatUtils.formatDh(invoice.totalDh), rightBoxX + rightBoxW - 10f, sy + 16f, paint)
                sy += totalBarH

                // Paid & Remaining balance rows (clean white/slate, no loud colored banner)
                val postRows = listOf(
                    Triple("Montant payé :", FormatUtils.formatDh(invoice.paidDh), inkDark),
                    Triple(
                        if (isDeliveryNote) "Reste à encaisser :" else "Reste à payer :",
                        FormatUtils.formatDh(remaining),
                        if (remaining > 0.009) alertRed else brandGreen
                    )
                )
                postRows.forEachIndexed { idx, (lbl, valStr, valColor) ->
                    paint.style = Paint.Style.FILL
                    paint.color = if (idx == 0) Color.WHITE else navySoftBg
                    canvas.drawRect(rightBoxX, sy, rightBoxX + rightBoxW, sy + rowH, paint)
                    paint.style = Paint.Style.STROKE
                    paint.color = gridBorder
                    paint.strokeWidth = 0.7f
                    canvas.drawRect(rightBoxX, sy, rightBoxX + rightBoxW, sy + rowH, paint)
                    paint.style = Paint.Style.FILL

                    paint.textAlign = Paint.Align.LEFT
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    paint.textSize = 8.0f
                    paint.color = if (idx == 1 && remaining > 0.009) alertRed else inkDark
                    canvas.drawText(lbl, rightBoxX + 10f, sy + 13.2f, paint)
                    paint.textAlign = Paint.Align.RIGHT
                    paint.color = valColor
                    canvas.drawText(valStr, rightBoxX + rightBoxW - 10f, sy + 13.2f, paint)
                    sy += rowH
                }

                // BOTTOM LEFT: Optional Notes + Signature & Company Stamp Areas
                var ly = topY
                if (!invoice.notes.isNullOrBlank()) {
                    paint.textAlign = Paint.Align.LEFT
                    paint.color = corporateNavy
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    paint.textSize = 7.8f
                    canvas.drawText("Notes :", margin, ly + 8f, paint)
                    val notesPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = inkMuted
                        textSize = 8.0f
                    }
                    val notesLayout = buildStaticLayout(invoice.notes.take(140), notesPaint, leftBlockW.toInt())
                    drawTextLayout(canvas, notesLayout, margin, ly + 13f)
                    ly += notesLayout.height + 20f
                }

                val sigBoxH = 82f
                val sigGap = 10f
                val sigW = (leftBlockW - sigGap) / 2f
                val sigTop = maxOf(ly, sy - sigBoxH)

                val sigLabels = listOf(
                    if (isDeliveryNote) "Signature destinataire" else "Signature client",
                    if (isDeliveryNote) "Livreur & Cachet" else "Cachet & Signature"
                )
                sigLabels.forEachIndexed { i, title ->
                    val sx = margin + i * (sigW + sigGap)
                    paint.style = Paint.Style.FILL
                    paint.color = Color.WHITE
                    canvas.drawRect(sx, sigTop, sx + sigW, sigTop + sigBoxH, paint)
                    paint.color = navySoftBg
                    canvas.drawRect(sx, sigTop, sx + sigW, sigTop + 18f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.color = gridBorder
                    paint.strokeWidth = 0.8f
                    canvas.drawRect(sx, sigTop, sx + sigW, sigTop + sigBoxH, paint)
                    canvas.drawLine(sx, sigTop + 18f, sx + sigW, sigTop + 18f, paint)
                    paint.style = Paint.Style.FILL

                    paint.textAlign = Paint.Align.CENTER
                    paint.color = corporateNavy
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    paint.textSize = 7.2f
                    canvas.drawText(title, sx + sigW / 2f, sigTop + 12f, paint)
                    if (i == 1) {
                        paint.color = inkMuted
                        paint.typeface = Typeface.DEFAULT
                        paint.textSize = 6.5f
                        canvas.drawText(company.name, sx + sigW / 2f, sigTop + sigBoxH - 8f, paint)
                    }
                }
            }

            // Render every planned page with accurate "Page X / N"
            plan.itemRanges.forEachIndexed { pageIdx, range ->
                val pageNum = pageIdx + 1
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                var y = if (pageIdx == 0) drawFirstPageHeader(canvas) else drawContinuationHeader(canvas)
                for (itemIdx in range) {
                    y = drawItemRow(canvas, itemIdx, items[itemIdx], y)
                }

                if (pageIdx == plan.itemRanges.lastIndex && !plan.totalsOnSeparatePage) {
                    drawSummaryAndSignatures(canvas, y)
                }
                drawA4Footer(canvas, pageNum)
                doc.finishPage(page)
            }

            if (plan.totalsOnSeparatePage) {
                val pageNum = totalPages
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                paint.color = corporateNavy
                canvas.drawRect(0f, 0f, pageW.toFloat(), 5f, paint)
                paint.textAlign = Paint.Align.LEFT
                paint.color = corporateNavy
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 10f
                canvas.drawText("${documentNumberLabelFr(documentType)} ${invoice.invoiceNumber} — Récapitulatif", margin, 32f, paint)
                drawSummaryAndSignatures(canvas, 56f)
                drawA4Footer(canvas, pageNum)
                doc.finishPage(page)
            }

            val outDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(outDir, a4PdfFileName(invoice.invoiceNumber, documentType))
            FileOutputStream(file).use { doc.writeTo(it) }
            return file
        } finally {
            doc.close()
        }
    }

    fun printPdfFile(context: Context, pdfFile: File, jobName: String, format: InvoiceFormat) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                runCatching {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure { err ->
                    callback.onWriteFailed(err.message)
                }
            }
        }
        val mediaSize = if (format == InvoiceFormat.THERMAL_80MM) {
            PrintAttributes.MediaSize("ROLL_80MM", "Thermal 80mm", 3150, 7000)
        } else {
            PrintAttributes.MediaSize.ISO_A4
        }
        val attrs = PrintAttributes.Builder()
            .setMediaSize(mediaSize)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        printManager.print(jobName, adapter, attrs)
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun paymentMethodLabel(method: String?): String = when (method) {
        "bank_transfer" -> "Virement bancaire"
        "credit" -> "Crédit"
        else -> "Espèces"
    }
}
