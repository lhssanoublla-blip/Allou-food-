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

enum class InvoiceFormat { THERMAL_80MM, A4 }

data class CompanyInvoiceInfo(
    val name: String = "ALLOU FOOD",
    val address: String = "Tanger, Maroc",
    val phone: String = "",
    val email: String = "",
    val ice: String = "",
    val footer: String = "Merci pour votre confiance en ALLOU FOOD"
)

object InvoicePdfExporter {

    private val brandGreen = Color.parseColor("#147A31")
    private val softGreen = Color.parseColor("#EDF7F0")
    private val inkDark = Color.parseColor("#0E1F15")
    private val inkMuted = Color.parseColor("#56665C")
    private val lineGray = Color.parseColor("#D8E0DB")

    private fun loadLogoBitmap(context: Context): Bitmap? {
        return runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.logo_allou_food_final)
        }.getOrNull()
    }

    internal fun calculateThermalHeightPt(
        itemCount: Int,
        hasCustomer: Boolean,
        isCancelled: Boolean,
        hasDiscount: Boolean,
        hasExtraExpense: Boolean
    ): Int {
        val headerHeight = 136
        val metaHeight = (if (hasCustomer) 96 else 60) + (if (isCancelled) 14 else 0)
        val itemsHeight = (itemCount * 30).coerceAtLeast(30) + 32
        val totalsHeight = 122 + (if (hasDiscount) 16 else 0) + (if (hasExtraExpense) 16 else 0)
        val footerHeight = 76
        return (headerHeight + metaHeight + itemsHeight + totalsHeight + footerHeight).coerceAtLeast(380)
    }

    internal fun thermalPdfFileName(invoiceNumber: String): String =
        "ALLOU_80mm_${FormatUtils.sanitizeFileName(invoiceNumber)}.pdf"

    internal fun a4PdfFileName(invoiceNumber: String): String =
        "ALLOU_A4_${FormatUtils.sanitizeFileName(invoiceNumber)}.pdf"

    /**
     * Generates an exact 80mm thermal PDF receipt with dynamic height so no line is ever cut off.
     * 80mm = ~226.77 PDF points wide.
     */
    fun generateThermal80mmPdf(
        context: Context,
        company: CompanyInvoiceInfo,
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity>,
        productsMap: Map<Long, ProductEntity>,
        customer: CustomerEntity?
    ): File {
        val widthPt = 227
        val margin = 10f

        val totalHeight = calculateThermalHeightPt(
            itemCount = items.size,
            hasCustomer = customer != null,
            isCancelled = invoice.status == "cancelled",
            hasDiscount = invoice.discountDh > 0,
            hasExtraExpense = invoice.extraExpenseDh > 0
        )

        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(widthPt, totalHeight, 1).create()
            val page = doc.startPage(pageInfo)
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7D8C82")
            strokeWidth = 0.8f
            pathEffect = DashPathEffect(floatArrayOf(3f, 2.5f), 0f)
        }

        var y = 12f

        // Original ALLOU FOOD Logo centered
        loadLogoBitmap(context)?.let { bmp ->
            val maxW = 112f
            val ratio = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
            val h = maxW * ratio
            val dst = RectF((widthPt - maxW) / 2f, y, (widthPt + maxW) / 2f, y + h)
            canvas.drawBitmap(bmp, null, dst, paint)
            y += h + 6f
        }

        // Company info centered
        paint.textAlign = Paint.Align.CENTER
        paint.color = inkDark
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 10f
        canvas.drawText(company.name, widthPt / 2f, y + 8f, paint)
        y += 12f

        paint.typeface = Typeface.DEFAULT
        paint.textSize = 7f
        paint.color = inkMuted
        if (company.address.isNotBlank()) {
            canvas.drawText(company.address, widthPt / 2f, y + 6f, paint)
            y += 10f
        }
        if (company.phone.isNotBlank()) {
            canvas.drawText("Tel: ${company.phone}", widthPt / 2f, y + 6f, paint)
            y += 10f
        }
        if (company.email.isNotBlank()) {
            canvas.drawText(company.email, widthPt / 2f, y + 6f, paint)
            y += 10f
        }

        y += 4f
        canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
        y += 10f

        // Invoice metadata
        paint.textAlign = Paint.Align.LEFT
        paint.color = inkDark
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 8.5f
        canvas.drawText("FACTURE N° ${invoice.invoiceNumber}", margin, y, paint)
        y += 11f

        paint.typeface = Typeface.DEFAULT
        paint.textSize = 7f
        paint.color = inkMuted
        canvas.drawText("Date : ${invoice.invoiceDate}", margin, y, paint)
        y += 10f
        canvas.drawText("Paiement : ${paymentMethodLabel(invoice.paymentMethod)}  •  ${invoice.saleMode.uppercase(Locale.US)}", margin, y, paint)
        y += 10f
        if (invoice.status == "cancelled") {
            paint.color = Color.parseColor("#C62828")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("*** FACTURE ANNULEE ***", margin, y, paint)
            y += 10f
        }

        // Customer block
        if (customer != null) {
            y += 2f
            canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
            y += 10f
            paint.color = inkDark
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 7.5f
            canvas.drawText("Client : ${customer.name}", margin, y, paint)
            y += 9f
            paint.typeface = Typeface.DEFAULT
            paint.textSize = 6.8f
            paint.color = inkMuted
            val cityAddr = listOfNotNull(customer.address, customer.city).joinToString(" - ")
            if (cityAddr.isNotBlank()) {
                canvas.drawText(cityAddr.take(36), margin, y, paint)
                y += 9f
            }
            if (!customer.phone.isNullOrBlank()) {
                canvas.drawText("Tel: ${customer.phone}", margin, y, paint)
                y += 9f
            }
        }

        y += 4f
        canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
        y += 10f

        // Table Header
        paint.color = inkDark
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 7f
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("QTE  ARTICLE", margin, y, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("TOTAL DH", widthPt - margin, y, paint)
        y += 5f
        canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
        y += 11f

        // Items
        items.forEach { item ->
            val prod = productsMap[item.productId]
            val name = (prod?.nameFr ?: prod?.nameAr ?: "Produit").take(26)
            val qtyStr = FormatUtils.formatQty(item.quantity)

            paint.textAlign = Paint.Align.LEFT
            paint.color = inkDark
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 7.5f
            canvas.drawText("$qtyStr x $name", margin, y, paint)

            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText(String.format(Locale.US, "%.2f", item.lineTotalDh), widthPt - margin, y, paint)
            y += 9f

            paint.textAlign = Paint.Align.LEFT
            paint.color = inkMuted
            paint.typeface = Typeface.DEFAULT
            paint.textSize = 6.5f
            canvas.drawText("   P.U : ${String.format(Locale.US, "%.2f DH", item.unitPriceDh)}", margin, y, paint)
            y += 13f
        }

        canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
        y += 11f

        // Totals breakdown
        fun drawTotalLine(label: String, value: String, bold: Boolean = false, size: Float = 7.5f) {
            paint.typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
            paint.textSize = size
            paint.color = if (bold) inkDark else inkMuted
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText(label, margin, y, paint)
            paint.textAlign = Paint.Align.RIGHT
            paint.color = inkDark
            canvas.drawText(value, widthPt - margin, y, paint)
            y += size + 5f
        }

        drawTotalLine("Sous-total :", FormatUtils.formatDh(invoice.subtotalDh))
        if (invoice.discountDh > 0.0) {
            drawTotalLine("Remise :", "-${FormatUtils.formatDh(invoice.discountDh)}")
        }
        if (invoice.extraExpenseDh > 0.0) {
            drawTotalLine("Frais suppl. :", "+${FormatUtils.formatDh(invoice.extraExpenseDh)}")
        }

        y += 2f
        val totalBox = RectF(margin, y - 4f, widthPt - margin, y + 20f)
        paint.color = softGreen
        canvas.drawRoundRect(totalBox, 4f, 4f, paint)
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 9.5f
        paint.color = inkDark
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("TOTAL A PAYER :", margin + 4f, y + 11f, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(FormatUtils.formatDh(invoice.totalDh), widthPt - margin - 4f, y + 11f, paint)
        y += 28f

        val remaining = (invoice.totalDh - invoice.paidDh).coerceAtLeast(0.0)
        drawTotalLine("Montant payé :", FormatUtils.formatDh(invoice.paidDh), bold = false, size = 7f)
        if (remaining > 0.009) {
            drawTotalLine("Reste dû :", FormatUtils.formatDh(remaining), bold = true, size = 7.5f)
        }

        y += 6f
        canvas.drawLine(margin, y, widthPt - margin, y, dashPaint)
        y += 12f

        paint.textAlign = Paint.Align.CENTER
        paint.color = inkDark
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 7f
        canvas.drawText("Merci pour votre confiance !", widthPt / 2f, y, paint)
        y += 10f
        paint.typeface = Typeface.DEFAULT
        paint.color = inkMuted
        paint.textSize = 6.2f
        canvas.drawText("ALLOU FOOD • ${company.address}", widthPt / 2f, y, paint)
        if (company.phone.isNotBlank()) {
            y += 9f
            canvas.drawText(company.phone, widthPt / 2f, y, paint)
        }

            doc.finishPage(page)
            val outDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(outDir, thermalPdfFileName(invoice.invoiceNumber))
            FileOutputStream(file).use { doc.writeTo(it) }
            return file
        } finally {
            doc.close()
        }
    }

    /**
     * Generates a professional corporate A4 PDF invoice (595 x 842 PDF points).
     */
    fun generateA4Pdf(
        context: Context,
        company: CompanyInvoiceInfo,
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity>,
        productsMap: Map<Long, ProductEntity>,
        customer: CustomerEntity?
    ): File {
        val pageW = 595
        val pageH = 842
        val margin = 40f

        val doc = PdfDocument()
        try {
            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create())
        var canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Top green accent bar
        paint.color = brandGreen
        canvas.drawRect(0f, 0f, pageW.toFloat(), 10f, paint)

        // Original ALLOU FOOD logo top-left
        var headerY = 34f
        loadLogoBitmap(context)?.let { bmp ->
            val maxW = 148f
            val ratio = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
            val h = maxW * ratio
            canvas.drawBitmap(bmp, null, RectF(margin, headerY, margin + maxW, headerY + h), paint)
            headerY += h + 8f
        }

        // Company details under logo
        paint.textAlign = Paint.Align.LEFT
        paint.color = inkDark
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 11f
        canvas.drawText(company.name, margin, headerY + 8f, paint)
        headerY += 16f
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 9f
        paint.color = inkMuted
        if (company.address.isNotBlank()) {
            canvas.drawText(company.address, margin, headerY + 6f, paint); headerY += 13f
        }
        if (company.phone.isNotBlank()) {
            canvas.drawText("Tél : ${company.phone}", margin, headerY + 6f, paint); headerY += 13f
        }
        if (company.email.isNotBlank()) {
            canvas.drawText("Email : ${company.email}", margin, headerY + 6f, paint); headerY += 13f
        }
        if (company.ice.isNotBlank()) {
            canvas.drawText("ICE : ${company.ice}", margin, headerY + 6f, paint); headerY += 13f
        }

        // FACTURE badge top-right
        paint.textAlign = Paint.Align.RIGHT
        paint.color = brandGreen
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 26f
        canvas.drawText("FACTURE", pageW - margin, 60f, paint)

        paint.color = inkDark
        paint.textSize = 11f
        canvas.drawText("N° ${invoice.invoiceNumber}", pageW - margin, 82f, paint)
        paint.typeface = Typeface.DEFAULT
        paint.color = inkMuted
        paint.textSize = 9.5f
        canvas.drawText("Date : ${invoice.invoiceDate}", pageW - margin, 98f, paint)
        canvas.drawText("Type : ${if (invoice.saleMode == "retail") "Détail" else "Gros"}", pageW - margin, 113f, paint)
        canvas.drawText("Paiement : ${paymentMethodLabel(invoice.paymentMethod)}", pageW - margin, 128f, paint)

        if (invoice.status == "cancelled") {
            paint.color = Color.parseColor("#C62828")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 11f
            canvas.drawText("STATUT : ANNULÉE", pageW - margin, 145f, paint)
        }

        // Divider
        var y = maxOf(headerY + 14f, 175f)
        paint.color = lineGray
        paint.strokeWidth = 1f
        canvas.drawLine(margin, y, pageW - margin, y, paint)
        y += 18f

        // Customer Box
        val custBox = RectF(margin, y, pageW - margin, y + 66f)
        paint.color = Color.parseColor("#F6F8F7")
        canvas.drawRoundRect(custBox, 8f, 8f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = lineGray
        canvas.drawRoundRect(custBox, 8f, 8f, paint)
        paint.style = Paint.Style.FILL

        paint.textAlign = Paint.Align.LEFT
        paint.color = brandGreen
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 9f
        canvas.drawText("FACTURÉ À / CLIENT", margin + 14f, y + 18f, paint)

        paint.color = inkDark
        paint.textSize = 12f
        canvas.drawText(customer?.name ?: "Client comptoir", margin + 14f, y + 36f, paint)

        paint.typeface = Typeface.DEFAULT
        paint.color = inkMuted
        paint.textSize = 9f
        val details = listOfNotNull(customer?.address, customer?.city, customer?.phone?.let { "Tél: $it" }).joinToString("  •  ")
        canvas.drawText(details.ifBlank { "—" }, margin + 14f, y + 53f, paint)

        y += 88f

        val colSkuX = margin + 10f
        val colNameX = margin + 88f
        val colQtyX = pageW - margin - 185f
        val colPriceX = pageW - margin - 108f
        val colTotalX = pageW - margin - 10f

        fun drawA4TableHeader(targetCanvas: Canvas, topY: Float): Float {
            val tableHeader = RectF(margin, topY, pageW - margin, topY + 28f)
            paint.color = brandGreen
            targetCanvas.drawRoundRect(tableHeader, 6f, 6f, paint)
            paint.color = Color.WHITE
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 9f
            paint.textAlign = Paint.Align.LEFT
            targetCanvas.drawText("SKU", colSkuX, topY + 18f, paint)
            targetCanvas.drawText("DÉSIGNATION PRODUIT", colNameX, topY + 18f, paint)
            paint.textAlign = Paint.Align.RIGHT
            targetCanvas.drawText("QTÉ", colQtyX, topY + 18f, paint)
            targetCanvas.drawText("P.U. (DH)", colPriceX, topY + 18f, paint)
            targetCanvas.drawText("TOTAL (DH)", colTotalX, topY + 18f, paint)
            return topY + 28f
        }

        fun startContinuationPage(): Float {
            doc.finishPage(page)
            pageNumber++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create())
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            paint.color = brandGreen
            canvas.drawRect(0f, 0f, pageW.toFloat(), 6f, paint)
            paint.textAlign = Paint.Align.LEFT
            paint.color = inkMuted
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 9f
            canvas.drawText("FACTURE N° ${invoice.invoiceNumber} (Suite - p.$pageNumber)", margin, 28f, paint)
            return drawA4TableHeader(canvas, 42f)
        }

        y = drawA4TableHeader(canvas, y)

        // Product rows with pagination guard so rows never overlap totals or signatures
        items.forEachIndexed { idx, item ->
            val rowH = 30f
            if (y + rowH > pageH - 220f) {
                y = startContinuationPage()
            }
            val prod = productsMap[item.productId]
            if (idx % 2 == 1) {
                paint.color = Color.parseColor("#F9FBFA")
                canvas.drawRect(margin, y, pageW - margin, y + rowH, paint)
            }
            paint.textAlign = Paint.Align.LEFT
            paint.color = inkMuted
            paint.typeface = Typeface.DEFAULT
            paint.textSize = 8.5f
            canvas.drawText(prod?.sku ?: "-", colSkuX, y + 19f, paint)

            paint.color = inkDark
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 9.5f
            canvas.drawText((prod?.nameFr ?: prod?.nameAr ?: "Produit").take(38), colNameX, y + 19f, paint)

            paint.textAlign = Paint.Align.RIGHT
            paint.typeface = Typeface.DEFAULT
            canvas.drawText(FormatUtils.formatQty(item.quantity), colQtyX, y + 19f, paint)
            canvas.drawText(String.format(Locale.US, "%.2f", item.unitPriceDh), colPriceX, y + 19f, paint)
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(String.format(Locale.US, "%.2f", item.lineTotalDh), colTotalX, y + 19f, paint)

            y += rowH
            paint.color = lineGray
            paint.strokeWidth = 0.6f
            canvas.drawLine(margin, y, pageW - margin, y, paint)
        }

        // Totals Summary Card bottom-right
        y += 20f
        if (y + 150f > pageH - 185f) {
            doc.finishPage(page)
            pageNumber++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create())
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            paint.color = brandGreen
            canvas.drawRect(0f, 0f, pageW.toFloat(), 6f, paint)
            y = 42f
        }
        val sumBoxLeft = pageW - margin - 220f
        val sumBoxTop = y
        val extraLines = (if (invoice.discountDh > 0) 1 else 0) + (if (invoice.extraExpenseDh > 0) 1 else 0)
        val sumBoxH = 92f + extraLines * 18f

        paint.color = Color.parseColor("#F6F8F7")
        canvas.drawRoundRect(RectF(sumBoxLeft, sumBoxTop, pageW - margin, sumBoxTop + sumBoxH), 8f, 8f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = lineGray
        canvas.drawRoundRect(RectF(sumBoxLeft, sumBoxTop, pageW - margin, sumBoxTop + sumBoxH), 8f, 8f, paint)
        paint.style = Paint.Style.FILL

        var ty = sumBoxTop + 20f
        fun drawSumRow(label: String, value: String, bold: Boolean = false, size: Float = 9.5f) {
            paint.textAlign = Paint.Align.LEFT
            paint.typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
            paint.textSize = size
            paint.color = if (bold) inkDark else inkMuted
            canvas.drawText(label, sumBoxLeft + 12f, ty, paint)
            paint.textAlign = Paint.Align.RIGHT
            paint.color = if (bold) brandGreen else inkDark
            canvas.drawText(value, pageW - margin - 12f, ty, paint)
            ty += size + 8f
        }

        drawSumRow("Sous-total :", FormatUtils.formatDh(invoice.subtotalDh))
        if (invoice.discountDh > 0.0) {
            drawSumRow("Remise :", "-${FormatUtils.formatDh(invoice.discountDh)}")
        }
        if (invoice.extraExpenseDh > 0.0) {
            drawSumRow("Frais suppl. :", "+${FormatUtils.formatDh(invoice.extraExpenseDh)}")
        }
        ty += 2f
        paint.color = lineGray
        canvas.drawLine(sumBoxLeft + 10f, ty - 8f, pageW - margin - 10f, ty - 8f, paint)
        drawSumRow("TOTAL TTC :", FormatUtils.formatDh(invoice.totalDh), bold = true, size = 12.5f)
        drawSumRow("Payé :", FormatUtils.formatDh(invoice.paidDh), bold = false, size = 9f)
        val rem = (invoice.totalDh - invoice.paidDh).coerceAtLeast(0.0)
        drawSumRow("Reste à payer :", FormatUtils.formatDh(rem), bold = rem > 0.009, size = 9.5f)

        // Notes on left side
        if (!invoice.notes.isNullOrBlank()) {
            paint.textAlign = Paint.Align.LEFT
            paint.color = inkMuted
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 9f
            canvas.drawText("Notes :", margin, sumBoxTop + 18f, paint)
            paint.typeface = Typeface.DEFAULT
            canvas.drawText(invoice.notes.take(55), margin, sumBoxTop + 34f, paint)
        }

        // Signature & Stamp Boxes near bottom
        val sigY = (pageH - 175).toFloat()
        val boxW = (pageW - margin * 2 - 24f) / 2f

        paint.style = Paint.Style.STROKE
        paint.color = lineGray
        paint.strokeWidth = 1f
        canvas.drawRoundRect(RectF(margin, sigY, margin + boxW, sigY + 95f), 8f, 8f, paint)
        canvas.drawRoundRect(RectF(margin + boxW + 24f, sigY, pageW - margin, sigY + 95f), 8f, 8f, paint)
        paint.style = Paint.Style.FILL

        paint.textAlign = Paint.Align.LEFT
        paint.color = inkMuted
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 9f
        canvas.drawText("Signature Client", margin + 12f, sigY + 18f, paint)
        canvas.drawText("Cachet & Signature ALLOU FOOD", margin + boxW + 36f, sigY + 18f, paint)

        // Page Footer
        paint.textAlign = Paint.Align.CENTER
        paint.color = inkMuted
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 8.5f
        canvas.drawText(company.footer, pageW / 2f, (pageH - 42).toFloat(), paint)
        paint.textSize = 7.5f
        canvas.drawText("${company.name} • ${company.address} • ${company.phone}", pageW / 2f, (pageH - 28).toFloat(), paint)

            doc.finishPage(page)
            val outDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(outDir, a4PdfFileName(invoice.invoiceNumber))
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
