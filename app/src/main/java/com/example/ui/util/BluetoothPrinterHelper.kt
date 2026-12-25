package com.example.ui.util

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.local.CustomerEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.ProductEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID

data class PairedPrinterDevice(
    val name: String,
    val address: String
)

object BluetoothPrinterHelper {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun hasBluetoothPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(context: Context): List<PairedPrinterDevice> {
        if (!hasBluetoothPermission(context)) return emptyList()
        return runCatching {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter: BluetoothAdapter? = manager?.adapter
            if (adapter == null || !adapter.isEnabled) return emptyList()
            adapter.bondedDevices.orEmpty().map { device ->
                PairedPrinterDevice(
                    name = device.name ?: "Bluetooth Printer",
                    address = device.address
                )
            }
        }.getOrDefault(emptyList())
    }

    internal fun wrapText(text: String, maxChars: Int): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= maxChars) return listOf(clean)
        val lines = mutableListOf<String>()
        val words = clean.split(Regex("\\s+"))
        var current = StringBuilder()
        for (word in words) {
            if (current.isEmpty()) {
                if (word.length <= maxChars) {
                    current.append(word)
                } else {
                    var idx = 0
                    while (idx < word.length) {
                        lines.add(word.substring(idx, minOf(idx + maxChars, word.length)))
                        idx += maxChars
                    }
                }
            } else if (current.length + 1 + word.length <= maxChars) {
                current.append(' ').append(word)
            } else {
                lines.add(current.toString())
                current = StringBuilder()
                if (word.length <= maxChars) {
                    current.append(word)
                } else {
                    var idx = 0
                    while (idx < word.length) {
                        lines.add(word.substring(idx, minOf(idx + maxChars, word.length)))
                        idx += maxChars
                    }
                }
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    private fun formatKeyValueRow(left: String, right: String, width: Int): String {
        val space = (width - left.length - right.length).coerceAtLeast(1)
        return left + " ".repeat(space) + right
    }

    fun formatReceiptText(
        company: CompanyInvoiceInfo,
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity>,
        productsMap: Map<Long, ProductEntity>,
        customer: CustomerEntity?,
        paperWidthMm: Int = 80,
        documentType: DocumentType = DocumentType.INVOICE
    ): String {
        val isDeliveryNote = documentType == DocumentType.DELIVERY_NOTE
        val width = if (paperWidthMm == 58) 32 else 42
        val dash = "-".repeat(width)
        val eq = "=".repeat(width)
        val includedVat = InvoicePdfExporter.calculateIncludedVatDh(invoice.totalDh, company.taxRatePercent)
        return buildString {
            appendLine(company.name)
            if (company.address.isNotBlank()) wrapText(company.address, width).forEach { appendLine(it) }
            if (company.phone.isNotBlank()) appendLine("Tel: ${company.phone}")
            if (company.email.isNotBlank()) appendLine(company.email)
            if (company.ice.isNotBlank()) appendLine("ICE: ${company.ice}")
            appendLine(dash)
            appendLine(InvoicePdfExporter.documentTitleFr(documentType))
            appendLine("N°      : ${invoice.invoiceNumber}")
            appendLine("DATE    : ${invoice.invoiceDate}")
            appendLine("MODE    : ${if (invoice.saleMode == "retail") "Detail" else "Gros"}")
            appendLine("PAIEMENT: ${InvoicePdfExporter.paymentMethodLabel(invoice.paymentMethod)}")
            if (customer != null) {
                val custLabel = if (isDeliveryNote) "LIVRE A : " else "CLIENT  : "
                wrapText("$custLabel${customer.name}", width).forEach { appendLine(it) }
                val addr = listOfNotNull(customer.address, customer.city).filter { it.isNotBlank() }.joinToString(" - ")
                if (addr.isNotBlank()) wrapText(addr, width).forEach { appendLine(it) }
                if (!customer.phone.isNullOrBlank()) appendLine("TEL     : ${customer.phone}")
            }
            if (invoice.status == "cancelled") {
                appendLine(if (isDeliveryNote) "*** LIVRAISON ANNULEE ***" else "*** FACTURE ANNULEE ***")
            }
            appendLine(dash)
            appendLine(formatKeyValueRow("DESIGNATION", "TOTAL DH", width))
            appendLine(dash)
            items.forEach { item ->
                val prod = productsMap[item.productId]
                val name = prod?.nameFr?.takeIf { it.isNotBlank() } ?: prod?.nameAr ?: "Produit #${item.productId}"
                wrapText(name, width).forEach { appendLine(it) }
                val qty = FormatUtils.formatQty(item.quantity)
                val pu = String.format(Locale.US, "%.2f", item.unitPriceDh)
                val lineTot = String.format(Locale.US, "%.2f DH", item.lineTotalDh)
                appendLine(formatKeyValueRow("  $qty x $pu DH", lineTot, width))
            }
            appendLine(dash)
            appendLine(formatKeyValueRow("SOUS-TOTAL", String.format(Locale.US, "%.2f DH", invoice.subtotalDh), width))
            if (invoice.discountDh > 0.005) {
                appendLine(formatKeyValueRow("REMISE", "-${String.format(Locale.US, "%.2f DH", invoice.discountDh)}", width))
            }
            if (invoice.extraExpenseDh > 0.005) {
                appendLine(formatKeyValueRow("FRAIS SUPPL.", "+${String.format(Locale.US, "%.2f DH", invoice.extraExpenseDh)}", width))
            }
            if (includedVat != null) {
                val vatLabel = "TVA INCL. (${FormatUtils.formatQty(company.taxRatePercent)}%)"
                appendLine(formatKeyValueRow(vatLabel, String.format(Locale.US, "%.2f DH", includedVat), width))
            }
            appendLine(eq)
            val totalLbl = if (isDeliveryNote) "TOTAL LIVR." else "TOTAL TTC"
            appendLine(formatKeyValueRow(totalLbl, String.format(Locale.US, "%.2f DH", invoice.totalDh), width))
            appendLine(formatKeyValueRow("MONTANT PAYE", String.format(Locale.US, "%.2f DH", invoice.paidDh), width))
            val rem = (invoice.totalDh - invoice.paidDh).coerceAtLeast(0.0)
            if (rem > 0.009) {
                val remLbl = if (isDeliveryNote) "RESTE A ENC" else "RESTE DU"
                appendLine(formatKeyValueRow(remLbl, String.format(Locale.US, "%.2f DH", rem), width))
            }
            if (isDeliveryNote) {
                appendLine(dash)
                appendLine("Signature destinataire :")
                appendLine()
            }
            appendLine(dash)
            wrapText(company.footer, width).forEach { appendLine(it) }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun printViaBluetooth(
        context: Context,
        deviceAddress: String,
        receiptText: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!hasBluetoothPermission(context)) {
            return@withContext Result.failure(SecurityException("Bluetooth permission required"))
        }
        runCatching {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = manager?.adapter ?: error("Bluetooth non disponible")
            val device = adapter.getRemoteDevice(deviceAddress)
            val socket: BluetoothSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.use { s ->
                s.connect()
                val bytes = ByteArrayOutputStream().apply {
                    write(byteArrayOf(0x1B, 0x40))
                    write(receiptText.toByteArray(Charsets.UTF_8))
                    write(byteArrayOf(0x0A, 0x0A, 0x0A))
                    write(byteArrayOf(0x1D, 0x56, 0x41, 0x10))
                }.toByteArray()
                s.outputStream.write(bytes)
                s.outputStream.flush()
            }
        }
    }

    fun shareReceiptText(
        context: Context,
        invoiceNumber: String,
        receiptText: String,
        documentType: DocumentType = DocumentType.INVOICE
    ) {
        val label = if (documentType == DocumentType.DELIVERY_NOTE) "Bon de livraison" else "Facture"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "$label $invoiceNumber - ALLOU FOOD")
            putExtra(Intent.EXTRA_TEXT, receiptText)
        }
        context.startActivity(Intent.createChooser(intent, "Partager / Imprimer"))
    }
}
