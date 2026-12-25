package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.AllouBackupManager
import com.example.data.AllouRepository
import com.example.data.CartItemModel
import com.example.data.local.AllouDatabase
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.ui.AllouUiState
import com.example.ui.util.CompanyInvoiceInfo
import com.example.ui.util.FormatUtils
import com.example.ui.util.InvoicePdfExporter
import com.example.ui.util.ReportExporter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONArray
import org.json.JSONObject
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

/**
 * ALLOU FOOD v3.0 — Phase 2 Automated Functional Audit Suite.
 *
 * NOTE: All products, customers, invoices, and expenses inserted in these tests
 * are isolated UNIT-TEST DATA stored in ephemeral in-memory or temporary test SQLite files.
 * They are NOT production data and do NOT touch the app's shipped clean database.
 *
 * Hardware Bluetooth ESC/POS thermal printing and Android PrintManager UI dialogs
 * require a physical Android device and are NOT tested here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AllouAuditRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AllouDatabase
    private lateinit var repo: AllouRepository
    private val originalLocale = Locale.getDefault()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AllouDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(object : androidx.room.RoomDatabase.Callback() {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    db.setForeignKeyConstraintsEnabled(true)
                }
            })
            .build()
        repo = AllouRepository(db.allouDao(), db)
        runBlocking { repo.ensureSeeded() }
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
        db.close()
    }

    // 1. Locale-safe decimal parsing & input formatting
    @Test
    fun localeDecimalHelpers_handleFrenchAndArabicDecimals() {
        Locale.setDefault(Locale.forLanguageTag("fr-FR"))
        assertEquals("45.80", FormatUtils.formatInputDecimal(45.8))
        assertEquals(45.8, FormatUtils.parseDecimal("45,80")!!, 0.0001)
        assertEquals(45.8, FormatUtils.parseDecimal("45.80")!!, 0.0001)
        assertEquals(45.8, FormatUtils.parseDecimal("45٫80")!!, 0.0001)
        assertEquals("12.34", FormatUtils.filterDecimalInput("12,3.4abc"))
        assertEquals("12.34", FormatUtils.filterDecimalInput("12٫34"))
    }

    @Test
    fun sanitizeFileName_replacesSlashesAndUnsafeChars() {
        val safe = FormatUtils.sanitizeFileName("AF/2026\\0001:test*")
        assertFalse(safe.contains('/'))
        assertFalse(safe.contains('\\'))
        assertEquals("AF_2026_0001_test_", safe)
    }

    // 2. Database Migration v1 -> v2 Integrity
    @Test
    fun migration1To2_removesFakeBaselines_flagsLegacyDemo_andAddsNewColumns() {
        val tempFile = File.createTempFile("allou_v1_migration_test", ".db", context.cacheDir)
        tempFile.delete()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(tempFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE products (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sku TEXT NOT NULL, name_ar TEXT NOT NULL, name_fr TEXT NOT NULL, category_id INTEGER, net_weight_g INTEGER NOT NULL, sale_unit TEXT NOT NULL, wholesale_price_dh REAL NOT NULL, retail_price_dh REAL NOT NULL, current_stock REAL NOT NULL, barcode TEXT, is_active INTEGER NOT NULL, created_at TEXT NOT NULL)"
                        )
                        db.execSQL(
                            "CREATE TABLE stock_movements (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, item_type TEXT NOT NULL, raw_material_id INTEGER, product_id INTEGER, movement_type TEXT NOT NULL, quantity REAL NOT NULL, unit TEXT NOT NULL, movement_date TEXT NOT NULL, reference_type TEXT, reference_id INTEGER, notes TEXT, created_by INTEGER)"
                        )
                        db.execSQL(
                            "CREATE TABLE invoices (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, invoice_number TEXT NOT NULL, invoice_type TEXT NOT NULL, customer_id INTEGER, invoice_date TEXT NOT NULL, subtotal_dh REAL NOT NULL, discount_dh REAL NOT NULL, total_dh REAL NOT NULL, paid_dh REAL NOT NULL, payment_status TEXT NOT NULL, payment_method TEXT, notes TEXT, created_by INTEGER, print_count INTEGER NOT NULL, created_at TEXT NOT NULL)"
                        )
                        db.execSQL(
                            "CREATE TABLE expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, expense_date TEXT NOT NULL, category TEXT NOT NULL, description TEXT, amount_dh REAL NOT NULL, created_by INTEGER)"
                        )
                        db.execSQL(
                            "CREATE TABLE app_settings (setting_key TEXT PRIMARY KEY NOT NULL, setting_value TEXT NOT NULL)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val supportDb = helper.writableDatabase
        try {
            // Seed legacy v1 fake KPI baselines & sample invoice
            supportDb.execSQL("INSERT INTO app_settings VALUES ('kpi_sales_baseline', '50000')")
            supportDb.execSQL("INSERT INTO app_settings VALUES ('kpi_net_profit_baseline', '12000')")
            supportDb.execSQL("INSERT INTO app_settings VALUES ('company_name', 'ALLOU FOOD')")
            supportDb.execSQL(
                "INSERT INTO invoices (invoice_number, invoice_type, invoice_date, subtotal_dh, discount_dh, total_dh, paid_dh, payment_status, print_count, created_at) VALUES ('INV-2026-1001', 'sale', '2026-01-01 10:00', 500, 0, 500, 500, 'paid', 0, '2026-01-01 10:00')"
            )
            supportDb.execSQL(
                "INSERT INTO invoices (invoice_number, invoice_type, invoice_date, subtotal_dh, discount_dh, total_dh, paid_dh, payment_status, print_count, created_at) VALUES ('INV-2026-1002', 'sale', '2026-01-02 10:00', 300, 0, 300, 300, 'paid', 0, '2026-01-02 10:00')"
            )

            AllouDatabase.MIGRATION_1_2.migrate(supportDb)

            // Verify fake KPI baselines deleted, real setting preserved
            supportDb.query("SELECT COUNT(*) FROM app_settings WHERE setting_key IN ('kpi_sales_baseline', 'kpi_net_profit_baseline')").use { c ->
                c.moveToFirst()
                assertEquals(0, c.getInt(0))
            }
            supportDb.query("SELECT setting_value FROM app_settings WHERE setting_key = 'company_name'").use { c ->
                c.moveToFirst()
                assertEquals("ALLOU FOOD", c.getString(0))
            }
            // Verify INV-2026-1001 flagged is_demo = 1, INV-2026-1002 stays is_demo = 0
            supportDb.query("SELECT invoice_number, is_demo, status, sale_mode FROM invoices ORDER BY id").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("INV-2026-1001", c.getString(0))
                assertEquals(1, c.getInt(1))
                assertEquals("confirmed", c.getString(2))
                assertEquals("wholesale", c.getString(3))
                assertTrue(c.moveToNext())
                assertEquals("INV-2026-1002", c.getString(0))
                assertEquals(0, c.getInt(1))
            }
            // Verify activity_logs table created
            supportDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='activity_logs'").use { c ->
                assertTrue(c.moveToFirst())
            }
        } finally {
            helper.close()
            tempFile.delete()
        }
    }

    // 3. Foreign Key enforcement
    @Test
    fun foreignKeys_areEnforcedOnDatabase() = runBlocking {
        val dao = db.allouDao()
        var fkFailed = false
        try {
            dao.insertInvoiceItems(
                listOf(
                    InvoiceItemEntity(
                        invoiceId = 999999L,
                        productId = 1L,
                        quantity = 1.0,
                        unitPriceDh = 10.0,
                        lineTotalDh = 10.0
                    )
                )
            )
        } catch (_: Exception) {
            fkFailed = true
        }
        assertTrue("Expected FK constraint failure for orphan invoice_item", fkFailed)
    }

    // 4. Product CRUD (add, edit prices, duplicate SKU rejected, soft delete, null barcode uniqueness)
    @Test
    fun productCrud_addEditDuplicateRejectSoftDelete_andNullBarcodes() = runBlocking {
        val dao = db.allouDao()
        val addRes1 = repo.addProduct(
            nameAr = "تست منتج 1", nameFr = "Test Prod 1", sku = "TST-001", barcode = null,
            categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 10.0, wholesalePriceDh = 20.0, retailPriceDh = 25.0,
            initialStock = 30.0, minimumStock = 5.0
        )
        assertTrue(addRes1.isSuccess)
        val pid1 = addRes1.getOrThrow()

        // Second product with null barcode must succeed (SQLite allows multiple NULLs in unique index)
        val addRes2 = repo.addProduct(
            nameAr = "تست منتج 2", nameFr = "Test Prod 2", sku = "TST-002", barcode = "",
            categoryId = 1L, netWeightG = 250, saleUnit = "كيس",
            purchasePriceDh = 5.0, wholesalePriceDh = 12.0, retailPriceDh = 15.0,
            initialStock = 10.0, minimumStock = 2.0
        )
        assertTrue(addRes2.isSuccess)

        // Duplicate SKU must fail
        val dupSku = repo.addProduct(
            nameAr = "مكرر", nameFr = "Duplicate", sku = "TST-001", barcode = null,
            categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 10.0, wholesalePriceDh = 20.0, retailPriceDh = 25.0,
            initialStock = 0.0, minimumStock = 5.0
        )
        assertTrue(dupSku.isFailure)

        // Edit price
        val prod1 = dao.getProductById(pid1)!!
        val updRes = repo.updateProduct(prod1.copy(wholesalePriceDh = 22.5, retailPriceDh = 29.0))
        assertTrue(updRes.isSuccess)
        val updated = dao.getProductById(pid1)!!
        assertEquals(22.5, updated.wholesalePriceDh, 0.001)
        assertEquals(29.0, updated.retailPriceDh, 0.001)

        // Soft delete hides from active list while preserving row for historical FK integrity
        repo.deleteProduct(pid1)
        val activeProducts = repo.products.first()
        assertFalse(activeProducts.any { it.id == pid1 })
        assertNotNull(dao.getProductById(pid1))
    }

    // 5. Inventory operations & audit trail
    @Test
    fun inventoryOps_entryExitTransferPhysicalCount_andRawMaterialAdjust() = runBlocking {
        val dao = db.allouDao()
        val prodId = 1L
        repo.recordProductStockMovement(prodId, "in", 100.0, "Purchase delivery")
        assertEquals(100.0, dao.getProductById(prodId)!!.currentStock, 0.001)

        repo.recordProductStockMovement(prodId, "out", 25.0, "Damaged boxes")
        assertEquals(75.0, dao.getProductById(prodId)!!.currentStock, 0.001)

        repo.recordProductStockMovement(prodId, "transfer", 10.0, "Transfer to van")
        assertEquals(65.0, dao.getProductById(prodId)!!.currentStock, 0.001)

        repo.recordProductStockMovement(prodId, "count", 58.0, "Physical count")
        assertEquals(58.0, dao.getProductById(prodId)!!.currentStock, 0.001)

        // Raw material entry & count
        repo.adjustRawMaterialStock(1L, 200.0, "in", "Supplier stock")
        assertEquals(200.0, dao.getRawMaterialById(1L)!!.currentStock, 0.001)
        repo.adjustRawMaterialStock(1L, 180.0, "count", "Physical audit")
        assertEquals(180.0, dao.getRawMaterialById(1L)!!.currentStock, 0.001)

        val movements = repo.stockMovements.first()
        assertEquals(6, movements.size)
        assertTrue(movements.any { it.movementType == "count" && it.stockAfter == 58.0 })
    }

    // 6. POS checkout, oversell guard, stock decrement & unique sequential invoice numbers
    @Test
    fun posCheckout_oversellGuard_totals_payments_andMonotonicInvoiceNumbers() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 10.0, "Test stock")
        val p1 = dao.getProductById(1L)!!

        // Oversell rejected when allowNegativeStock = false
        val oversell = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(p1, quantity = 15, saleMode = "wholesale")),
            allowNegativeStock = false
        )
        assertTrue(oversell.isFailure)
        assertTrue(oversell.exceptionOrNull()?.message?.startsWith("INSUFFICIENT_STOCK") == true)
        assertEquals(10.0, dao.getProductById(1L)!!.currentStock, 0.001)

        // Valid wholesale sale with discount + extra fee + partial payment (walk-in null customer)
        val res1 = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(p1, quantity = 4, saleMode = "wholesale")), // 4 * 22.90 = 91.60
            discountDh = 1.60,
            extraExpenseDh = 10.0,
            paymentMethod = "cash",
            paidDhInput = 60.0,
            saleMode = "wholesale"
        )
        assertTrue(res1.isSuccess)
        val inv1 = res1.getOrThrow()
        assertNull(inv1.customerId)
        assertEquals(91.60, inv1.subtotalDh, 0.001)
        assertEquals(100.00, inv1.totalDh, 0.001)
        assertEquals(60.00, inv1.paidDh, 0.001)
        assertEquals("partial", inv1.paymentStatus)
        assertEquals(6.0, dao.getProductById(1L)!!.currentStock, 0.001)

        // Delete inv1 and ensure next invoice does NOT reuse inv1's number!
        repo.deleteInvoicePermanently(inv1.id)
        assertEquals(10.0, dao.getProductById(1L)!!.currentStock, 0.001)

        val res2 = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(p1, quantity = 2, saleMode = "retail")), // 2 * 28.00 = 56.00
            paymentMethod = "bank_transfer",
            paidDhInput = 56.0,
            saleMode = "retail"
        )
        assertTrue(res2.isSuccess)
        val inv2 = res2.getOrThrow()
        assertNotEquals(inv1.invoiceNumber, inv2.invoiceNumber)
        assertTrue(inv2.invoiceNumber.endsWith("0002"))
    }

    // 7. Invoice cancellation restores stock & excludes from confirmed sales/debt
    @Test
    fun invoiceCancellation_restoresStock_andExcludesFromFinancials() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(2L, "in", 20.0, "Test stock")
        val p2 = dao.getProductById(2L)!!
        val custId = repo.addCustomer("متجر النور", "Tanger", "0600000001")

        val inv = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(p2, quantity = 5, saleMode = "wholesale")),
            paymentMethod = "credit",
            paidDhInput = 0.0
        ).getOrThrow()
        assertEquals(15.0, dao.getProductById(2L)!!.currentStock, 0.001)

        val cancelRes = repo.cancelInvoice(inv.id, "Customer returned order")
        assertTrue(cancelRes.isSuccess)

        assertEquals(20.0, dao.getProductById(2L)!!.currentStock, 0.001)
        val cancelled = dao.getInvoiceById(inv.id)!!
        assertEquals("cancelled", cancelled.status)
        assertEquals("cancelled", cancelled.paymentStatus)

        val state = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first(),
            expenses = repo.expenses.first()
        )
        assertEquals(0.0, state.totalSalesDh, 0.001)
        assertEquals(0, state.totalInvoicesCount)
    }

    // 8. Customer debt, partial/full payment & real P&L calculation
    @Test
    fun customerDebtAndRealPnl_calculateCorrectly() = runBlocking {
        val dao = db.allouDao()
        // Product 1: purchase 14.50, wholesale 22.90
        repo.recordProductStockMovement(1L, "in", 50.0, "Stock")
        val p1 = dao.getProductById(1L)!!
        val custId = repo.addCustomer("Épicerie Atlas", "Rabat", "0611223344")

        val inv = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(p1, quantity = 10, saleMode = "wholesale")), // 229.00, COGS = 145.00
            discountDh = 9.0, // total = 220.00
            paymentMethod = "credit",
            paidDhInput = 100.0
        ).getOrThrow()

        // Remaining debt = 120.00
        repo.recordCustomerPayment(inv.id, 50.0, "cash", "PAY-1", "Partial")
        var updatedInv = dao.getInvoiceById(inv.id)!!
        assertEquals(150.0, updatedInv.paidDh, 0.001)
        assertEquals("partial", updatedInv.paymentStatus)

        // Overpayment capped to remaining (70.00)
        repo.recordCustomerPayment(inv.id, 500.0, "bank_transfer", "PAY-2", "Final")
        updatedInv = dao.getInvoiceById(inv.id)!!
        assertEquals(220.0, updatedInv.paidDh, 0.001)
        assertEquals("paid", updatedInv.paymentStatus)

        // Record operating expense (transport = 35.00)
        repo.addExpense("transport", 35.0, "Delivery fuel")

        val state = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first(),
            expenses = repo.expenses.first()
        )
        // Sales = 220.00, COGS = 10 * 14.50 = 145.00, Gross = 75.00, Expenses = 35.00, Net Profit = 40.00
        assertEquals(220.0, state.totalSalesDh, 0.001)
        assertEquals(145.0, state.totalCogsDh, 0.001)
        assertEquals(75.0, state.grossMarginDh, 0.001)
        assertEquals(35.0, state.totalExpensesDh, 0.001)
        assertEquals(40.0, state.netProfitDh, 0.001)
    }

    // 9. Independent 80mm thermal & A4 invoice contracts (filenames, dynamic height, labels)
    // NOTE: Native Skia PdfDocument rendering is not backed inside Robolectric JVM and is listed
    // under "Features requiring physical device testing" in the technical report.
    @Test
    fun invoiceExportContracts_independentFilenames_dynamicHeight_andPaymentLabels() = runBlocking {
        repo.updateSetting("invoice_prefix", "AF/2026/")
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 100.0, "Stock")
        val p1 = dao.getProductById(1L)!!
        val custId = repo.addCustomer("زبون طنجة — Client", "Tanger", "0622334455", "Rue Mohammed V")

        val inv = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(p1, quantity = 3, saleMode = "wholesale")),
            discountDh = 5.0,
            extraExpenseDh = 10.0,
            paymentMethod = "bank_transfer",
            paidDhInput = 50.0,
            notes = "Livraison matin — توصيل صباحاً"
        ).getOrThrow()

        val thermalName = InvoicePdfExporter.thermalPdfFileName(inv.invoiceNumber)
        val a4Name = InvoicePdfExporter.a4PdfFileName(inv.invoiceNumber)
        assertNotEquals(thermalName, a4Name)
        assertEquals("ALLOU_80mm_AF_2026_0001.pdf", thermalName)
        assertEquals("ALLOU_A4_AF_2026_0001.pdf", a4Name)

        val baseH = InvoicePdfExporter.calculateThermalHeightPt(
            itemCount = 1, hasCustomer = false, isCancelled = false, hasDiscount = false, hasExtraExpense = false
        )
        val fullH = InvoicePdfExporter.calculateThermalHeightPt(
            itemCount = 10, hasCustomer = true, isCancelled = true, hasDiscount = true, hasExtraExpense = true
        )
        assertTrue(baseH >= 380)
        assertTrue(fullH > baseH + 300)

        assertEquals("Espèces", InvoicePdfExporter.paymentMethodLabel("cash"))
        assertEquals("Virement bancaire", InvoicePdfExporter.paymentMethodLabel("bank_transfer"))
        assertEquals("Crédit", InvoicePdfExporter.paymentMethodLabel("credit"))
    }

    // 10. CSV Export UTF-8 BOM + Arabic/French preservation
    @Test
    fun csvExport_includesUtf8BomAndArabicFrenchText() {
        val file = ReportExporter.exportCsvReport(
            context = context,
            reportName = "ventes/2026",
            headers = listOf("N°", "المنتج", "Produit", "Total DH"),
            rows = listOf(listOf("INV-0001", "مويسلي بالفواكه", "Muesli Fruits Secs", "22.90"))
        )
        assertTrue(file.exists())
        val bytes = file.readBytes()
        // UTF-8 BOM = 0xEF, 0xBB, 0xBF
        assertEquals(0xEF.toByte(), bytes[0])
        assertEquals(0xBB.toByte(), bytes[1])
        assertEquals(0xBF.toByte(), bytes[2])
        val text = String(bytes, Charsets.UTF_8)
        assertTrue(text.contains("مويسلي بالفواكه"))
        assertTrue(text.contains("Muesli Fruits Secs"))
    }

    // 11. Offline persistence across DB close & reopen
    @Test
    fun offlinePersistence_survivesDatabaseRestart() = runBlocking {
        val fileDb = File.createTempFile("allou_persist_test", ".db", context.cacheDir)
        try {
            val db1 = Room.databaseBuilder(context, AllouDatabase::class.java, fileDb.absolutePath)
                .allowMainThreadQueries()
                .build()
            val repo1 = AllouRepository(db1.allouDao(), db1)
            repo1.ensureSeeded()
            repo1.recordProductStockMovement(1L, "in", 42.0, "Offline delivery")
            val custId = repo1.addCustomer("Offline Client", "Tétouan", "0655443322")
            repo1.updateSetting("language", "fr")
            db1.close()

            val db2 = Room.databaseBuilder(context, AllouDatabase::class.java, fileDb.absolutePath)
                .allowMainThreadQueries()
                .build()
            val dao2 = db2.allouDao()
            assertEquals(42.0, dao2.getProductById(1L)!!.currentStock, 0.001)
            assertTrue(dao2.getAllCustomersOnce().any { it.id == custId && it.name == "Offline Client" })
            assertEquals("fr", dao2.getSettingValue("language"))
            db2.close()
        } finally {
            fileDb.delete()
        }
    }

    // 12. Safe Demo Cleanup (creates backup, deletes only is_demo=1, preserves real sales & stock)
    @Test
    fun safeDemoCleanup_createsBackup_deletesOnlyDemo_andPreservesRealData() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 20.0, "Real stock")
        val p1 = dao.getProductById(1L)!!

        // Insert 1 real invoice
        val realInv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(p1, quantity = 3, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()

        // Insert 1 legacy demo invoice directly (simulating migrated v1 demo row)
        dao.insertInvoice(
            InvoiceEntity(
                invoiceNumber = "INV-2026-1001",
                invoiceType = "sale",
                invoiceDate = "2026-01-01 10:00",
                subtotalDh = 200.0,
                totalDh = 200.0,
                paidDh = 200.0,
                status = "confirmed",
                isDemo = 1,
                createdAt = "2026-01-01 10:00"
            )
        )

        val removedCount = repo.cleanDemoRecordsOnly(context)
        assertEquals(1, removedCount)

        // Real invoice & stock MUST be untouched
        assertNotNull(dao.getInvoiceById(realInv.id))
        assertEquals(17.0, dao.getProductById(1L)!!.currentStock, 0.001)
        assertFalse(dao.getAllInvoicesOnce().any { it.isDemo == 1 })

        // Backup file must have been created first
        val backupsDir = File(context.filesDir, "backups")
        assertTrue(backupsDir.exists() && backupsDir.listFiles()?.isNotEmpty() == true)
    }

    // 13. InventorySummary aligns with Dashboard valuation (purchasePriceDh when > 0)
    @Test
    fun inventorySummary_usesPurchasePriceMatchingDashboard() = runBlocking {
        repo.recordProductStockMovement(1L, "in", 10.0, "Valuation check")
        // Product 1: purchase 14.50, wholesale 22.90 -> 10 * 14.50 = 145.00
        val summary = repo.inventorySummary.first()
        val state = AllouUiState(
            products = repo.products.first(),
            rawMaterials = repo.rawMaterials.first()
        )
        assertEquals(145.0, summary.productsValueDh, 0.001)
        assertEquals(145.0, state.inventoryValueDh, 0.001)
    }

    // 14. Database Migration v2 -> v3 adds unit_cost_dh and backfills legacy invoice items
    @Test
    fun migration2To3_addsUnitCostDh_andBackfillsLegacyItemsFromProducts() {
        val tempFile = File.createTempFile("allou_v2_migration_test", ".db", context.cacheDir)
        tempFile.delete()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(tempFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE products (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sku TEXT NOT NULL, name_ar TEXT NOT NULL, name_fr TEXT NOT NULL, category_id INTEGER, net_weight_g INTEGER NOT NULL, sale_unit TEXT NOT NULL, purchase_price_dh REAL NOT NULL DEFAULT 0.0, wholesale_price_dh REAL NOT NULL, retail_price_dh REAL NOT NULL, current_stock REAL NOT NULL, minimum_stock REAL NOT NULL DEFAULT 10.0, barcode TEXT, is_active INTEGER NOT NULL, created_at TEXT NOT NULL)"
                        )
                        db.execSQL(
                            "CREATE TABLE invoices (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, invoice_number TEXT NOT NULL, invoice_type TEXT NOT NULL, customer_id INTEGER, invoice_date TEXT NOT NULL, subtotal_dh REAL NOT NULL, discount_dh REAL NOT NULL, extra_expense_dh REAL NOT NULL DEFAULT 0.0, total_dh REAL NOT NULL, paid_dh REAL NOT NULL, payment_status TEXT NOT NULL, payment_method TEXT, sale_mode TEXT NOT NULL DEFAULT 'wholesale', status TEXT NOT NULL DEFAULT 'confirmed', is_demo INTEGER NOT NULL DEFAULT 0, user_name TEXT, notes TEXT, created_by INTEGER, print_count INTEGER NOT NULL, created_at TEXT NOT NULL)"
                        )
                        db.execSQL(
                            "CREATE TABLE invoice_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, invoice_id INTEGER NOT NULL, product_id INTEGER NOT NULL, quantity REAL NOT NULL, unit_price_dh REAL NOT NULL, discount_dh REAL NOT NULL, line_total_dh REAL NOT NULL)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val supportDb = helper.writableDatabase
        try {
            supportDb.execSQL(
                "INSERT INTO products (id, sku, name_ar, name_fr, net_weight_g, sale_unit, purchase_price_dh, wholesale_price_dh, retail_price_dh, current_stock, minimum_stock, is_active, created_at) VALUES (1, 'MUE-1', 'مويسلي', 'Muesli', 500, 'علبة', 14.50, 22.90, 28.00, 50.0, 10.0, 1, '2026-01-01 10:00')"
            )
            supportDb.execSQL(
                "INSERT INTO invoices (id, invoice_number, invoice_type, invoice_date, subtotal_dh, discount_dh, total_dh, paid_dh, payment_status, print_count, created_at) VALUES (10, 'AF-2026-0001', 'sale', '2026-01-05 10:00', 114.50, 0, 114.50, 114.50, 'paid', 0, '2026-01-05 10:00')"
            )
            supportDb.execSQL(
                "INSERT INTO invoice_items (id, invoice_id, product_id, quantity, unit_price_dh, discount_dh, line_total_dh) VALUES (100, 10, 1, 5.0, 22.90, 0.0, 114.50)"
            )

            AllouDatabase.MIGRATION_2_3.migrate(supportDb)

            supportDb.query("SELECT unit_cost_dh FROM invoice_items WHERE id = 100").use { c ->
                assertTrue(c.moveToFirst())
                assertFalse(c.isNull(0))
                assertEquals(14.50, c.getDouble(0), 0.001)
            }
            // Subsequent product purchase price change must NOT mutate migrated historical snapshot
            supportDb.execSQL("UPDATE products SET purchase_price_dh = 19.00 WHERE id = 1")
            supportDb.query("SELECT unit_cost_dh FROM invoice_items WHERE id = 100").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(14.50, c.getDouble(0), 0.001)
            }
        } finally {
            helper.close()
            tempFile.delete()
        }
    }

    // 15. Historical profit snapshot stays frozen after product price edit; null falls back cleanly
    @Test
    fun historicalProfitSnapshot_preservedAfterPriceEdit_withNullFallback() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 40.0, "Stock")
        val p1 = dao.getProductById(1L)!! // purchasePriceDh = 14.50, wholesalePriceDh = 22.90

        // Sale 1 at purchase cost 14.50 (10 units * 22.90 = 229.00, COGS = 145.00, Gross = 84.00)
        val inv1 = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(p1, quantity = 10, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()
        val item1 = dao.getAllInvoiceItemsOnce().first { it.invoiceId == inv1.id }
        assertNotNull(item1.unitCostDh)
        assertEquals(14.50, item1.unitCostDh!!, 0.001)

        // Raise product purchase price from 14.50 -> 20.00
        val updatedP1 = p1.copy(purchasePriceDh = 20.00)
        assertTrue(repo.updateProduct(updatedP1).isSuccess)

        // Sale 2 at new purchase cost 20.00 (5 units * 22.90 = 114.50, COGS = 100.00, Gross = 14.50)
        val inv2 = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(updatedP1, quantity = 5, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()
        val item2 = dao.getAllInvoiceItemsOnce().first { it.invoiceId == inv2.id }
        assertEquals(20.00, item2.unitCostDh!!, 0.001)

        val stateSnapshot = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first(),
            expenses = repo.expenses.first()
        )
        // Total COGS = 145.00 + 100.00 = 245.00 (NOT 15 * 20 = 300.00!)
        assertEquals(343.50, stateSnapshot.totalSalesDh, 0.001)
        assertEquals(245.00, stateSnapshot.totalCogsDh, 0.001)
        assertEquals(98.50, stateSnapshot.grossMarginDh, 0.001)
        assertEquals(0, stateSnapshot.legacyCostFallbackItemsCount)

        // Legacy fallback: insert a synthetic item with unitCostDh = null; UI falls back to current purchasePriceDh (20.00)
        val invLegacy = dao.insertInvoice(
            InvoiceEntity(
                invoiceNumber = "LEG-2026-0001",
                invoiceType = "sale",
                invoiceDate = "2026-01-01 10:00",
                subtotalDh = 45.80,
                totalDh = 45.80,
                paidDh = 45.80,
                status = "confirmed",
                createdAt = "2026-01-01 10:00"
            )
        )
        dao.insertInvoiceItems(
            listOf(
                InvoiceItemEntity(
                    invoiceId = invLegacy,
                    productId = 1L,
                    quantity = 2.0,
                    unitPriceDh = 22.90,
                    unitCostDh = null,
                    lineTotalDh = 45.80
                )
            )
        )
        val stateWithLegacy = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first(),
            expenses = repo.expenses.first()
        )
        assertEquals(1, stateWithLegacy.legacyCostFallbackItemsCount)
        assertEquals(285.00, stateWithLegacy.totalCogsDh, 0.001) // 245.00 + (2 * 20.00 fallback)
    }

    // 16. Complete Backup -> Verify -> Reset -> Restore round-trip preserves all IDs, relations, balances & seq
    @Test
    fun fullBackupVerifyResetRestore_preservesIdsRelationshipsBalancesAndInvoiceSeq() = runBlocking {
        val dao = db.allouDao()
        repo.updateSetting("company_name", "ALLOU FOOD SARL")
        repo.updateSetting("invoice_prefix", "AF-2026-")
        repo.recordProductStockMovement(1L, "in", 30.0, "Initial audit stock")
        val p1 = dao.getProductById(1L)!!
        val custId = repo.addCustomer("Supermarché Nour", "Tanger", "0600112233", "Bd Pasteur")

        // Create invoice 1 with snapshot cost 14.50
        val inv1 = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(p1, quantity = 6, saleMode = "wholesale")), // 137.40
            discountDh = 7.40, // total 130.00
            paymentMethod = "credit",
            paidDhInput = 50.0,
            notes = "Commande test حفظ"
        ).getOrThrow()
        repo.recordCustomerPayment(inv1.id, 30.0, "cash", "REF-88", "Acompte 2")
        repo.addExpense("transport", 25.0, "Carburant")

        // Change product purchase price AFTER inv1 to confirm snapshot survives backup/restore
        repo.updateProduct(dao.getProductById(1L)!!.copy(purchasePriceDh = 19.00))

        // Capture baseline snapshot before backup
        val origProducts = dao.getAllProductsOnce()
        val origCustomers = dao.getAllCustomersOnce()
        val origInvoices = dao.getAllInvoicesOnce()
        val origItems = dao.getAllInvoiceItemsOnce()
        val origPayments = dao.getAllPaymentsOnce()
        val origMovements = dao.getAllStockMovementsOnce()
        val origExpenses = dao.getAllExpensesOnce()
        val origLogsCount = dao.getAllActivityLogsOnce().size
        val origSeq = dao.getSettingValue("last_invoice_seq")

        val backupFile = repo.createJsonBackupFile(context)
        val jsonText = backupFile.readText(Charsets.UTF_8)

        // Verify report
        val report = repo.verifyBackupJson(jsonText)
        assertTrue("Expected valid backup: ${report.errors}", report.isValid)
        assertEquals(AllouBackupManager.CURRENT_BACKUP_VERSION, report.backupVersion)
        assertEquals(origProducts.size, report.counts["products"])
        assertEquals(origCustomers.size, report.counts["customers"])
        assertEquals(origInvoices.size, report.counts["invoices"])
        assertEquals(origItems.size, report.counts["invoice_items"])
        assertEquals(origPayments.size, report.counts["payments"])
        assertEquals(origMovements.size, report.counts["stock_movements"])
        assertEquals(origExpenses.size, report.counts["expenses"])
        assertEquals(130.0, report.totalSalesDh, 0.001)
        assertEquals(80.0, report.totalPaidDh, 0.001)
        assertEquals(25.0, report.totalExpensesDh, 0.001)
        assertEquals(0, report.legacyCostFallbackItems)

        // Wipe/mutate DB to simulate reset or disaster
        dao.clearPayments()
        dao.clearInvoiceItems()
        dao.clearInvoices()
        dao.clearStockMovements()
        dao.clearExpenses()
        dao.clearCustomers()
        dao.updateProduct(dao.getProductById(1L)!!.copy(currentStock = 999.0))
        repo.updateSetting("company_name", "WIPED")
        repo.updateSetting("last_invoice_seq", "0")

        // Restore atomically
        val restoreRes = repo.restoreFullBackup(context, jsonText)
        assertTrue("Restore failed: ${restoreRes.exceptionOrNull()}", restoreRes.isSuccess)

        // Verify exact IDs, relationships, balances, cost snapshot & sequence
        assertEquals(origProducts.size, dao.getAllProductsOnce().size)
        assertEquals(24.0, dao.getProductById(1L)!!.currentStock, 0.001)
        assertEquals(19.00, dao.getProductById(1L)!!.purchasePriceDh, 0.001)
        assertEquals(origCustomers.map { it.id }, dao.getAllCustomersOnce().map { it.id })
        assertEquals(origInvoices.map { it.id }, dao.getAllInvoicesOnce().map { it.id })
        assertEquals(origItems.map { it.id }, dao.getAllInvoiceItemsOnce().map { it.id })
        assertEquals(14.50, dao.getAllInvoiceItemsOnce().first { it.invoiceId == inv1.id }.unitCostDh!!, 0.001)
        assertEquals(origPayments.map { it.id }, dao.getAllPaymentsOnce().map { it.id })
        assertEquals(origMovements.map { it.id }, dao.getAllStockMovementsOnce().map { it.id })
        assertEquals(origExpenses.map { it.id }, dao.getAllExpensesOnce().map { it.id })
        assertEquals("ALLOU FOOD SARL", dao.getSettingValue("company_name"))
        assertEquals(origSeq, dao.getSettingValue("last_invoice_seq"))
        assertTrue(dao.getAllActivityLogsOnce().size >= origLogsCount + 1)

        val restoredInv = dao.getInvoiceById(inv1.id)!!
        assertEquals(custId, restoredInv.customerId)
        assertEquals(130.0, restoredInv.totalDh, 0.001)
        assertEquals(80.0, restoredInv.paidDh, 0.001)
        assertEquals("partial", restoredInv.paymentStatus)

        // Verify pre-restore safety backup was created automatically
        val backupFiles = File(context.filesDir, "backups").listFiles().orEmpty()
        assertTrue(backupFiles.size >= 2)

        // Next invoice issued post-restore MUST NOT reuse inv1's number
        val p1Restored = dao.getProductById(1L)!!
        val inv2 = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(p1Restored, quantity = 1, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()
        assertNotEquals(inv1.invoiceNumber, inv2.invoiceNumber)
        assertTrue(inv2.invoiceNumber.endsWith("0002"))
    }

    // 17. Backup verification rejects unsupported sections, duplicate IDs/SKUs & broken FKs
    @Test
    fun backupVerification_rejectsUnsupportedSections_duplicates_andBrokenForeignKeys() = runBlocking {
        val validJson = repo.createJsonBackupFile(context).readText(Charsets.UTF_8)

        // Unsupported top-level section must NEVER be silently ignored
        val unknownSectionObj = JSONObject(validJson).apply {
            put("unsupported_recipes", JSONArray().put(JSONObject().put("id", 1)))
        }
        val unknownReport = repo.verifyBackupJson(unknownSectionObj.toString())
        assertFalse(unknownReport.isValid)
        assertTrue(unknownReport.errors.any { it.contains("Unsupported backup section") })

        // Duplicate product IDs/SKUs rejected
        val dupObj = JSONObject(validJson)
        val prods = dupObj.getJSONArray("products")
        prods.put(JSONObject(prods.getJSONObject(0).toString()))
        val dupReport = repo.verifyBackupJson(dupObj.toString())
        assertFalse(dupReport.isValid)
        assertTrue(dupReport.errors.any { it.contains("Duplicate") })

        // Broken foreign key in invoice_items rejected
        val fkObj = JSONObject(validJson).apply {
            put(
                "invoice_items",
                JSONArray().put(
                    JSONObject()
                        .put("id", 1)
                        .put("invoice_id", 99999)
                        .put("product_id", 88888)
                        .put("quantity", 1.0)
                        .put("unit_price_dh", 10.0)
                        .put("line_total_dh", 10.0)
                )
            )
            getJSONObject("counts").put("invoice_items", 1)
        }
        val fkReport = repo.verifyBackupJson(fkObj.toString())
        assertFalse(fkReport.isValid)
        assertTrue(fkReport.errors.any { it.contains("missing invoice_id=99999") })
        assertTrue(fkReport.errors.any { it.contains("missing product_id=88888") })

        // Restoring an invalid backup MUST fail cleanly without wiping existing data
        val beforeCount = db.allouDao().getAllProductsOnce().size
        val restoreFail = repo.restoreFullBackup(context, unknownSectionObj.toString())
        assertTrue(restoreFail.isFailure)
        assertEquals(beforeCount, db.allouDao().getAllProductsOnce().size)
    }
}
