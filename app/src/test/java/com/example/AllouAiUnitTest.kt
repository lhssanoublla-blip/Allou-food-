package com.example

import com.example.ai.AiErrorClassifier
import com.example.ai.AiInsightReport
import com.example.data.local.CustomerEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.ProductEntity
import com.example.ui.AllouUiState
import com.example.ui.BusinessSnapshotBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AllouAiUnitTest {

    @Test
    fun insightReportFromJson_parsesStructuredBilingualFields() {
        val raw = """
            {
              "summary": "المبيعات مستقرة مع هامش ربح إيجابي.",
              "healthLevel": "warning",
              "keyFindings": ["CA total : 1200 DH", "Bénéfice net : 350 DH"],
              "restockPriorities": ["Muesli Fruits Secs (2 / min 10)"],
              "debtFollowUps": ["Épicerie Atlas : 400 DH"],
              "nextActions": ["Réapprovisionner Muesli", "Relancer Atlas"]
            }
        """.trimIndent()

        val report = AiInsightReport.fromJson(raw)
        assertEquals("المبيعات مستقرة مع هامش ربح إيجابي.", report.summary)
        assertEquals("warning", report.healthLevel)
        assertEquals(2, report.keyFindings.size)
        assertEquals(1, report.restockPriorities.size)
        assertEquals("Épicerie Atlas : 400 DH", report.debtFollowUps.first())
        assertEquals(2, report.nextActions.size)
    }

    @Test
    fun errorClassifier_neverTreatsGenericOrInvalidErrorsAsTransient() {
        assertFalse(AiErrorClassifier.isTransient(IllegalArgumentException("bad input")))
        assertFalse(AiErrorClassifier.isTransient(IllegalStateException("App Check failed 403")))
    }

    @Test
    fun businessSnapshotBuilder_includesRealMetricsLowStockAndDebtors() {
        val product = ProductEntity(
            id = 1L,
            sku = "MUE-01",
            nameAr = "مويسلي",
            nameFr = "Muesli",
            netWeightG = 500,
            purchasePriceDh = 14.0,
            wholesalePriceDh = 22.0,
            retailPriceDh = 28.0,
            currentStock = 2.0,
            minimumStock = 10.0,
            createdAt = "2026-01-01"
        )
        val customer = CustomerEntity(
            id = 5L,
            name = "Épicerie Nour",
            createdAt = "2026-01-01"
        )
        val invoice = InvoiceEntity(
            id = 10L,
            invoiceNumber = "AF-2026-0001",
            invoiceType = "sale",
            customerId = 5L,
            invoiceDate = "2026-12-24 10:00",
            subtotalDh = 220.0,
            totalDh = 220.0,
            paidDh = 100.0,
            status = "confirmed",
            createdAt = "2026-12-24 10:00"
        )
        val item = InvoiceItemEntity(
            id = 100L,
            invoiceId = 10L,
            productId = 1L,
            quantity = 10.0,
            unitPriceDh = 22.0,
            unitCostDh = 14.0,
            lineTotalDh = 220.0
        )
        val expense = ExpenseEntity(
            id = 1L,
            expenseDate = "2026-12-24",
            category = "transport",
            description = "Fuel",
            amountDh = 30.0
        )

        val state = AllouUiState(
            products = listOf(product),
            customers = listOf(customer),
            invoices = listOf(invoice),
            invoiceItems = listOf(item),
            expenses = listOf(expense)
        )

        val snapshot = BusinessSnapshotBuilder.build(state)
        assertTrue(snapshot.contains("Confirmed Invoices: 1"))
        assertTrue(snapshot.contains("Muesli"))
        assertTrue(snapshot.contains("Épicerie Nour"))
        assertTrue(snapshot.contains("transport"))
        assertTrue(snapshot.contains("220.00") || snapshot.contains("220,00"))
        assertTrue(snapshot.contains("140.00") || snapshot.contains("140,00"))
        assertTrue(snapshot.contains("50.00") || snapshot.contains("50,00"))
    }
}
