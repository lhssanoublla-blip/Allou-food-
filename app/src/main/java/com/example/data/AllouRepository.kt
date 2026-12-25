package com.example.data

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class CartItemModel(
    val product: ProductEntity,
    val quantity: Int,
    val unitPriceOverrideDh: Double? = null,
    val saleMode: String = "wholesale"
) {
    val effectiveUnitPriceDh: Double
        get() = unitPriceOverrideDh ?: if (saleMode == "retail") product.retailPriceDh else product.wholesalePriceDh

    val unitCostDh: Double?
        get() = product.purchasePriceDh.takeIf { it > 0.0 }

    val lineTotalDh: Double
        get() = effectiveUnitPriceDh * quantity
}

class AllouRepository(
    private val dao: AllouDao,
    private val database: AllouDatabase? = null
) {
    private suspend fun <T> runAtomic(block: suspend () -> T): T {
        return if (database != null) database.withTransaction { block() } else block()
    }

    val roles: Flow<List<RoleEntity>> = dao.observeRoles()
    val users: Flow<List<UserEntity>> = dao.observeUsers()
    val categories: Flow<List<ProductCategoryEntity>> = dao.observeCategories()
    val products: Flow<List<ProductEntity>> = dao.observeProducts()
    val allProducts: Flow<List<ProductEntity>> = dao.observeAllProducts()
    val rawMaterials: Flow<List<RawMaterialEntity>> = dao.observeRawMaterials()
    val customers: Flow<List<CustomerEntity>> = dao.observeCustomers()
    val productionBatches: Flow<List<ProductionBatchEntity>> = dao.observeProductionBatches()
    val productionConsumptions: Flow<List<ProductionConsumptionEntity>> = dao.observeProductionConsumption()
    val stockMovements: Flow<List<StockMovementEntity>> = dao.observeStockMovements()
    val invoices: Flow<List<InvoiceEntity>> = dao.observeInvoices()
    val invoiceItems: Flow<List<InvoiceItemEntity>> = dao.observeAllInvoiceItems()
    val payments: Flow<List<PaymentEntity>> = dao.observePayments()
    val expenses: Flow<List<ExpenseEntity>> = dao.observeExpenses()
    val settings: Flow<List<AppSettingEntity>> = dao.observeSettings()
    val activityLogs: Flow<List<ActivityLogEntity>> = dao.observeActivityLogs()
    val pendingSyncItems: Flow<List<SyncQueueEntity>> = dao.observePendingSyncItems()
    val lowStockRawMaterials: Flow<List<RawMaterialEntity>> = dao.observeLowStockRawMaterials()
    val outOfStockProducts: Flow<List<ProductEntity>> = dao.observeOutOfStockProducts()
    val inventorySummary: Flow<InventorySummaryRow> = dao.observeInventorySummary()
    val stockByCategory: Flow<List<CategoryStockRow>> = dao.observeStockByCategory()
    val recentSalesByDate: Flow<List<DailySalesRow>> = dao.observeRecentSalesByDate()
    val topSellingProducts: Flow<List<TopProductSalesRow>> = dao.observeTopSellingProducts()

    fun nowString(): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
    fun todayDate(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    private fun currentYear(): String = SimpleDateFormat("yyyy", Locale.US).format(Date())

    suspend fun ensureSeeded(context: Context? = null) {
        dao.removeLegacyFakeBaselines()
        if (dao.countRoles() == 0) {
            seedInitialCatalogAndSettings()
        } else {
            // Ensure essential v2 settings exist without overwriting user values
            dao.insertSettings(defaultCompanySettings())
        }
        // Replace legacy default admin names ("أحمد علّو" / "ALLOU FOOD Admin") with "أحمد أوبلا"
        // without overwriting any custom name the owner has already set.
        val renamedAdmins = dao.replaceLegacyAdminName(DEFAULT_ADMIN_FULL_NAME, nowString())
        if (renamedAdmins > 0) {
            logActivity(
                "ADMIN_NAME_UPDATED",
                "Replaced legacy admin display name with $DEFAULT_ADMIN_FULL_NAME",
                "System"
            )
        }
        // Safely repair legacy invoice items whose unit_cost_dh is NULL or <= 0.0
        // ONLY when the product catalog holds a valid positive purchasePriceDh (> 0.0).
        // Valid historical snapshots (> 0.0) are NEVER overwritten.
        backfillMissingInvoiceItemCosts(context)
    }

    suspend fun getInvoiceItemsByInvoiceId(invoiceId: Long): List<InvoiceItemEntity> =
        dao.getInvoiceItemsByInvoiceId(invoiceId)

    /**
     * Safely backfill missing (`NULL`) or invalid (`<= 0.0`) `invoice_items.unit_cost_dh`
     * from the product catalog's positive `purchase_price_dh`.
     *
     * Guarantees:
     * - Creates an automatic JSON backup BEFORE modifying any record (when [context] is provided).
     * - Executes atomically inside a single SQLite transaction.
     * - Never overwrites valid historical snapshots (`unit_cost_dh > 0.0`).
     * - Leaves items incomplete when the product is missing or lacks a positive purchase cost.
     * - Never touches selling prices, stock quantities, customer balances, IDs, or payments.
     */
    suspend fun backfillMissingInvoiceItemCosts(
        context: Context? = null,
        userName: String = "System"
    ): Int {
        val pending = dao.countBackfillableInvoiceItems()
        if (pending <= 0) return 0
        if (context != null) {
            runCatching {
                AllouBackupManager.createJsonBackupFile(
                    context = context,
                    dao = dao,
                    actionLabel = "BACKUP_PRE_COST_BACKFILL"
                )
            }
        }
        return runAtomic {
            val updated = dao.backfillMissingInvoiceItemCosts()
            if (updated > 0) {
                logActivity(
                    "COST_SNAPSHOT_BACKFILL",
                    "Backfilled purchase cost snapshot for $updated invoice item(s) from product catalog",
                    userName
                )
            }
            updated
        }
    }

    private fun defaultCompanySettings(): List<AppSettingEntity> = listOf(
        AppSettingEntity("company_name", "ALLOU FOOD"),
        AppSettingEntity("company_address", "Tanger, Maroc"),
        AppSettingEntity("company_phone", "+212 661-000000"),
        AppSettingEntity("company_email", "contact@alloufood.ma"),
        AppSettingEntity("company_ice", ""),
        AppSettingEntity("currency", "DH"),
        AppSettingEntity("language", "ar"),
        AppSettingEntity("theme_palette", "allou_light"),
        AppSettingEntity("platform", "Android"),
        AppSettingEntity("offline_mode", "true"),
        AppSettingEntity("allow_negative_stock", "false"),
        AppSettingEntity("confirm_sensitive_ops", "true"),
        AppSettingEntity("invoice_prefix", "INV-${currentYear()}-"),
        AppSettingEntity("tax_rate_percent", "0"),
        AppSettingEntity("printer_connection", "Bluetooth"),
        AppSettingEntity("printer_paper_width_mm", "80"),
        AppSettingEntity("printer_device_name", "POS-80-BT-ALLOU"),
        AppSettingEntity("invoice_footer", "شكراً لثقتكم في ALLOU FOOD • Merci pour votre confiance")
    )

    /**
     * Clean production-ready initial seed:
     * - Roles & default Admin account
     * - Product categories
     * - The 6 official ALLOU FOOD products with real purchase/wholesale/retail prices & min stock
     * - Raw materials catalog
     * - Zero fake invoices, zero fake sales, zero fake expenses, zero fake profits!
     */
    private suspend fun seedInitialCatalogAndSettings() {
        val now = nowString()

        dao.insertRoles(
            listOf(
                RoleEntity(id = 1, code = "admin", nameAr = "مدير النظام", description = "All permissions"),
                RoleEntity(id = 2, code = "manager", nameAr = "مدير الشركة", description = "Management & Reports"),
                RoleEntity(id = 3, code = "production", nameAr = "مسؤول الإنتاج", description = "Production & Recipes"),
                RoleEntity(id = 4, code = "warehouse", nameAr = "مسؤول المخزون", description = "Stock & Inventory"),
                RoleEntity(id = 5, code = "sales", nameAr = "مسؤول المبيعات", description = "POS, Customers & Invoices")
            )
        )

        dao.insertUsers(
            listOf(
                UserEntity(1, DEFAULT_ADMIN_FULL_NAME, "admin", "local_admin", 1, "+212 661-000001", 1, now)
            )
        )

        dao.insertCategories(
            listOf(
                ProductCategoryEntity(id = 1, nameAr = "المويسلي", nameFr = "Muesli", code = "MUESLI"),
                ProductCategoryEntity(id = 2, nameAr = "الكرانولا", nameFr = "Granola", code = "GRANOLA"),
                ProductCategoryEntity(id = 3, nameAr = "رقائق الشوفان", nameFr = "Flocons d'avoine", code = "OATS")
            )
        )

        // Exact 6 initial ALLOU FOOD products requested by the user (zero fake sales!)
        dao.insertProducts(
            listOf(
                ProductEntity(1, "MUS-500-SEC", "مويسلي بالفواكه الجافة", "Muesli Fruits Secs", 1, 500, "علبة", 14.50, 22.90, 28.00, 0.0, 20.0, "611100000001", 1, now),
                ProductEntity(2, "MUS-500-ROUGE", "مويسلي بالفواكه الحمراء", "Muesli Fruits Rouges", 1, 500, "علبة", 15.00, 22.90, 29.00, 0.0, 20.0, "611100000002", 1, now),
                ProductEntity(3, "GRA-500-SEC", "كرانولا بالفواكه الجافة", "Granola Fruits Secs", 2, 500, "علبة", 16.50, 25.50, 32.00, 0.0, 20.0, "611100000003", 1, now),
                ProductEntity(4, "GRA-500-ROUGE", "كرانولا بالفواكه الحمراء", "Granola Fruits Rouges", 2, 500, "علبة", 17.00, 26.00, 33.00, 0.0, 20.0, "611100000004", 1, now),
                ProductEntity(5, "OAT-500-GROS", "رقائق الشوفان الغليظ", "Flocons d'avoine gros", 3, 500, "علبة", 8.50, 13.50, 17.00, 0.0, 25.0, "611100000005", 1, now),
                ProductEntity(6, "OAT-500-FINS", "رقائق الشوفان الرقيق", "Flocons d'avoine fins", 3, 500, "علبة", 8.50, 13.50, 17.00, 0.0, 25.0, "611100000006", 1, now)
            )
        )

        dao.insertRawMaterials(
            listOf(
                RawMaterialEntity(1, "RM-OATS", "شوفان عادي", "Flocons d'avoine", "Kg", 11.50, 0.0, 50.0, 1),
                RawMaterialEntity(2, "RM-FLAX", "كتان", "Graines de lin", "Kg", 22.00, 0.0, 20.0, 1),
                RawMaterialEntity(3, "RM-RAISIN", "زبيب", "Raisins secs", "Kg", 38.00, 0.0, 25.0, 1),
                RawMaterialEntity(4, "RM-ALMOND", "لوز", "Amandes", "Kg", 85.00, 0.0, 20.0, 1),
                RawMaterialEntity(5, "RM-CORN", "كورن فليكس", "Corn Flakes", "Kg", 24.00, 0.0, 30.0, 1)
            )
        )

        dao.insertSettings(defaultCompanySettings())
        dao.insertActivityLog(
            ActivityLogEntity(
                action = "SYSTEM_INIT",
                details = "ALLOU FOOD ERP initialized (clean database, no demo sales)",
                userName = "System",
                createdAt = now
            )
        )
    }

    // ---- Product CRUD ----
    suspend fun addProduct(
        nameAr: String,
        nameFr: String,
        sku: String,
        barcode: String?,
        categoryId: Long?,
        netWeightG: Int,
        saleUnit: String,
        purchasePriceDh: Double,
        wholesalePriceDh: Double,
        retailPriceDh: Double,
        initialStock: Double,
        minimumStock: Double,
        userName: String = "Admin"
    ): Result<Long> = runCatching {
        val now = nowString()
        val cleanSku = sku.trim().ifBlank { "PRD-${System.currentTimeMillis() % 100000}" }
        val product = ProductEntity(
            sku = cleanSku,
            nameAr = nameAr.trim().ifBlank { nameFr.trim() },
            nameFr = nameFr.trim().ifBlank { nameAr.trim() },
            categoryId = categoryId,
            netWeightG = netWeightG.coerceAtLeast(1),
            saleUnit = saleUnit.trim().ifBlank { "علبة" },
            purchasePriceDh = purchasePriceDh.coerceAtLeast(0.0),
            wholesalePriceDh = wholesalePriceDh.coerceAtLeast(0.0),
            retailPriceDh = retailPriceDh.coerceAtLeast(0.0),
            currentStock = initialStock.coerceAtLeast(0.0),
            minimumStock = minimumStock.coerceAtLeast(0.0),
            barcode = barcode?.trim()?.ifBlank { null },
            isActive = 1,
            createdAt = now
        )
        val id = dao.insertProduct(product)
        if (initialStock > 0) {
            dao.insertStockMovement(
                StockMovementEntity(
                    itemType = "product",
                    productId = id,
                    movementType = "in",
                    quantity = initialStock,
                    unit = product.saleUnit,
                    movementDate = now,
                    referenceType = "initial_stock",
                    referenceId = id,
                    reason = "Initial product stock",
                    notes = "Initial stock for ${product.nameFr}",
                    userName = userName,
                    stockAfter = initialStock
                )
            )
        }
        logActivity("PRODUCT_ADD", "Added product ${product.nameFr} ($cleanSku)", userName)
        enqueueSync("products", id, "insert", "{\"sku\":\"$cleanSku\"}")
        id
    }

    suspend fun updateProduct(product: ProductEntity, userName: String = "Admin"): Result<Unit> = runCatching {
        dao.updateProduct(product)
        logActivity("PRODUCT_EDIT", "Updated product ${product.nameFr} (${product.sku})", userName)
        enqueueSync("products", product.id, "update", "{\"sku\":\"${product.sku}\"}")
    }

    suspend fun deleteProduct(productId: Long, userName: String = "Admin") {
        val prod = dao.getProductById(productId)
        dao.softDeleteProduct(productId)
        logActivity("PRODUCT_DELETE", "Archived product ${prod?.nameFr ?: "#$productId"}", userName)
    }

    // ---- Categories ----
    suspend fun addCategory(nameAr: String, nameFr: String): Long {
        val code = nameFr.uppercase(Locale.US).replace(Regex("[^A-Z0-9]+"), "_").take(16)
            .ifBlank { "CAT_${System.currentTimeMillis() % 10000}" }
        val id = dao.insertCategory(
            ProductCategoryEntity(
                nameAr = nameAr.trim().ifBlank { nameFr.trim() },
                nameFr = nameFr.trim().ifBlank { nameAr.trim() },
                code = code
            )
        )
        logActivity("CATEGORY_ADD", "Added category $nameFr / $nameAr", "Admin")
        return id
    }

    suspend fun deleteCategory(id: Long) {
        dao.deleteCategoryById(id)
    }

    // ---- Production ----
    suspend fun recordProductionBatch(
        productId: Long,
        quantity: Double,
        unit: String,
        selectedMaterialIds: List<Long>,
        notes: String,
        userName: String = "Admin"
    ): String {
        val now = nowString()
        val existingCodes = dao.getAllBatchCodes()
        val maxSeq = existingCodes.mapNotNull { Regex("(\\d+)$").find(it)?.value?.toIntOrNull() }.maxOrNull() ?: 0
        val code = "BATCH-${currentYear()}-${(maxSeq + 1).toString().padStart(3, '0')}"

        val batchId = dao.insertProductionBatch(
            ProductionBatchEntity(
                batchCode = code,
                productId = productId,
                plannedQuantity = quantity,
                producedQuantity = quantity,
                unit = unit,
                productionDate = now,
                status = "completed",
                notes = notes.ifBlank { null },
                createdAt = now
            )
        )

        if (selectedMaterialIds.isNotEmpty()) {
            val validMaterialIds = selectedMaterialIds.filter { dao.getRawMaterialById(it) != null }
            if (validMaterialIds.isNotEmpty()) {
                val perMatQty = (quantity / validMaterialIds.size).coerceAtLeast(1.0)
                val consumptions = validMaterialIds.map { matId ->
                    ProductionConsumptionEntity(batchId = batchId, rawMaterialId = matId, quantity = perMatQty, unit = unit)
                }
                dao.insertProductionConsumptions(consumptions)
            }
        }

        dao.adjustProductStock(productId, quantity)
        val after = dao.getProductById(productId)?.currentStock
        dao.insertStockMovement(
            StockMovementEntity(
                itemType = "product",
                productId = productId,
                movementType = "production_in",
                quantity = quantity,
                unit = unit,
                movementDate = now,
                referenceType = "production_batch",
                referenceId = batchId,
                reason = "Production batch $code",
                notes = notes.ifBlank { "Production $code" },
                userName = userName,
                stockAfter = after
            )
        )
        logActivity("PRODUCTION", "Batch $code (+$quantity $unit)", userName)
        enqueueSync("production_batches", batchId, "insert", "{\"batch\":\"$code\",\"qty\":$quantity}")
        return code
    }

    // ---- Inventory Operations ----
    suspend fun recordProductStockMovement(
        productId: Long,
        movementType: String, // "in", "out", "transfer", "count", "adjustment"
        quantity: Double,
        reason: String,
        userName: String = "Admin"
    ) {
        val now = nowString()
        val prod = dao.getProductById(productId) ?: return
        val after: Double
        val signedQty: Double

        when (movementType) {
            "count" -> {
                after = quantity.coerceAtLeast(0.0)
                signedQty = after - prod.currentStock
                dao.setProductStock(productId, after)
            }
            "out", "transfer" -> {
                signedQty = -abs(quantity)
                dao.adjustProductStock(productId, signedQty)
                after = dao.getProductById(productId)?.currentStock ?: 0.0
            }
            else -> { // "in" or positive "adjustment"
                signedQty = quantity
                dao.adjustProductStock(productId, signedQty)
                after = dao.getProductById(productId)?.currentStock ?: 0.0
            }
        }

        dao.insertStockMovement(
            StockMovementEntity(
                itemType = "product",
                productId = productId,
                movementType = movementType,
                quantity = abs(signedQty),
                unit = prod.saleUnit,
                movementDate = now,
                referenceType = movementType,
                referenceId = productId,
                reason = reason.ifBlank { movementType },
                notes = reason.ifBlank { movementType },
                userName = userName,
                stockAfter = after
            )
        )
        logActivity("STOCK_${movementType.uppercase(Locale.US)}", "${prod.nameFr}: $signedQty -> $after (${reason})", userName)
        enqueueSync("products", productId, "update", "{\"stock_after\":$after}")
    }

    suspend fun adjustRawMaterialStock(
        materialId: Long,
        delta: Double,
        movementType: String = if (delta >= 0) "in" else "out",
        reason: String = "",
        userName: String = "Admin"
    ) {
        val now = nowString()
        if (movementType == "count") {
            dao.setRawMaterialStock(materialId, delta.coerceAtLeast(0.0))
        } else {
            dao.adjustRawMaterialStock(materialId, delta)
        }
        val mat = dao.getRawMaterialById(materialId) ?: return
        dao.insertStockMovement(
            StockMovementEntity(
                itemType = "raw_material",
                rawMaterialId = materialId,
                movementType = movementType,
                quantity = abs(delta),
                unit = mat.unit,
                movementDate = now,
                referenceType = "manual_adjust",
                referenceId = materialId,
                reason = reason.ifBlank { if (delta >= 0) "Stock entry" else "Stock exit" },
                notes = reason,
                userName = userName,
                stockAfter = mat.currentStock
            )
        )
        logActivity("RAW_STOCK", "${mat.nameFr ?: mat.nameAr}: ${if (delta >= 0) "+" else ""}$delta ${mat.unit}", userName)
    }

    suspend fun addRawMaterial(
        nameAr: String,
        nameFr: String,
        code: String,
        unit: String,
        costDh: Double,
        initialStock: Double,
        minStock: Double
    ) {
        val cleanCode = code.trim().ifBlank { "RM-${System.currentTimeMillis() % 10000}" }
        dao.insertRawMaterial(
            RawMaterialEntity(
                code = cleanCode,
                nameAr = nameAr.trim().ifBlank { nameFr.trim() },
                nameFr = nameFr.trim().ifBlank { nameAr.trim() },
                unit = unit.ifBlank { "Kg" },
                purchaseCostDh = costDh.coerceAtLeast(0.0),
                currentStock = initialStock.coerceAtLeast(0.0),
                minimumStock = minStock.coerceAtLeast(0.0),
                isActive = 1
            )
        )
    }

    // ---- Sequential Unique Invoice Number Generator (monotonic, never reuses deleted numbers) ----
    private suspend fun nextInvoiceNumber(): String {
        val prefix = dao.getSettingValue("invoice_prefix")?.takeIf { it.isNotBlank() } ?: "INV-${currentYear()}-"
        val existingNumbers = dao.getAllInvoiceNumbers()
        val storedSeq = dao.getSettingValue("last_invoice_seq")?.toIntOrNull() ?: 0
        val maxExistingSeq = existingNumbers.mapNotNull { num ->
            val digits = Regex("(\\d+)$").find(num)?.value
            digits?.toIntOrNull()
        }.maxOrNull() ?: 0
        var candidateNum = maxOf(storedSeq, maxExistingSeq) + 1
        var candidate = "$prefix${candidateNum.toString().padStart(4, '0')}"
        val existingSet = existingNumbers.toSet()
        while (existingSet.contains(candidate)) {
            candidateNum++
            candidate = "$prefix${candidateNum.toString().padStart(4, '0')}"
        }
        dao.upsertSetting(AppSettingEntity("last_invoice_seq", candidateNum.toString()))
        return candidate
    }

    // ---- POS / Invoice Operations ----
    suspend fun issueInvoice(
        customerId: Long?,
        cartItems: List<CartItemModel>,
        discountDh: Double = 0.0,
        extraExpenseDh: Double = 0.0,
        paymentMethod: String = "cash",
        paidDhInput: Double? = null,
        saleMode: String = "wholesale",
        notes: String? = null,
        allowNegativeStock: Boolean = false,
        userName: String = "Admin"
    ): Result<InvoiceEntity> = runCatching {
        runAtomic {
            require(cartItems.isNotEmpty()) { "Cart is empty" }

        if (!allowNegativeStock) {
            for (ci in cartItems) {
                val fresh = dao.getProductById(ci.product.id)
                val available = fresh?.currentStock ?: 0.0
                if (ci.quantity > available) {
                    error("INSUFFICIENT_STOCK:${ci.product.nameFr}:${available.toInt()}")
                }
            }
        }

        val now = nowString()
        val invNum = nextInvoiceNumber()
        val subtotal = cartItems.sumOf { it.lineTotalDh }
        val safeDiscount = discountDh.coerceIn(0.0, subtotal)
        val safeExtra = extraExpenseDh.coerceAtLeast(0.0)
        val total = (subtotal - safeDiscount + safeExtra).coerceAtLeast(0.0)
        val paid = when {
            paymentMethod == "credit" -> (paidDhInput ?: 0.0).coerceIn(0.0, total)
            paidDhInput != null -> paidDhInput.coerceIn(0.0, total)
            else -> total
        }
        val paymentStatus = when {
            paid >= total - 0.005 -> "paid"
            paid > 0.0 -> "partial"
            else -> "unpaid"
        }

        val inv = InvoiceEntity(
            invoiceNumber = invNum,
            invoiceType = "sale",
            customerId = customerId,
            invoiceDate = now,
            subtotalDh = subtotal,
            discountDh = safeDiscount,
            extraExpenseDh = safeExtra,
            totalDh = total,
            paidDh = paid,
            paymentStatus = paymentStatus,
            paymentMethod = paymentMethod,
            saleMode = saleMode,
            status = "confirmed",
            isDemo = 0,
            userName = userName,
            notes = notes?.takeIf { it.isNotBlank() },
            printCount = 0,
            createdAt = now
        )
        val invoiceId = dao.insertInvoice(inv)

        val items = cartItems.map { ci ->
            val freshProduct = dao.getProductById(ci.product.id)
            val rawCost = freshProduct?.purchasePriceDh ?: ci.product.purchasePriceDh
            // Persist positive purchase cost at sale time; never store 0.0 as a valid cost
            // and never substitute the selling price.
            val costSnapshot = rawCost.takeIf { it > 0.0 }
            InvoiceItemEntity(
                invoiceId = invoiceId,
                productId = ci.product.id,
                quantity = ci.quantity.toDouble(),
                unitPriceDh = ci.effectiveUnitPriceDh,
                unitCostDh = costSnapshot,
                discountDh = 0.0,
                lineTotalDh = ci.lineTotalDh
            )
        }
        dao.insertInvoiceItems(items)

        if (paid > 0.0) {
            dao.insertPayment(
                PaymentEntity(
                    invoiceId = invoiceId,
                    amountDh = paid,
                    paymentMethod = if (paymentMethod == "credit") "cash" else paymentMethod,
                    paymentDate = now,
                    reference = invNum,
                    notes = "Payment at checkout"
                )
            )
        }

        cartItems.forEach { ci ->
            if (allowNegativeStock) {
                dao.adjustProductStockRaw(ci.product.id, -ci.quantity.toDouble())
            } else {
                dao.adjustProductStock(ci.product.id, -ci.quantity.toDouble())
            }
            val after = dao.getProductById(ci.product.id)?.currentStock
            dao.insertStockMovement(
                StockMovementEntity(
                    itemType = "product",
                    productId = ci.product.id,
                    movementType = "sale",
                    quantity = ci.quantity.toDouble(),
                    unit = ci.product.saleUnit,
                    movementDate = now,
                    referenceType = "invoice",
                    referenceId = invoiceId,
                    reason = "Sale invoice $invNum",
                    notes = "Invoice $invNum ($saleMode)",
                    userName = userName,
                    stockAfter = after
                )
            )
        }

            logActivity("INVOICE_CREATE", "Issued $invNum — ${String.format(Locale.US, "%.2f", total)} DH", userName)
            enqueueSync("invoices", invoiceId, "insert", "{\"invoice_number\":\"$invNum\",\"total\":$total}")
            inv.copy(id = invoiceId)
        }
    }

    /**
     * Properly cancel a confirmed invoice and RESTORE sold product stock quantities!
     */
    suspend fun cancelInvoice(invoiceId: Long, reason: String = "Cancelled", userName: String = "Admin"): Result<Unit> = runCatching {
        runAtomic {
            val inv = dao.getInvoiceById(invoiceId) ?: error("Invoice not found")
            if (inv.status == "cancelled") return@runAtomic
            val items = dao.getInvoiceItemsByInvoiceId(invoiceId)
            val now = nowString()

            items.forEach { item ->
                dao.adjustProductStock(item.productId, item.quantity)
                val prod = dao.getProductById(item.productId)
                dao.insertStockMovement(
                    StockMovementEntity(
                        itemType = "product",
                        productId = item.productId,
                        movementType = "sale_cancel",
                        quantity = item.quantity,
                        unit = prod?.saleUnit ?: "علبة",
                        movementDate = now,
                        referenceType = "invoice_cancel",
                        referenceId = invoiceId,
                        reason = "Cancelled ${inv.invoiceNumber}: $reason",
                        notes = "Restored stock from cancelled invoice ${inv.invoiceNumber}",
                        userName = userName,
                        stockAfter = prod?.currentStock
                    )
                )
            }

            val updatedNote = listOfNotNull(inv.notes, "Cancelled: $reason").joinToString(" | ")
            dao.updateInvoice(
                inv.copy(
                    status = "cancelled",
                    paymentStatus = "cancelled",
                    notes = updatedNote
                )
            )
            logActivity("INVOICE_CANCEL", "Cancelled ${inv.invoiceNumber} — stock restored", userName)
            enqueueSync("invoices", invoiceId, "update", "{\"status\":\"cancelled\"}")
        }
    }

    suspend fun deleteInvoicePermanently(invoiceId: Long, userName: String = "Admin") {
        runAtomic {
            val inv = dao.getInvoiceById(invoiceId) ?: return@runAtomic
            // Restore stock ONLY if it was a real confirmed invoice (never inflate stock for legacy demo invoices!)
            if (inv.status == "confirmed" && inv.isDemo == 0) {
                val items = dao.getInvoiceItemsByInvoiceId(invoiceId)
                val now = nowString()
                items.forEach { item ->
                    dao.adjustProductStock(item.productId, item.quantity)
                    val prod = dao.getProductById(item.productId)
                    dao.insertStockMovement(
                        StockMovementEntity(
                            itemType = "product",
                            productId = item.productId,
                            movementType = "sale_cancel",
                            quantity = item.quantity,
                            unit = prod?.saleUnit ?: "علبة",
                            movementDate = now,
                            referenceType = "invoice_delete",
                            referenceId = invoiceId,
                            reason = "Deleted invoice ${inv.invoiceNumber}",
                            userName = userName,
                            stockAfter = prod?.currentStock
                        )
                    )
                }
            }
            dao.deleteInvoiceById(invoiceId)
            logActivity("INVOICE_DELETE", "Deleted invoice ${inv.invoiceNumber}", userName)
        }
    }

    suspend fun recordCustomerPayment(
        invoiceId: Long,
        amountDh: Double,
        paymentMethod: String,
        reference: String?,
        notes: String?,
        userName: String = "Admin"
    ) {
        runAtomic {
            val inv = dao.getInvoiceById(invoiceId) ?: return@runAtomic
            if (amountDh <= 0 || inv.status == "cancelled") return@runAtomic
            val now = nowString()
            val remaining = (inv.totalDh - inv.paidDh).coerceAtLeast(0.0)
            val applied = amountDh.coerceAtMost(remaining)
            if (applied <= 0.0) return@runAtomic

            dao.insertPayment(
                PaymentEntity(
                    invoiceId = invoiceId,
                    amountDh = applied,
                    paymentMethod = paymentMethod,
                    paymentDate = now,
                    reference = reference?.takeIf { it.isNotBlank() } ?: inv.invoiceNumber,
                    notes = notes?.takeIf { it.isNotBlank() }
                )
            )
            val newPaid = inv.paidDh + applied
            val newStatus = if (newPaid >= inv.totalDh - 0.005) "paid" else "partial"
            dao.updateInvoice(inv.copy(paidDh = newPaid, paymentStatus = newStatus))
            logActivity("PAYMENT_ADD", "Payment ${String.format(Locale.US, "%.2f", applied)} DH for ${inv.invoiceNumber}", userName)
        }
    }

    suspend fun incrementPrintCount(invoiceId: Long) {
        dao.incrementInvoicePrintCount(invoiceId)
    }

    // ---- Customer CRUD ----
    suspend fun addCustomer(
        name: String,
        city: String,
        phone: String,
        address: String = "",
        type: String = "grossiste",
        notes: String = ""
    ): Long {
        val now = nowString()
        val id = dao.insertCustomer(
            CustomerEntity(
                name = name.trim(),
                city = city.trim().ifBlank { null },
                phone = phone.trim().ifBlank { null },
                address = address.trim().ifBlank { null },
                customerType = type,
                notes = notes.trim().ifBlank { null },
                createdAt = now
            )
        )
        logActivity("CUSTOMER_ADD", "Added customer $name", "Admin")
        enqueueSync("customers", id, "insert", "{\"name\":\"$name\"}")
        return id
    }

    suspend fun updateCustomer(customer: CustomerEntity) {
        dao.updateCustomer(customer)
        logActivity("CUSTOMER_EDIT", "Updated customer ${customer.name}", "Admin")
    }

    suspend fun deleteCustomer(customerId: Long) {
        dao.deleteCustomerById(customerId)
        logActivity("CUSTOMER_DELETE", "Deleted customer #$customerId", "Admin")
    }

    // ---- Expenses CRUD ----
    suspend fun addExpense(
        category: String,
        amountDh: Double,
        description: String,
        date: String = todayDate(),
        userName: String = "Admin"
    ): Long {
        val id = dao.insertExpense(
            ExpenseEntity(
                expenseDate = date,
                category = category,
                description = description.trim().ifBlank { null },
                amountDh = amountDh.coerceAtLeast(0.0),
                userName = userName
            )
        )
        logActivity("EXPENSE_ADD", "$category: ${String.format(Locale.US, "%.2f", amountDh)} DH", userName)
        return id
    }

    suspend fun deleteExpense(expenseId: Long) {
        dao.deleteExpenseById(expenseId)
        logActivity("EXPENSE_DELETE", "Deleted expense #$expenseId", "Admin")
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    // ---- User Management ----
    suspend fun addUser(fullName: String, username: String, password: String, roleId: Long, phone: String): Result<Long> = runCatching {
        val now = nowString()
        val id = dao.insertUser(
            UserEntity(
                fullName = fullName.trim(),
                username = username.trim(),
                passwordHash = sha256(password),
                roleId = roleId,
                phone = phone.trim().ifBlank { null },
                isActive = 1,
                createdAt = now
            )
        )
        logActivity("USER_ADD", "Created user $username", "Admin")
        id
    }

    suspend fun updateUser(user: UserEntity, newPassword: String? = null): Result<Unit> = runCatching {
        val existing = dao.getUserById(user.id)
        if (existing != null && existing.roleId == 1L && (user.roleId != 1L || user.isActive == 0)) {
            if (dao.countAdmins() <= 1) {
                throw IllegalStateException("LAST_ADMIN_PROTECTED")
            }
        }
        val cleanName = user.fullName.trim().ifBlank {
            throw IllegalArgumentException("Full name cannot be empty")
        }
        val passwordHash = if (!newPassword.isNullOrBlank()) sha256(newPassword) else user.passwordHash
        dao.updateUser(
            user.copy(
                fullName = cleanName,
                passwordHash = passwordHash,
                phone = user.phone?.trim()?.ifBlank { null },
                updatedAt = nowString()
            )
        )
        logActivity("USER_EDIT", "Updated user ${user.username} ($cleanName)", "Admin")
    }

    suspend fun deleteUser(userId: Long): Result<Unit> = runCatching {
        val target = dao.getUserById(userId) ?: return@runCatching
        if (target.roleId == 1L && target.isActive == 1 && dao.countAdmins() <= 1) {
            throw IllegalStateException("LAST_ADMIN_PROTECTED")
        }
        dao.deleteUserById(userId)
        logActivity("USER_DELETE", "Deleted user ${target.username} (#$userId)", "Admin")
    }

    companion object {
        const val DEFAULT_ADMIN_FULL_NAME = "أحمد أوبلا"
    }

    // ---- Settings ----
    suspend fun updateSetting(key: String, value: String) {
        dao.upsertSetting(AppSettingEntity(key, value))
    }

    suspend fun logActivity(action: String, details: String, userName: String = "Admin") {
        dao.insertActivityLog(
            ActivityLogEntity(
                action = action,
                details = details,
                userName = userName,
                createdAt = nowString()
            )
        )
    }

    private suspend fun enqueueSync(table: String, recordId: Long, op: String, json: String) {
        dao.insertSyncItem(
            SyncQueueEntity(
                tableName = table,
                recordId = recordId,
                operation = op,
                payloadJson = json,
                createdAt = nowString()
            )
        )
    }

    suspend fun syncPendingQueue() {
        dao.markAllSyncItemsSynced(nowString())
        logActivity("SYNC", "Synchronized pending offline queue", "Admin")
    }

    // ---- SAFE BACKUP, VERIFICATION & TRANSACTIONAL RESTORE ----
    suspend fun createJsonBackupFile(context: Context): File =
        AllouBackupManager.createJsonBackupFile(context, dao)

    fun verifyBackupJson(jsonText: String): BackupVerificationReport =
        AllouBackupManager.verifyBackupJson(jsonText)

    suspend fun restoreFullBackup(context: Context, jsonText: String): Result<BackupVerificationReport> =
        AllouBackupManager.restoreFullBackup(context, dao, database, jsonText)

    /**
     * Safely remove ONLY demo/test records (creates automatic backup first!).
     * Never deletes real business transactions, products, or settings.
     */
    suspend fun cleanDemoRecordsOnly(context: Context): Int {
        createJsonBackupFile(context)
        dao.removeLegacyFakeBaselines()
        val removed = dao.deleteDemoInvoices()
        logActivity("CLEAN_DEMO", "Removed $removed demo/test invoice(s) after backup", "Admin")
        return removed
    }

    /**
     * Explicit admin reset of ALL transactional records (invoices, payments, batches, movements, expenses).
     * Creates an automatic JSON backup BEFORE clearing.
     * Preserves products catalog, categories, raw materials, customers, users, and company settings!
     */
    suspend fun resetAllTransactionsKeepingCatalog(context: Context) {
        createJsonBackupFile(context)
        runAtomic {
            dao.removeLegacyFakeBaselines()
            dao.clearConsumption()
            dao.clearBatches()
            dao.clearInvoiceItems()
            dao.clearPayments()
            dao.clearInvoices()
            dao.clearStockMovements()
            dao.clearExpenses()
            dao.clearSyncQueue()
            logActivity("TX_RESET", "Cleared all transactional records after backup (catalog preserved)", "Admin")
        }
    }
}
