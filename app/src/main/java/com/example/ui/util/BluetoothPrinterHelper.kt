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

    fun formatReceiptText(
        company: CompanyInvoiceInfo,
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity>,
        productsMap: Map<Long, ProductEntity>,
        customer: CustomerEntity?,
        paperWidthMm: Int = 80
    ): String {
        val width = if (paperWidthMm == 58) 32 else 42
        val dash = "-".repeat(width)
        val eq = "=".repeat(width)
        return buildString {
            appendLine(company.name)
            if (company.address.isNotBlank()) appendLine(company.address)
            if (company.phone.isNotBlank()) appendLine("Tel: ${company.phone}")
            if (company.email.isNotBlank()) appendLine(company.email)
            appendLine(dash)
            appendLine("FACTURE : ${invoice.invoiceNumber}")
            appendLine("DATE    : ${invoice.invoiceDate}")
            appendLine("PAIEMENT: ${InvoicePdfExporter.paymentMethodLabel(invoice.paymentMethod)}")
            if (customer != null) {
                appendLine("CLIENT  : ${customer.name}")
                if (!customer.phone.isNullOrBlank()) appendLine("TEL     : ${customer.phone}")
                if (!customer.city.isNullOrBlank()) appendLine("VILLE   : ${customer.city}")
            }
            if (invoice.status == "cancelled") {
                appendLine("*** FACTURE ANNULEE ***")
            }
            appendLine(dash)
            items.forEach { item ->
                val name = productsMap[item.productId]?.nameFr ?: "Produit #${item.productId}"
                val qty = FormatUtils.formatQty(item.quantity)
                val lineTot = String.format(Locale.US, "%.2f DH", item.lineTotalDh)
                val linePU = String.format(Locale.US, "%.2f", item.unitPriceDh)
                appendLine("$qty x $name")
                appendLine("   PU: $linePU DH  ->  $lineTot")
            }
            appendLine(dash)
            appendLine("SOUS-TOTAL : ${String.format(Locale.US, "%.2f DH", invoice.subtotalDh)}")
            if (invoice.discountDh > 0.0) {
                appendLine("REMISE     : -${String.format(Locale.US, "%.2f DH", invoice.discountDh)}")
            }
            if (invoice.extraExpenseDh > 0.0) {
                appendLine("FRAIS      : +${String.format(Locale.US, "%.2f DH", invoice.extraExpenseDh)}")
            }
            appendLine(eq)
            appendLine("TOTAL      : ${String.format(Locale.US, "%.2f DH", invoice.totalDh)}")
            appendLine("PAYE       : ${String.format(Locale.US, "%.2f DH", invoice.paidDh)}")
            val rem = (invoice.totalDh - invoice.paidDh).coerceAtLeast(0.0)
            if (rem > 0.009) {
                appendLine("RESTE DU   : ${String.format(Locale.US, "%.2f DH", rem)}")
            }
            appendLine(dash)
            appendLine(company.footer)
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

    fun shareReceiptText(context: Context, invoiceNumber: String, receiptText: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Facture $invoiceNumber - ALLOU FOOD")
            putExtra(Intent.EXTRA_TEXT, receiptText)
        }
        context.startActivity(Intent.createChooser(intent, "Partager / Imprimer"))
    }
}
