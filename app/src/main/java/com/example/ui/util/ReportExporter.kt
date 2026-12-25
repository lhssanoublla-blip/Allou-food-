package com.example.ui.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.local.*
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportExporter {

    private fun stamp(): String = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())

    /**
     * Generates an Excel-compatible UTF-8 BOM CSV report file in app-private exports/.
     */
    fun exportCsvReport(
        context: Context,
        reportName: String,
        headers: List<String>,
        rows: List<List<String>>
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = FormatUtils.sanitizeFileName(reportName)
        val file = File(dir, "ALLOU_${safeName}_${stamp()}.csv")
        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM for proper Arabic/French display in Microsoft Excel
        sb.appendLine(headers.joinToString(",") { escapeCsv(it) })
        rows.forEach { row ->
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return "\"$clean\""
    }

    /**
     * Generates a clean A4 summary PDF report ready to print or share.
     */
    fun exportPdfSummaryReport(
        context: Context,
        title: String,
        subtitle: String,
        kpis: List<Pair<String, String>>,
        tableHeaders: List<String>,
        tableRows: List<List<String>>
    ): File {
        val pageW = 595
        val pageH = 842
        val margin = 36f
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
            val page = doc.startPage(pageInfo)
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val brandGreen = Color.parseColor("#147A31")
        paint.color = brandGreen
        canvas.drawRect(0f, 0f, pageW.toFloat(), 8f, paint)

        var y = 42f
        paint.color = brandGreen
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 18f
        canvas.drawText("ALLOU FOOD — $title", margin, y, paint)
        y += 18f
        paint.color = Color.parseColor("#56665C")
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 9.5f
        canvas.drawText(subtitle, margin, y, paint)
        y += 22f

        // KPI rows
        paint.color = Color.parseColor("#F6F8F7")
        val kpiRows = kpis.chunked(2)
        kpiRows.forEach { pair ->
            val colW = (pageW - margin * 2 - 12f) / 2f
            pair.forEachIndexed { i, (label, value) ->
                val x = margin + i * (colW + 12f)
                paint.color = Color.parseColor("#F6F8F7")
                canvas.drawRoundRect(x, y, x + colW, y + 40f, 6f, 6f, paint)
                paint.color = Color.parseColor("#56665C")
                paint.typeface = Typeface.DEFAULT
                paint.textSize = 8f
                canvas.drawText(label, x + 10f, y + 15f, paint)
                paint.color = Color.parseColor("#0E1F15")
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 12f
                canvas.drawText(value, x + 10f, y + 32f, paint)
            }
            y += 48f
        }

        y += 10f
        if (tableHeaders.isNotEmpty()) {
            val colW = (pageW - margin * 2) / tableHeaders.size
            paint.color = brandGreen
            canvas.drawRect(margin, y, pageW - margin, y + 22f, paint)
            paint.color = Color.WHITE
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 8f
            tableHeaders.forEachIndexed { idx, h ->
                canvas.drawText(h.take(20), margin + idx * colW + 6f, y + 14f, paint)
            }
            y += 22f

            tableRows.take(24).forEachIndexed { rIdx, row ->
                if (y > pageH - 50f) return@forEachIndexed
                if (rIdx % 2 == 1) {
                    paint.color = Color.parseColor("#F9FBFA")
                    canvas.drawRect(margin, y, pageW - margin, y + 20f, paint)
                }
                paint.color = Color.parseColor("#0E1F15")
                paint.typeface = Typeface.DEFAULT
                paint.textSize = 8f
                row.forEachIndexed { cIdx, cell ->
                    canvas.drawText(cell.take(22), margin + cIdx * colW + 6f, y + 13f, paint)
                }
                y += 20f
            }
        }

            doc.finishPage(page)
            val dir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(dir, "ALLOU_Report_${stamp()}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            return file
        } finally {
            doc.close()
        }
    }
}
