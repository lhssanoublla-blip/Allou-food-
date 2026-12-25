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
import com.example.ui.calculateInvoiceProfit
import com.example.ui.resolveItemUnitCostDh
import com.example.ui.util.BluetoothPrinterHelper
import com.example.ui.util.CompanyInvoiceInfo
import com.example.ui.util.DocumentType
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

    // 18. Per-invoice profit = selling total - purchase cost snapshot (packaging/stock already included in purchase price)
    @Test
    fun perInvoiceProfit_subtractsPurchaseSnapshotFromSale_andMatchesGrossMargin() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 30.0, "Stock")
        val p1 = dao.getProductById(1L)!! // purchase 14.50, wholesale 22.90

        // Invoice 1: 10 * 22.90 = 229.00, discount 9.00 -> total 220.00; cost = 145.00; profit = 75.00
        val inv1 = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(p1, quantity = 10, saleMode = "wholesale")),
            discountDh = 9.0,
            paymentMethod = "cash"
        ).getOrThrow()

        // Change purchase price later; inv1 profit must stay 75.00
        val p1Updated = dao.getProductById(1L)!!.copy(purchasePriceDh = 18.00)
        assertTrue(repo.updateProduct(p1Updated).isSuccess)

        // Invoice 2: 5 * 22.90 = 114.50; cost = 5 * 18.00 = 90.00; profit = 24.50
        val inv2 = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(p1Updated, quantity = 5, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()

        val state = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first(),
            expenses = repo.expenses.first()
        )
        assertEquals(145.00, state.invoiceCostDh(inv1.id), 0.001)
        assertEquals(75.00, state.invoiceProfitDh(inv1), 0.001)
        assertFalse(state.invoiceHasLegacyCostFallback(inv1.id))

        assertEquals(90.00, state.invoiceCostDh(inv2.id), 0.001)
        assertEquals(24.50, state.invoiceProfitDh(inv2), 0.001)

        val sumOfInvoiceProfits = state.confirmedInvoices.sumOf { state.invoiceProfitDh(it) }
        assertEquals(state.grossMarginDh, sumOfInvoiceProfits, 0.001)
        assertEquals(99.50, sumOfInvoiceProfits, 0.001)
    }

    // 19. Multi-item invoice profit margin (user example: fine oat flakes 6.50 -> 11.50 = 5.00 DH/u profit)
    @Test
    fun oatFlakesExample_perLineMarginAndTotalInvoiceProfit() = runBlocking {
        val dao = db.allouDao()
        val oatId = repo.addProduct(
            nameAr = "شوفان رقيق",
            nameFr = "Flocons d'avoine fins",
            sku = "OAT-FINE-TEST",
            barcode = null,
            categoryId = 1L,
            netWeightG = 500,
            saleUnit = "علبة",
            purchasePriceDh = 6.50,
            wholesalePriceDh = 11.50,
            retailPriceDh = 13.00,
            initialStock = 50.0,
            minimumStock = 10.0
        ).getOrThrow()
        repo.recordProductStockMovement(1L, "in", 20.0, "Stock")
        val oats = dao.getProductById(oatId)!!
        val p1 = dao.getProductById(1L)!! // purchase 14.50, wholesale 22.90 -> 8.40 DH/u profit

        // 10 * oats (sell 115.00, cost 65.00, profit 50.00) + 5 * p1 (sell 114.50, cost 72.50, profit 42.00)
        // Total sell = 229.50, Total cost = 137.50, Total summed profit = 92.00 DH
        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(
                CartItemModel(oats, quantity = 10, saleMode = "wholesale"),
                CartItemModel(p1, quantity = 5, saleMode = "wholesale")
            ),
            paymentMethod = "cash"
        ).getOrThrow()

        val state = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first(),
            expenses = repo.expenses.first()
        )
        assertEquals(137.50, state.invoiceCostDh(inv.id), 0.001)
        assertEquals(92.00, state.invoiceProfitDh(inv), 0.001)
        assertEquals((92.00 / 229.50) * 100.0, state.invoiceMarginPercent(inv), 0.01)

        // Verify per-item snapshot profit sums identically to total invoice profit
        val items = state.invoiceItems.filter { it.invoiceId == inv.id }
        val summedLineProfit = items.sumOf { (it.unitPriceDh - (it.unitCostDh ?: 0.0)) * it.quantity }
        assertEquals(92.00, summedLineProfit, 0.001)

        // Check single-item oat margin % (5.00 / 11.50 = 43.48%)
        val oatItem = items.first { it.productId == oatId }
        assertEquals(5.00, oatItem.unitPriceDh - oatItem.unitCostDh!!, 0.001)
        assertEquals(43.48, ((oatItem.unitPriceDh - oatItem.unitCostDh) / oatItem.unitPriceDh) * 100.0, 0.05)
    }

    // 20. Phase 4: Inventory valuation uses ONLY product purchase costs (no raw materials, no wholesale fallback)
    @Test
    fun inventoryValuation_excludesRawMaterials_andUsesPurchaseCostOnly() = runBlocking {
        repo.recordProductStockMovement(1L, "in", 10.0, "P1 priced") // purchase 14.50 -> 145.00
        repo.addProduct(
            nameAr = "منتج بدون تكلفة",
            nameFr = "Produit sans cout",
            sku = "NO-COST-P4",
            barcode = null,
            categoryId = 1L,
            netWeightG = 250,
            saleUnit = "علبة",
            purchasePriceDh = 0.0,
            wholesalePriceDh = 30.0, // MUST NOT be used as fallback!
            retailPriceDh = 35.0,
            initialStock = 5.0,
            minimumStock = 1.0
        ).getOrThrow()
        repo.addRawMaterial(
            nameAr = "مادة خام",
            nameFr = "Matiere brute",
            code = "RM-P4",
            unit = "Kg",
            costDh = 50.0,
            initialStock = 10.0, // 500.00 DH MUST NOT inflate distribution stock value
            minStock = 2.0
        )

        val summary = repo.inventorySummary.first()
        val state = AllouUiState(
            products = repo.products.first(),
            rawMaterials = repo.rawMaterials.first()
        )
        assertEquals(145.0, summary.productsValueDh, 0.001)
        assertEquals(145.0, state.inventoryValueDh, 0.001)
        assertEquals(1, state.productsMissingCostCount)
    }

    // 21. Phase 4: Profit display guard reports missing cost data honestly
    @Test
    fun hasCompleteCostData_falseWhenProductCostMissing_trueWhenRecorded() = runBlocking {
        val dao = db.allouDao()
        val noCostId = repo.addProduct(
            nameAr = "منتج تجريبي",
            nameFr = "Sans prix achat",
            sku = "MISSING-COST-P4",
            barcode = null,
            categoryId = 1L,
            netWeightG = 500,
            saleUnit = "علبة",
            purchasePriceDh = 0.0,
            wholesalePriceDh = 20.0,
            retailPriceDh = 25.0,
            initialStock = 10.0,
            minimumStock = 1.0
        ).getOrThrow()
        val noCostProd = dao.getProductById(noCostId)!!

        val invMissing = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(noCostProd, quantity = 2, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()

        val stateMissing = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first()
        )
        assertFalse(stateMissing.hasCompleteCostData)
        assertFalse(stateMissing.invoiceHasCompleteCostData(invMissing.id))
        assertEquals(1, stateMissing.missingCostItemsCount)

        // Cancel the missing-cost invoice and sell a product with real purchase cost
        repo.cancelInvoice(invMissing.id, "Test cleanup").getOrThrow()
        repo.recordProductStockMovement(1L, "in", 5.0, "Stock")
        val priced = dao.getProductById(1L)!!
        val invOk = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(priced, quantity = 2, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()

        val stateOk = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first()
        )
        assertTrue(stateOk.hasCompleteCostData)
        assertTrue(stateOk.invoiceHasCompleteCostData(invOk.id))
        assertEquals(0, stateOk.missingCostItemsCount)
    }

    // 22. Phase 4: Document type separation (INVOICE vs DELIVERY_NOTE) without contradictory titles
    @Test
    fun documentTypeSeparation_invoiceVsDeliveryNote_titlesAndFilenames() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 10.0, "Stock")
        val p1 = dao.getProductById(1L)!!
        val custId = repo.addCustomer("Client Test BL", "Tanger", "0600000000", "Quartier Centre", "grossiste", "")
        val customer = dao.getAllCustomersOnce().first { it.id == custId }
        val inv = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(p1, quantity = 4, saleMode = "wholesale")),
            paymentMethod = "credit",
            paidDhInput = 30.0
        ).getOrThrow()
        val items = dao.getInvoiceItemsByInvoiceId(inv.id)
        val productsMap = dao.getAllProductsOnce().associateBy { it.id }

        // Titles & filenames strictly distinct
        assertEquals("FACTURE", InvoicePdfExporter.documentTitleFr(DocumentType.INVOICE))
        assertEquals("BON DE LIVRAISON", InvoicePdfExporter.documentTitleFr(DocumentType.DELIVERY_NOTE))
        assertEquals("ALLOU_80mm_${inv.invoiceNumber}.pdf", InvoicePdfExporter.thermalPdfFileName(inv.invoiceNumber, DocumentType.INVOICE))
        assertEquals("ALLOU_BL_80mm_${inv.invoiceNumber}.pdf", InvoicePdfExporter.thermalPdfFileName(inv.invoiceNumber, DocumentType.DELIVERY_NOTE))
        assertEquals("ALLOU_A4_${inv.invoiceNumber}.pdf", InvoicePdfExporter.a4PdfFileName(inv.invoiceNumber, DocumentType.INVOICE))
        assertEquals("ALLOU_BL_A4_${inv.invoiceNumber}.pdf", InvoicePdfExporter.a4PdfFileName(inv.invoiceNumber, DocumentType.DELIVERY_NOTE))

        // Thermal receipt text: INVOICE vs DELIVERY_NOTE
        val company = CompanyInvoiceInfo(name = "ALLOU FOOD", address = "Tanger", phone = "0539000000")
        val invoiceText = BluetoothPrinterHelper.formatReceiptText(company, inv, items, productsMap, customer, 80, DocumentType.INVOICE)
        val blText = BluetoothPrinterHelper.formatReceiptText(company, inv, items, productsMap, customer, 80, DocumentType.DELIVERY_NOTE)

        assertTrue(invoiceText.contains("FACTURE"))
        assertFalse(invoiceText.contains("BON DE LIVRAISON"))
        assertTrue(invoiceText.contains("RESTE DU"))

        assertTrue(blText.contains("BON DE LIVRAISON"))
        assertFalse(blText.contains("FACTURE"))
        assertTrue(blText.contains("LIVRE A"))
        assertTrue(blText.contains("RESTE A ENC"))
        assertTrue(blText.contains("Signature destinataire"))
        // Credit sale remaining balance must match: (4 * 22.90) - 30.00 = 61.60 DH
        assertTrue(blText.contains("61.60 DH"))
    }

    // 23. Phase 4: Historical invoice prices & costs never change when product catalog prices are edited
    @Test
    fun historicalInvoicePrices_unchangedWhenProductSellOrPurchasePriceEdited() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 20.0, "Stock")
        val orig = dao.getProductById(1L)!! // purchase 14.50, wholesale 22.90, retail 27.00

        val oldInv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(orig, quantity = 5, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()

        // Edit catalog prices (purchase, wholesale, and retail)
        val edited = dao.getProductById(1L)!!.copy(
            purchasePriceDh = 16.00,
            wholesalePriceDh = 25.50,
            retailPriceDh = 30.00
        )
        assertTrue(repo.updateProduct(edited).isSuccess)

        val newInv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(dao.getProductById(1L)!!, quantity = 2, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()

        val oldItem = dao.getInvoiceItemsByInvoiceId(oldInv.id).single()
        val newItem = dao.getInvoiceItemsByInvoiceId(newInv.id).single()

        assertEquals(22.90, oldItem.unitPriceDh, 0.001)
        assertEquals(14.50, oldItem.unitCostDh!!, 0.001)
        assertEquals(114.50, dao.getInvoiceById(oldInv.id)!!.totalDh, 0.001)

        assertEquals(25.50, newItem.unitPriceDh, 0.001)
        assertEquals(16.00, newItem.unitCostDh!!, 0.001)
        assertEquals(51.00, dao.getInvoiceById(newInv.id)!!.totalDh, 0.001)
    }

    // 24. Phase 4: Customer balances & payment history sync accurately across partial payments
    @Test
    fun customerBalances_syncWithPartialPaymentsAcrossMultipleInvoices() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 30.0, "Stock")
        val p1 = dao.getProductById(1L)!! // wholesale 22.90
        val custId = repo.addCustomer("Magasin Atlas", "Tetouan", "0611223344", "Av. Mohammed V", "grossiste", "")

        // Invoice 1: 10 * 22.90 = 229.00, credit with 0 paid initially
        val inv1 = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(p1, quantity = 10, saleMode = "wholesale")),
            paymentMethod = "credit",
            paidDhInput = 0.0
        ).getOrThrow()

        // Invoice 2: 5 * 22.90 = 114.50, credit with 14.50 deposit
        val inv2 = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(dao.getProductById(1L)!!, quantity = 5, saleMode = "wholesale")),
            paymentMethod = "credit",
            paidDhInput = 14.50
        ).getOrThrow()

        // Partial payments: 100.00 cash on inv1 + 50.00 bank_transfer on inv1 + 40.00 cash on inv2
        repo.recordCustomerPayment(inv1.id, 100.0, "cash", "REF-1", "Tranche 1")
        repo.recordCustomerPayment(inv1.id, 50.0, "bank_transfer", "VIR-2", "Tranche 2")
        repo.recordCustomerPayment(inv2.id, 40.0, "cash", "REF-3", "Acompte")

        val state = AllouUiState(
            customers = repo.customers.first(),
            invoices = repo.invoices.first(),
            payments = repo.payments.first()
        )
        assertEquals(343.50, state.customerTotalPurchases(custId), 0.001)
        assertEquals(204.50, state.customerTotalPaid(custId), 0.001)
        assertEquals(139.00, state.customerBalanceDue(custId), 0.001)
        assertEquals(139.00, state.totalReceivablesDh, 0.001)

        // Verify payment history entries: 1 deposit + 3 partial payments = 4 records
        val custInvIds = setOf(inv1.id, inv2.id)
        assertEquals(4, state.payments.count { custInvIds.contains(it.invoiceId) })
        assertEquals("partial", dao.getInvoiceById(inv1.id)!!.paymentStatus)
        assertEquals("partial", dao.getInvoiceById(inv2.id)!!.paymentStatus)
    }

    // 25. Phase 5: A4 pagination planner splits multi-page rows & reserves summary page accurately
    @Test
    fun a4Pagination_multiPageSplitsRowsAndReservesSummaryPage() {
        // Case A: empty items fits on 1 page
        val emptyPlan = InvoicePdfExporter.planA4Pagination(
            rowHeightsPt = emptyList(),
            firstPageAvailablePt = 400f,
            continuationAvailablePt = 600f,
            summaryBlockHeightPt = 160f
        )
        assertEquals(1, emptyPlan.totalPages)
        assertFalse(emptyPlan.totalsOnSeparatePage)

        // Case B: rows fit on page 1, summary fits too -> 1 page total
        val singlePlan = InvoicePdfExporter.planA4Pagination(
            rowHeightsPt = List(5) { 30f },
            firstPageAvailablePt = 350f,
            continuationAvailablePt = 600f,
            summaryBlockHeightPt = 160f
        )
        assertEquals(1, singlePlan.itemRanges.size)
        assertEquals(0..4, singlePlan.itemRanges[0])
        assertFalse(singlePlan.totalsOnSeparatePage)
        assertEquals(1, singlePlan.totalPages)

        // Case C: rows fit on page 1 (240pt), but summary (160pt) exceeds remaining space (300pt) -> page 2 for totals
        val splitSummaryPlan = InvoicePdfExporter.planA4Pagination(
            rowHeightsPt = List(8) { 30f },
            firstPageAvailablePt = 300f,
            continuationAvailablePt = 600f,
            summaryBlockHeightPt = 160f
        )
        assertEquals(1, splitSummaryPlan.itemRanges.size)
        assertTrue(splitSummaryPlan.totalsOnSeparatePage)
        assertEquals(2, splitSummaryPlan.totalPages)

        // Case D: 35 rows split across multiple pages with contiguous coverage and no gaps
        val multiRows = List(35) { 28f }
        val multiPlan = InvoicePdfExporter.planA4Pagination(
            rowHeightsPt = multiRows,
            firstPageAvailablePt = 280f,      // 10 rows on page 1
            continuationAvailablePt = 420f,   // 15 rows on continuation pages
            summaryBlockHeightPt = 160f
        )
        val flattened = multiPlan.itemRanges.flatMap { it.toList() }
        assertEquals((0 until 35).toList(), flattened)
        assertEquals(3, multiPlan.itemRanges.size) // 10 + 15 + 10
        // Page 3 has 10 * 28 = 280pt, 280 + 160 = 440pt > 420pt -> summary pushed to page 4
        assertTrue(multiPlan.totalsOnSeparatePage)
        assertEquals(4, multiPlan.totalPages)
    }

    // 26. Phase 5: Thermal text wrapping preserves long French & Arabic names without clipping or overlap
    @Test
    fun thermalWrapping_longFrenchAndArabicNames_neverClipOrOverlap() = runBlocking {
        val longFr = "Muesli Granola Bio aux Fruits Secs Amandes Noisettes et Flocons d'Avoine Complet 900g"
        val longAr = "موسلي غرانولا طبيعي بالفواكه الجافة واللوز والبندق ورقائق الشوفان الكامل 900 غرام"

        // Line width constraints for 80mm (42) and 58mm (32)
        val wrapped80Fr = BluetoothPrinterHelper.wrapText(longFr, 42)
        val wrapped58Fr = BluetoothPrinterHelper.wrapText(longFr, 32)
        val wrapped80Ar = BluetoothPrinterHelper.wrapText(longAr, 42)

        assertTrue(wrapped80Fr.size >= 2)
        assertTrue(wrapped80Fr.all { it.length <= 42 })
        assertEquals(longFr, wrapped80Fr.joinToString(" "))

        assertTrue(wrapped58Fr.size >= 3)
        assertTrue(wrapped58Fr.all { it.length <= 32 })
        assertEquals(longFr, wrapped58Fr.joinToString(" "))

        assertTrue(wrapped80Ar.size >= 2)
        assertTrue(wrapped80Ar.all { it.length <= 42 })

        // Direction detection for PDF StaticLayout shaping
        assertTrue(InvoicePdfExporter.containsArabic(longAr))
        assertFalse(InvoicePdfExporter.containsArabic(longFr))

        // Full thermal receipt formatting keeps qty x unit price and line total on a separate clean line
        val dao = db.allouDao()
        val prodId = repo.addProduct(
            nameAr = longAr,
            nameFr = longFr,
            sku = "LONG-NAME-P5",
            barcode = null,
            categoryId = 1L,
            netWeightG = 900,
            saleUnit = "علبة",
            purchasePriceDh = 18.0,
            wholesalePriceDh = 32.5,
            retailPriceDh = 39.0,
            initialStock = 10.0,
            minimumStock = 1.0
        ).getOrThrow()
        val prod = dao.getProductById(prodId)!!
        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(prod, quantity = 3, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()
        val items = dao.getInvoiceItemsByInvoiceId(inv.id)
        val productsMap = dao.getAllProductsOnce().associateBy { it.id }

        val receipt80 = BluetoothPrinterHelper.formatReceiptText(
            company = CompanyInvoiceInfo(name = "ALLOU FOOD", address = "Tanger"),
            invoice = inv,
            items = items,
            productsMap = productsMap,
            customer = null,
            paperWidthMm = 80,
            documentType = DocumentType.INVOICE
        )
        assertTrue(receipt80.contains("3 x 32.50 DH"))
        assertTrue(receipt80.contains("97.50 DH"))
        assertTrue(receipt80.lines().any { it.contains("3 x 32.50 DH") && it.trimEnd().endsWith("97.50 DH") })
        // Wrapped lines from longFr should appear verbatim without ellipsis truncation
        assertFalse(receipt80.contains("..."))
        assertTrue(wrapped80Fr.all { receipt80.contains(it) })
    }

    // 27. Phase 5: Optional VAT guard omits TVA when 0% and computes included VAT without altering Total TTC
    @Test
    fun invoiceVatGuard_omitsWhenZero_andShowsIncludedVatWithoutChangingTotal() = runBlocking {
        // Pure VAT helpers
        assertNull(InvoicePdfExporter.calculateIncludedVatDh(120.0, 0.0))
        assertNull(InvoicePdfExporter.calculateAmountHtDh(120.0, 0.0))
        assertEquals(20.0, InvoicePdfExporter.calculateIncludedVatDh(120.0, 20.0)!!, 0.001)
        assertEquals(100.0, InvoicePdfExporter.calculateAmountHtDh(120.0, 20.0)!!, 0.001)

        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 10.0, "Stock")
        val p1 = dao.getProductById(1L)!! // wholesale 22.90
        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(p1, quantity = 5, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow() // total = 114.50
        val items = dao.getInvoiceItemsByInvoiceId(inv.id)
        val productsMap = dao.getAllProductsOnce().associateBy { it.id }

        // Default taxRatePercent = 0.0 -> NO TVA line
        val noVatText = BluetoothPrinterHelper.formatReceiptText(
            company = CompanyInvoiceInfo(name = "ALLOU FOOD", address = "Tanger", taxRatePercent = 0.0),
            invoice = inv,
            items = items,
            productsMap = productsMap,
            customer = null,
            paperWidthMm = 80,
            documentType = DocumentType.INVOICE
        )
        assertFalse(noVatText.contains("TVA"))
        assertTrue(noVatText.contains("114.50 DH"))

        // Configured taxRatePercent = 20.0 -> TVA incluse shown, TOTAL TTC unchanged (114.50 DH)
        val withVatText = BluetoothPrinterHelper.formatReceiptText(
            company = CompanyInvoiceInfo(name = "ALLOU FOOD", address = "Tanger", taxRatePercent = 20.0),
            invoice = inv,
            items = items,
            productsMap = productsMap,
            customer = null,
            paperWidthMm = 80,
            documentType = DocumentType.INVOICE
        )
        assertTrue(withVatText.contains("TVA INCL. (20%)"))
        assertTrue(withVatText.contains("19.08 DH")) // 114.50 - (114.50 / 1.2) = 19.0833
        assertTrue(withVatText.contains("TOTAL TTC"))
        assertTrue(withVatText.contains("114.50 DH"))
    }

    // 28. Phase 5: Status labels (paid/partial/credit/cancelled) & ICE shown only when configured
    @Test
    fun corporateInvoiceStatus_cashPartialCreditAndCancelled() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 30.0, "Stock")
        val p1 = dao.getProductById(1L)!!
        val custId = repo.addCustomer("Epicerie Nour", "Tanger", "0622334455", "Boulevard Pasteur", "grossiste", "")

        val paidInv = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(p1, quantity = 2, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()
        val partialInv = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(dao.getProductById(1L)!!, quantity = 4, saleMode = "wholesale")),
            paymentMethod = "credit",
            paidDhInput = 20.0
        ).getOrThrow()
        val creditInv = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(dao.getProductById(1L)!!, quantity = 2, saleMode = "wholesale")),
            paymentMethod = "credit",
            paidDhInput = 0.0
        ).getOrThrow()
        repo.cancelInvoice(creditInv.id, "Test cancel").getOrThrow()
        val cancelledInv = dao.getInvoiceById(creditInv.id)!!

        val unpaidCreditInv = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(dao.getProductById(1L)!!, quantity = 2, saleMode = "wholesale")),
            paymentMethod = "credit",
            paidDhInput = 0.0
        ).getOrThrow()

        assertEquals("PAYÉE", InvoicePdfExporter.paymentStatusLabelFr(paidInv))
        assertEquals("PAIEMENT PARTIEL", InvoicePdfExporter.paymentStatusLabelFr(partialInv))
        assertEquals("CRÉDIT / IMPAYÉ", InvoicePdfExporter.paymentStatusLabelFr(unpaidCreditInv))
        assertEquals("ANNULÉE", InvoicePdfExporter.paymentStatusLabelFr(cancelledInv))

        val items = dao.getInvoiceItemsByInvoiceId(partialInv.id)
        val productsMap = dao.getAllProductsOnce().associateBy { it.id }
        val customer = dao.getAllCustomersOnce().first { it.id == custId }

        // ICE omitted when blank, included when explicitly provided
        val noIce = BluetoothPrinterHelper.formatReceiptText(
            company = CompanyInvoiceInfo(name = "ALLOU FOOD", address = "Tanger", ice = ""),
            invoice = partialInv,
            items = items,
            productsMap = productsMap,
            customer = customer,
            paperWidthMm = 80,
            documentType = DocumentType.INVOICE
        )
        assertFalse(noIce.contains("ICE:"))

        val withIce = BluetoothPrinterHelper.formatReceiptText(
            company = CompanyInvoiceInfo(name = "ALLOU FOOD", address = "Tanger", ice = "002938475000012"),
            invoice = partialInv,
            items = items,
            productsMap = productsMap,
            customer = customer,
            paperWidthMm = 80,
            documentType = DocumentType.DELIVERY_NOTE
        )
        assertTrue(withIce.contains("ICE: 002938475000012"))
        assertTrue(withIce.contains("BON DE LIVRAISON"))
        assertFalse(withIce.contains("FACTURE"))
    }

    // 29. Phase 5.1: A4 table column ratios equal 0.48 / 0.13 / 0.20 / 0.19 and sum strictly to 1.00
    @Test
    fun a4ColumnRatios_sumToOne_andAllocateSafeHeaderWidths() {
        val desc = InvoicePdfExporter.A4_COL_DESC_RATIO
        val qty = InvoicePdfExporter.A4_COL_QTY_RATIO
        val pu = InvoicePdfExporter.A4_COL_PU_RATIO
        val tot = InvoicePdfExporter.A4_COL_TOT_RATIO

        assertEquals(0.48f, desc, 0.0001f)
        assertEquals(0.13f, qty, 0.0001f)
        assertEquals(0.20f, pu, 0.0001f)
        assertEquals(0.19f, tot, 0.0001f)
        assertEquals(1.00f, desc + qty + pu + tot, 0.0001f)

        // On A4 (595pt width - 2 * 36pt margins = 523pt content width)
        val contentW = 595f - 72f
        assertTrue(contentW * qty >= 67f)   // comfortable for QUANTITÉ
        assertTrue(contentW * pu >= 104f)   // comfortable for PRIX UNITAIRE
        assertTrue(contentW * tot >= 99f)   // comfortable for TOTAL (DH)
    }

    // --- Phase 6 Automated Verification Suite (7 Required Tests) ---

    // P6-1: 5 units purchased at 13.00 DH, sold at 22.90 DH -> purchase 65.00, sales 114.50, profit 49.50
    @Test
    fun phase6_muesliExample_exactPurchaseSalesAndProfit() = runBlocking {
        val dao = db.allouDao()
        val muesliId = repo.addProduct(
            nameAr = "موسلي 500غ",
            nameFr = "Muesli 500g",
            sku = "P6-MUE-500",
            barcode = null,
            categoryId = 1L,
            netWeightG = 500,
            saleUnit = "علبة",
            purchasePriceDh = 13.00,
            wholesalePriceDh = 22.90,
            retailPriceDh = 28.00,
            initialStock = 20.0,
            minimumStock = 2.0
        ).getOrThrow()
        val muesli = dao.getProductById(muesliId)!!

        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(muesli, quantity = 5, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()

        val items = dao.getInvoiceItemsByInvoiceId(inv.id)
        val productsMap = dao.getAllProductsOnce().associateBy { it.id }
        val summary = calculateInvoiceProfit(inv, items, productsMap)

        assertEquals(65.00, summary.totalPurchaseCostDh, 0.001)
        assertEquals(114.50, summary.totalSalesDh, 0.001)
        assertEquals(49.50, summary.totalProfitDh, 0.001)
        assertTrue(summary.hasCompleteCostData)
        assertFalse(summary.hasLegacyFallback)
        assertEquals(0, summary.missingCostItemsCount)
    }

    // P6-2: Multiple products -> total purchase cost, total sales, and total profit all exact
    @Test
    fun phase6_multipleProducts_exactTotalsAndProfit() = runBlocking {
        val dao = db.allouDao()
        val muesliId = repo.addProduct(
            nameAr = "موسلي 500غ", nameFr = "Muesli 500g", sku = "P6-MULTI-M",
            barcode = null, categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 13.00, wholesalePriceDh = 22.90, retailPriceDh = 28.00,
            initialStock = 20.0, minimumStock = 2.0
        ).getOrThrow()
        val oatId = repo.addProduct(
            nameAr = "شوفان رقيق", nameFr = "Avoine Fine", sku = "P6-MULTI-O",
            barcode = null, categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 6.50, wholesalePriceDh = 11.50, retailPriceDh = 14.00,
            initialStock = 20.0, minimumStock = 2.0
        ).getOrThrow()

        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(
                CartItemModel(dao.getProductById(muesliId)!!, quantity = 5, saleMode = "wholesale"), // cost 65.00, sale 114.50
                CartItemModel(dao.getProductById(oatId)!!, quantity = 10, saleMode = "wholesale")    // cost 65.00, sale 115.00
            ),
            discountDh = 9.50, // net product sales = 229.50 - 9.50 = 220.00
            paymentMethod = "cash"
        ).getOrThrow()

        val state = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first(),
            expenses = repo.expenses.first()
        )
        val summary = state.invoiceProfitSummary(inv)

        assertEquals(130.00, summary.totalPurchaseCostDh, 0.001)
        assertEquals(220.00, summary.totalSalesDh, 0.001)
        assertEquals(90.00, summary.totalProfitDh, 0.001)
        assertEquals(220.00, state.invoiceProductSalesDh(inv), 0.001)
        assertEquals(90.00, state.invoiceProfitDh(inv), 0.001)
        assertTrue(summary.hasCompleteCostData)
    }

    // P6-3: Adding delivery/transportation charges (extraExpenseDh) must NOT change product profit
    @Test
    fun phase6_deliveryCharges_excludedFromProductProfit() = runBlocking {
        val dao = db.allouDao()
        val muesliId = repo.addProduct(
            nameAr = "موسلي 500غ", nameFr = "Muesli 500g", sku = "P6-DELIV-M",
            barcode = null, categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 13.00, wholesalePriceDh = 22.90, retailPriceDh = 28.00,
            initialStock = 30.0, minimumStock = 2.0
        ).getOrThrow()
        val muesli = dao.getProductById(muesliId)!!

        val invNoDelivery = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(muesli, quantity = 5, saleMode = "wholesale")),
            extraExpenseDh = 0.0,
            paymentMethod = "cash"
        ).getOrThrow()
        val invWithDelivery = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(dao.getProductById(muesliId)!!, quantity = 5, saleMode = "wholesale")),
            extraExpenseDh = 50.0,
            paymentMethod = "cash"
        ).getOrThrow()

        assertEquals(114.50, invNoDelivery.totalDh, 0.001)
        assertEquals(164.50, invWithDelivery.totalDh, 0.001)

        val state = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first(),
            expenses = repo.expenses.first()
        )
        val noDelSummary = state.invoiceProfitSummary(invNoDelivery)
        val withDelSummary = state.invoiceProfitSummary(invWithDelivery)

        assertEquals(noDelSummary.totalPurchaseCostDh, withDelSummary.totalPurchaseCostDh, 0.001)
        assertEquals(noDelSummary.totalSalesDh, withDelSummary.totalSalesDh, 0.001)
        assertEquals(noDelSummary.totalProfitDh, withDelSummary.totalProfitDh, 0.001)
        assertEquals(49.50, withDelSummary.totalProfitDh, 0.001)
        assertEquals(99.00, state.grossMarginDh, 0.001)
    }

    // P6-4: Adding general operating expenses must NOT change product profit
    @Test
    fun phase6_generalExpenses_excludedFromProductProfit() = runBlocking {
        val dao = db.allouDao()
        val muesliId = repo.addProduct(
            nameAr = "موسلي 500غ", nameFr = "Muesli 500g", sku = "P6-EXP-M",
            barcode = null, categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 13.00, wholesalePriceDh = 22.90, retailPriceDh = 28.00,
            initialStock = 20.0, minimumStock = 2.0
        ).getOrThrow()

        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(dao.getProductById(muesliId)!!, quantity = 5, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()

        val beforeState = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first(),
            expenses = repo.expenses.first()
        )
        repo.addExpense("transport", 120.0, "Frais transport camion")
        repo.addExpense("other", 30.0, "Charges generales")

        val afterState = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first(),
            expenses = repo.expenses.first()
        )

        assertEquals(49.50, beforeState.invoiceProfitDh(inv), 0.001)
        assertEquals(49.50, afterState.invoiceProfitDh(inv), 0.001)
        assertEquals(49.50, afterState.grossMarginDh, 0.001)
        assertEquals(150.00, afterState.totalExpensesDh, 0.001)
        assertEquals(-100.50, afterState.netProfitDh, 0.001)
    }

    // P6-5: Editing a product's purchase price must NOT change historical invoice profit
    @Test
    fun phase6_editPurchasePrice_doesNotChangeHistoricalInvoiceProfit() = runBlocking {
        val dao = db.allouDao()
        val muesliId = repo.addProduct(
            nameAr = "موسلي 500غ", nameFr = "Muesli 500g", sku = "P6-HIST-M",
            barcode = null, categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 13.00, wholesalePriceDh = 22.90, retailPriceDh = 28.00,
            initialStock = 20.0, minimumStock = 2.0
        ).getOrThrow()
        val prod = dao.getProductById(muesliId)!!

        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(prod, quantity = 5, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()

        // Edit catalog purchase price from 13.00 -> 18.50 DH
        assertTrue(repo.updateProduct(prod.copy(purchasePriceDh = 18.50)).isSuccess)

        val state = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first(),
            expenses = repo.expenses.first()
        )
        val summary = state.invoiceProfitSummary(inv)

        assertEquals(65.00, summary.totalPurchaseCostDh, 0.001)
        assertEquals(114.50, summary.totalSalesDh, 0.001)
        assertEquals(49.50, summary.totalProfitDh, 0.001)
        assertFalse(summary.hasLegacyFallback)
    }

    // P6-6: Customer-facing documents never display purchase prices, costs, or profit figures
    @Test
    fun phase6_customerDocuments_neverExposePurchaseCostOrProfit() = runBlocking {
        val dao = db.allouDao()
        val muesliId = repo.addProduct(
            nameAr = "موسلي 500غ", nameFr = "Muesli 500g", sku = "P6-PRIV-M",
            barcode = null, categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 13.00, wholesalePriceDh = 22.90, retailPriceDh = 28.00,
            initialStock = 20.0, minimumStock = 2.0
        ).getOrThrow()
        val custId = repo.addCustomer("Client Confidentiel", "Tanger", "0611111111", "Centre", "grossiste", "")
        val customer = dao.getAllCustomersOnce().first { it.id == custId }
        val inv = repo.issueInvoice(
            customerId = custId,
            cartItems = listOf(CartItemModel(dao.getProductById(muesliId)!!, quantity = 5, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()
        val items = dao.getInvoiceItemsByInvoiceId(inv.id)
        val productsMap = dao.getAllProductsOnce().associateBy { it.id }
        val company = CompanyInvoiceInfo(name = "ALLOU FOOD", address = "Tanger", phone = "0539000000")

        val forbiddenTerms = listOf(
            "achat", "purchase", "coût", "cout", "bénéfice", "benefice",
            "marge", "profit", "الشراء", "الربح", "هامش",
            "13.00", "65.00", "49.50"
        )

        val docs = listOf(
            BluetoothPrinterHelper.formatReceiptText(company, inv, items, productsMap, customer, 80, DocumentType.INVOICE),
            BluetoothPrinterHelper.formatReceiptText(company, inv, items, productsMap, customer, 58, DocumentType.INVOICE),
            BluetoothPrinterHelper.formatReceiptText(company, inv, items, productsMap, customer, 80, DocumentType.DELIVERY_NOTE),
            BluetoothPrinterHelper.formatReceiptText(company, inv, items, productsMap, customer, 58, DocumentType.DELIVERY_NOTE)
        )
        for (doc in docs) {
            val lower = doc.lowercase(Locale.ROOT)
            for (term in forbiddenTerms) {
                assertFalse("Customer document leaked '$term':\n$doc", lower.contains(term.lowercase(Locale.ROOT)))
            }
        }

        // Also check InvoicePdfExporter.kt source contains zero cost/profit references
        val pdfSource = File("src/main/java/com/example/ui/util/InvoicePdfExporter.kt").takeIf { it.exists() }
            ?: File("app/src/main/java/com/example/ui/util/InvoicePdfExporter.kt")
        if (pdfSource.exists()) {
            val srcLower = pdfSource.readText(Charsets.UTF_8).lowercase(Locale.ROOT)
            listOf("unitcostdh", "purchasepricedh", "totalprofit", "bénéfice", "الربح", "total achat").forEach { token ->
                assertFalse("InvoicePdfExporter leaked forbidden token '$token'", srcLower.contains(token))
            }
        }
    }

    // P6-7: Missing purchase costs produce incomplete profit status
    @Test
    fun phase6_missingPurchaseCost_marksProfitIncomplete() = runBlocking {
        val dao = db.allouDao()
        val pricedId = repo.addProduct(
            nameAr = "موسلي 500غ", nameFr = "Muesli 500g", sku = "P6-INC-OK",
            barcode = null, categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 13.00, wholesalePriceDh = 22.90, retailPriceDh = 28.00,
            initialStock = 10.0, minimumStock = 1.0
        ).getOrThrow()
        val missingId = repo.addProduct(
            nameAr = "منتج بلا سعر شراء", nameFr = "Produit sans achat", sku = "P6-INC-ZERO",
            barcode = null, categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 0.0, wholesalePriceDh = 20.00, retailPriceDh = 25.00,
            initialStock = 10.0, minimumStock = 1.0
        ).getOrThrow()

        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(
                CartItemModel(dao.getProductById(pricedId)!!, quantity = 2, saleMode = "wholesale"),
                CartItemModel(dao.getProductById(missingId)!!, quantity = 3, saleMode = "wholesale")
            ),
            paymentMethod = "cash"
        ).getOrThrow()

        val state = AllouUiState(
            products = repo.products.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first()
        )
        val summary = state.invoiceProfitSummary(inv)

        assertFalse(summary.hasCompleteCostData)
        assertEquals(1, summary.missingCostItemsCount)
        assertFalse(state.invoiceHasCompleteCostData(inv.id))
        assertFalse(state.hasCompleteCostData)
    }

    // --- Phase 6.1 Regression Suite: Critical Purchase Cost Data Flow Fix (10 Required Tests) ---

    // P6.1-1: Purchase price transfers cleanly from shipped catalog to POS cart items
    @Test
    fun phase61_purchasePriceTransfersFromCatalogToPosCart() = runBlocking {
        val products = repo.products.first()
        assertEquals(6, products.size)
        val p1 = products.first { it.sku == "MUS-500-SEC" }   // purchase 14.50, wholesale 22.90
        val p5 = products.first { it.sku == "OAT-500-GROS" }  // purchase 8.50, wholesale 13.50

        val state = AllouUiState(
            products = products,
            allProducts = products,
            cartQuantities = mapOf(p1.id to 3, p5.id to 4),
            saleMode = "wholesale"
        )
        val cart = state.cartItems
        assertEquals(2, cart.size)
        assertEquals(14.50, cart.first { it.product.id == p1.id }.unitCostDh!!, 0.001)
        assertEquals(8.50, cart.first { it.product.id == p5.id }.unitCostDh!!, 0.001)
        // Cart cost = (3 * 14.50) + (4 * 8.50) = 43.50 + 34.00 = 77.50
        assertEquals(77.50, state.cartCostDh, 0.001)
        // Cart subtotal = (3 * 22.90) + (4 * 13.50) = 68.70 + 54.00 = 122.70
        assertEquals(122.70, state.cartSubtotalDh, 0.001)
        assertEquals(45.20, state.cartProfitDh, 0.001)
    }

    // P6.1-2: Purchase price is saved as unit_cost_dh on invoice creation (0.0 -> NULL, never selling price)
    @Test
    fun phase61_purchasePriceSavedCorrectlyOnInvoiceCreation() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 10.0, "Stock")
        val p1 = dao.getProductById(1L)!! // purchase 14.50, wholesale 22.90
        val zeroCostId = repo.addProduct(
            nameAr = "منتج بلا تكلفة", nameFr = "Sans cout", sku = "P61-ZERO",
            barcode = null, categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 0.0, wholesalePriceDh = 20.0, retailPriceDh = 25.0,
            initialStock = 10.0, minimumStock = 1.0
        ).getOrThrow()
        val pZero = dao.getProductById(zeroCostId)!!

        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(
                CartItemModel(p1, quantity = 2, saleMode = "wholesale"),
                CartItemModel(pZero, quantity = 1, saleMode = "wholesale")
            ),
            paymentMethod = "cash"
        ).getOrThrow()

        val items = dao.getInvoiceItemsByInvoiceId(inv.id)
        val savedP1 = items.first { it.productId == p1.id }
        val savedZero = items.first { it.productId == pZero.id }

        assertEquals(14.50, savedP1.unitCostDh!!, 0.001)
        assertNotEquals(savedP1.unitPriceDh, savedP1.unitCostDh)
        // Must store NULL (never 0.0 and never selling price 20.0) when catalog purchase cost is missing
        assertNull(savedZero.unitCostDh)
    }

    // P6.1-3: Real shipped ALLOU FOOD catalog produces non-zero COGS and exact gross profit
    @Test
    fun phase61_cogsNonZeroWithShippedCatalogProducts() = runBlocking {
        val dao = db.allouDao()
        // Stock all 6 real ALLOU FOOD products
        (1L..6L).forEach { repo.recordProductStockMovement(it, "in", 20.0, "Stock initial") }
        val p1 = dao.getProductById(1L)!! // purchase 14.50, wholesale 22.90
        val p2 = dao.getProductById(2L)!! // purchase 15.00, wholesale 22.90
        val p3 = dao.getProductById(3L)!! // purchase 16.50, wholesale 25.50
        val p4 = dao.getProductById(4L)!! // purchase 17.00, wholesale 26.00
        val p5 = dao.getProductById(5L)!! // purchase 8.50, wholesale 13.50
        val p6 = dao.getProductById(6L)!! // purchase 8.50, wholesale 13.50

        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(
                CartItemModel(p1, quantity = 3, saleMode = "wholesale"), // sell 68.70, cost 43.50
                CartItemModel(p2, quantity = 2, saleMode = "wholesale"), // sell 45.80, cost 30.00
                CartItemModel(p3, quantity = 2, saleMode = "wholesale"), // sell 51.00, cost 33.00
                CartItemModel(p4, quantity = 2, saleMode = "wholesale"), // sell 52.00, cost 34.00
                CartItemModel(p5, quantity = 4, saleMode = "wholesale"), // sell 54.00, cost 34.00
                CartItemModel(p6, quantity = 4, saleMode = "wholesale")  // sell 54.00, cost 34.00
            ),
            paymentMethod = "cash"
        ).getOrThrow()

        // Total sell = 325.50, Total COGS = 208.50, Total profit = 117.00
        val state = AllouUiState(
            products = repo.products.first(),
            allProducts = dao.getAllProductsOnce(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first()
        )
        assertTrue(state.totalCogsDh > 0.0)
        assertEquals(208.50, state.totalCogsDh, 0.001)
        assertEquals(325.50, state.totalProductSalesDh, 0.001)
        assertEquals(117.00, state.grossMarginDh, 0.001)
        assertEquals(117.00, state.invoiceProfitSummary(inv).totalProfitDh, 0.001)
        assertTrue(state.hasCompleteCostData)
        assertEquals(0, state.missingCostItemsCount)
    }

    // P6.1-4: Existing NULL and 0.0 snapshots are resolved at read time AND safely backfilled with auto-backup
    @Test
    fun phase61_existingNullAndZeroSnapshots_safelyBackfilledWithBackup() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 10.0, "Stock")
        repo.recordProductStockMovement(2L, "in", 10.0, "Stock")
        val custId = repo.addCustomer("Client Test Backfill", "Tanger", "0600000099")

        // Simulate legacy INV-2026-0001 with one NULL cost and one 0.0 cost (the exact reported bug!)
        val invId = dao.insertInvoice(
            InvoiceEntity(
                invoiceNumber = "INV-2026-0001",
                invoiceType = "sale",
                customerId = custId,
                invoiceDate = "2026-12-25 10:00",
                subtotalDh = 229.00,
                discountDh = 0.0,
                extraExpenseDh = 0.0,
                totalDh = 229.00,
                paidDh = 100.0,
                paymentStatus = "partial",
                paymentMethod = "credit",
                status = "confirmed",
                createdAt = "2026-12-25 10:00"
            )
        )
        dao.insertInvoiceItems(
            listOf(
                InvoiceItemEntity(invoiceId = invId, productId = 1L, quantity = 5.0, unitPriceDh = 22.90, unitCostDh = null, lineTotalDh = 114.50),
                InvoiceItemEntity(invoiceId = invId, productId = 2L, quantity = 5.0, unitPriceDh = 22.90, unitCostDh = 0.0, lineTotalDh = 114.50)
            )
        )
        val stock1Before = dao.getProductById(1L)!!.currentStock
        val stock2Before = dao.getProductById(2L)!!.currentStock

        // Even BEFORE running backfill, resolveItemUnitCostDh rescues BOTH NULL and 0.0 from catalog!
        val beforeState = AllouUiState(
            products = repo.products.first(),
            allProducts = dao.getAllProductsOnce(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first()
        )
        // Expected COGS = (5 * 14.50) + (5 * 15.00) = 72.50 + 75.00 = 147.50
        assertEquals(147.50, beforeState.totalCogsDh, 0.001)
        assertEquals(81.50, beforeState.grossMarginDh, 0.001)
        assertTrue(beforeState.hasCompleteCostData)

        // Now run transactional safe backfill with backup
        val backfilled = repo.backfillMissingInvoiceItemCosts(context)
        assertEquals(2, backfilled)

        val afterItems = dao.getInvoiceItemsByInvoiceId(invId)
        assertEquals(14.50, afterItems.first { it.productId == 1L }.unitCostDh!!, 0.001)
        assertEquals(15.00, afterItems.first { it.productId == 2L }.unitCostDh!!, 0.001)
        // Verify zero unintended mutations to stock, selling prices, customer balance, or invoice ID
        assertEquals(stock1Before, dao.getProductById(1L)!!.currentStock, 0.001)
        assertEquals(stock2Before, dao.getProductById(2L)!!.currentStock, 0.001)
        assertEquals(229.00, dao.getInvoiceById(invId)!!.totalDh, 0.001)
        assertEquals(100.00, dao.getInvoiceById(invId)!!.paidDh, 0.001)
        assertEquals(0, dao.countBackfillableInvoiceItems())

        val backupsDir = File(context.filesDir, "backups")
        assertTrue(backupsDir.exists() && backupsDir.listFiles()?.isNotEmpty() == true)
        assertTrue(dao.getAllActivityLogsOnce().any { it.action == "COST_SNAPSHOT_BACKFILL" })
    }

    // P6.1-5: Valid historical unit_cost_dh snapshots are NEVER overwritten by backfill
    @Test
    fun phase61_validHistoricalSnapshotsNeverOverwritten() = runBlocking {
        val dao = db.allouDao()
        val invId = dao.insertInvoice(
            InvoiceEntity(
                invoiceNumber = "INV-2026-SNAP",
                invoiceType = "sale",
                invoiceDate = "2026-12-20 10:00",
                subtotalDh = 137.40,
                totalDh = 137.40,
                paidDh = 137.40,
                paymentStatus = "paid",
                status = "confirmed",
                createdAt = "2026-12-20 10:00"
            )
        )
        // Product 1 catalog purchasePriceDh is 14.50, but valid historical snapshot is 12.00
        // Product 2 catalog purchasePriceDh is 15.00, and legacy row has 0.0
        dao.insertInvoiceItems(
            listOf(
                InvoiceItemEntity(invoiceId = invId, productId = 1L, quantity = 3.0, unitPriceDh = 22.90, unitCostDh = 12.00, lineTotalDh = 68.70),
                InvoiceItemEntity(invoiceId = invId, productId = 2L, quantity = 3.0, unitPriceDh = 22.90, unitCostDh = 0.0, lineTotalDh = 68.70)
            )
        )

        val updated = repo.backfillMissingInvoiceItemCosts(context)
        assertEquals(1, updated)

        val items = dao.getInvoiceItemsByInvoiceId(invId)
        assertEquals(12.00, items.first { it.productId == 1L }.unitCostDh!!, 0.001)
        assertEquals(15.00, items.first { it.productId == 2L }.unitCostDh!!, 0.001)
    }

    // P6.1-6: Editing catalog purchase/selling prices does NOT change historical profits
    @Test
    fun phase61_editingCatalogPrices_preservesHistoricalProfits() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 10.0, "Stock")
        val p1 = dao.getProductById(1L)!! // purchase 14.50, wholesale 22.90

        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(p1, quantity = 4, saleMode = "wholesale")), // sell 91.60, cost 58.00, profit 33.60
            paymentMethod = "cash"
        ).getOrThrow()

        repo.updateProduct(p1.copy(purchasePriceDh = 19.00, wholesalePriceDh = 30.00))

        val state = AllouUiState(
            products = repo.products.first(),
            allProducts = dao.getAllProductsOnce(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first()
        )
        val summary = state.invoiceProfitSummary(inv)
        assertEquals(58.00, summary.totalPurchaseCostDh, 0.001)
        assertEquals(91.60, summary.totalSalesDh, 0.001)
        assertEquals(33.60, summary.totalProfitDh, 0.001)
        assertFalse(summary.hasLegacyFallback)
    }

    // P6.1-7: Delivery charges (extraExpenseDh) do NOT affect product profit or COGS
    @Test
    fun phase61_deliveryChargesDoNotAffectProductProfit() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 10.0, "Stock")
        val p1 = dao.getProductById(1L)!! // purchase 14.50, wholesale 22.90

        repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(p1, quantity = 4, saleMode = "wholesale")),
            extraExpenseDh = 45.00,
            paymentMethod = "cash"
        ).getOrThrow()

        val state = AllouUiState(
            products = repo.products.first(),
            allProducts = dao.getAllProductsOnce(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first()
        )
        assertEquals(136.60, state.totalSalesDh, 0.001)        // billed total includes 45 DH delivery
        assertEquals(91.60, state.totalProductSalesDh, 0.001)  // product sales excludes delivery
        assertEquals(58.00, state.totalCogsDh, 0.001)
        assertEquals(33.60, state.grossMarginDh, 0.001)
        assertEquals(33.60, state.netProfitDh, 0.001)
    }

    // P6.1-8: Missing costs stay incomplete and are never falsely treated as valid zero
    @Test
    fun phase61_missingCostsRemainIncomplete_neverZero() = runBlocking {
        val dao = db.allouDao()
        val noCostId = repo.addProduct(
            nameAr = "بلا سعر شراء", nameFr = "Sans prix achat", sku = "P61-MISSING",
            barcode = null, categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 0.0, wholesalePriceDh = 20.00, retailPriceDh = 25.00,
            initialStock = 10.0, minimumStock = 1.0
        ).getOrThrow()
        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(CartItemModel(dao.getProductById(noCostId)!!, quantity = 2, saleMode = "wholesale")),
            paymentMethod = "cash"
        ).getOrThrow()

        // Backfill must NOT touch it because catalog cost is 0.0
        assertEquals(0, repo.backfillMissingInvoiceItemCosts(context))
        assertNull(dao.getInvoiceItemsByInvoiceId(inv.id).single().unitCostDh)

        val state = AllouUiState(
            products = repo.products.first(),
            allProducts = dao.getAllProductsOnce(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first()
        )
        assertFalse(state.hasCompleteCostData)
        assertFalse(state.invoiceHasCompleteCostData(inv.id))
        assertEquals(1, state.missingCostItemsCount)
    }

    // P6.1-9: Expenses & Profit screen reconciles COGS accurately including archived products
    @Test
    fun phase61_expensesAndProfitScreen_reconcilesCogsIncludingArchivedProducts() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(3L, "in", 10.0, "Stock")
        val p3 = dao.getProductById(3L)!! // purchase 16.50, wholesale 25.50

        // Simulate legacy invoice item with NULL cost on a product that is later archived (is_active = 0)
        val invId = dao.insertInvoice(
            InvoiceEntity(
                invoiceNumber = "INV-2026-ARCH",
                invoiceType = "sale",
                invoiceDate = "2026-12-25 11:00",
                subtotalDh = 102.00,
                extraExpenseDh = 15.00,
                totalDh = 117.00,
                paidDh = 117.00,
                paymentStatus = "paid",
                status = "confirmed",
                createdAt = "2026-12-25 11:00"
            )
        )
        dao.insertInvoiceItems(
            listOf(
                InvoiceItemEntity(invoiceId = invId, productId = p3.id, quantity = 4.0, unitPriceDh = 25.50, unitCostDh = null, lineTotalDh = 102.00)
            )
        )
        repo.deleteProduct(p3.id) // Soft-delete -> hidden from observeProducts(), present in observeAllProducts()
        repo.addExpense("transport", 20.00, "Carburant")

        val state = AllouUiState(
            products = repo.products.first(),
            allProducts = repo.allProducts.first(),
            invoices = repo.invoices.first(),
            invoiceItems = repo.invoiceItems.first(),
            expenses = repo.expenses.first()
        )
        // Archived product must be absent from active catalog but present in allProductsMap!
        assertFalse(state.productsMap.containsKey(p3.id))
        assertTrue(state.allProductsMap.containsKey(p3.id))
        // COGS = 4 * 16.50 = 66.00; Product sales = 102.00; Gross = 36.00; Expenses = 20.00; Net = 16.00
        assertEquals(102.00, state.totalProductSalesDh, 0.001)
        assertEquals(66.00, state.totalCogsDh, 0.001)
        assertEquals(36.00, state.grossMarginDh, 0.001)
        assertEquals(20.00, state.totalExpensesDh, 0.001)
        assertEquals(16.00, state.netProfitDh, 0.001)
        assertTrue(state.hasCompleteCostData)
    }

    // P6.1-10: Backup & Restore preserve exact purchase cost snapshots (positive & NULL)
    @Test
    fun phase61_backupAndRestorePreservePurchaseCostSnapshots() = runBlocking {
        val dao = db.allouDao()
        repo.recordProductStockMovement(1L, "in", 10.0, "Stock")
        val noCostId = repo.addProduct(
            nameAr = "بلا سعر", nameFr = "Sans prix", sku = "P61-BKP-ZERO",
            barcode = null, categoryId = 1L, netWeightG = 500, saleUnit = "علبة",
            purchasePriceDh = 0.0, wholesalePriceDh = 18.00, retailPriceDh = 22.00,
            initialStock = 5.0, minimumStock = 1.0
        ).getOrThrow()

        val inv = repo.issueInvoice(
            customerId = null,
            cartItems = listOf(
                CartItemModel(dao.getProductById(1L)!!, quantity = 3, saleMode = "wholesale"),
                CartItemModel(dao.getProductById(noCostId)!!, quantity = 2, saleMode = "wholesale")
            ),
            paymentMethod = "cash"
        ).getOrThrow()

        val jsonText = repo.createJsonBackupFile(context).readText(Charsets.UTF_8)
        val report = repo.verifyBackupJson(jsonText)
        assertTrue(report.isValid)
        assertEquals(1, report.legacyCostFallbackItems) // the NULL item

        // Reset transactional data and restore from JSON
        dao.clearPayments()
        dao.clearInvoiceItems()
        dao.clearInvoices()
        val restoreRes = repo.restoreFullBackup(context, jsonText)
        assertTrue(restoreRes.isSuccess)

        val restoredItems = dao.getInvoiceItemsByInvoiceId(inv.id)
        assertEquals(14.50, restoredItems.first { it.productId == 1L }.unitCostDh!!, 0.001)
        assertNull(restoredItems.first { it.productId == noCostId }.unitCostDh)

        // Confirm unitCostDh helper never swallows 0.0
        val syntheticZeroItem = InvoiceItemEntity(invoiceId = inv.id, productId = 1L, quantity = 1.0, unitPriceDh = 22.90, unitCostDh = 0.0, lineTotalDh = 22.90)
        val (resolved, usedFallback) = resolveItemUnitCostDh(syntheticZeroItem, dao.getAllProductsOnce().associateBy { it.id })
        assertEquals(14.50, resolved, 0.001)
        assertTrue(usedFallback)
    }

    @Test
    fun adminManagement_freshSeedUsesAhmedOubllaAndMigratesLegacyAdminNames() = runBlocking {
        val dao = db.allouDao()

        // 1. Fresh seed uses "أحمد أوبلا"
        val seededAdmin = dao.getUserById(1L)!!
        assertEquals("admin", seededAdmin.username)
        assertEquals("أحمد أوبلا", seededAdmin.fullName)

        // 2. Legacy "أحمد علّو" as @admin is automatically replaced on ensureSeeded()
        dao.updateUser(seededAdmin.copy(fullName = "أحمد علّو"))
        repo.addUser("lahcen oublla", "lahcen", "pass123", 1L, "").getOrThrow()
        repo.ensureSeeded()
        assertEquals("أحمد أوبلا", dao.getUserById(1L)!!.fullName)

        // 3. Legacy "ALLOU FOOD Admin" as @admin is also replaced
        dao.updateUser(dao.getUserById(1L)!!.copy(fullName = "ALLOU FOOD Admin"))
        repo.ensureSeeded()
        assertEquals("أحمد أوبلا", dao.getUserById(1L)!!.fullName)

        // 4. Custom owner-chosen name is NEVER overwritten
        repo.updateUser(dao.getUserById(1L)!!.copy(fullName = "لحسن أوبلا")).getOrThrow()
        repo.ensureSeeded()
        assertEquals("لحسن أوبلا", dao.getUserById(1L)!!.fullName)
        assertEquals("lahcen oublla", dao.observeUsers().first().first { it.username == "lahcen" }.fullName)
    }

    @Test
    fun adminManagement_ownerCanEditAndDeleteAdminWhenAnotherAdminExistsAndLastAdminIsProtected() = runBlocking {
        val dao = db.allouDao()
        val primaryAdmin = dao.getUserById(1L)!!

        // Sole remaining admin cannot be deleted or downgraded
        val deleteSole = repo.deleteUser(primaryAdmin.id)
        assertTrue(deleteSole.isFailure)
        assertEquals("LAST_ADMIN_PROTECTED", deleteSole.exceptionOrNull()?.message)

        val downgradeSole = repo.updateUser(primaryAdmin.copy(roleId = 5L))
        assertTrue(downgradeSole.isFailure)
        assertEquals("LAST_ADMIN_PROTECTED", downgradeSole.exceptionOrNull()?.message)

        // Owner can still rename/edit the sole admin & update password
        val updatedRes = repo.updateUser(primaryAdmin.copy(fullName = "أحمد أوبلا المدير", phone = "+212 600-111222"), "newpass")
        assertTrue(updatedRes.isSuccess)
        val afterEdit = dao.getUserById(primaryAdmin.id)!!
        assertEquals("أحمد أوبلا المدير", afterEdit.fullName)
        assertEquals("+212 600-111222", afterEdit.phone)
        assertTrue(afterEdit.passwordHash != primaryAdmin.passwordHash)

        // Once another admin exists, owner can delete the original @admin account completely
        val lahcenId = repo.addUser("lahcen oublla", "lahcen", "secret", 1L, "").getOrThrow()
        val deleteAdminRes = repo.deleteUser(primaryAdmin.id)
        assertTrue(deleteAdminRes.isSuccess)
        assertNull(dao.getUserById(primaryAdmin.id))
        assertNotNull(dao.getUserById(lahcenId))

        // And now lahcen is the sole remaining admin and is safely protected
        assertTrue(repo.deleteUser(lahcenId).isFailure)
    }
}




