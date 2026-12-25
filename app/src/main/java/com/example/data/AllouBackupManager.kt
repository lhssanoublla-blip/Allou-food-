package com.example.data

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupVerificationReport(
    val isValid: Boolean,
    val backupVersion: Int,
    val createdAt: String,
    val counts: Map<String, Int>,
    val totalSalesDh: Double,
    val totalPaidDh: Double,
    val totalExpensesDh: Double,
    val legacyCostFallbackItems: Int,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
) {
    fun summaryLine(): String {
        val parts = listOf(
            "${counts["products"] ?: 0} prod",
            "${counts["customers"] ?: 0} cli",
            "${counts["invoices"] ?: 0} inv",
            "${counts["invoice_items"] ?: 0} items",
            "${counts["payments"] ?: 0} pay",
            "${counts["stock_movements"] ?: 0} mov",
            "${counts["expenses"] ?: 0} exp"
        )
        return parts.joinToString(", ")
    }
}

private data class ParsedBackupPayload(
    val report: BackupVerificationReport,
    val hasCategories: Boolean,
    val hasRawMaterials: Boolean,
    val categories: List<ProductCategoryEntity>,
    val products: List<ProductEntity>,
    val rawMaterials: List<RawMaterialEntity>,
    val customers: List<CustomerEntity>,
    val invoices: List<InvoiceEntity>,
    val invoiceItems: List<InvoiceItemEntity>,
    val payments: List<PaymentEntity>,
    val stockMovements: List<StockMovementEntity>,
    val expenses: List<ExpenseEntity>,
    val settings: List<AppSettingEntity>,
    val activityLogs: List<ActivityLogEntity>
)

object AllouBackupManager {
    const val CURRENT_BACKUP_VERSION = 3

    private val SUPPORTED_ROOT_KEYS = setOf(
        "backup_version",
        "app",
        "created_at",
        "counts",
        "categories",
        "products",
        "raw_materials",
        "customers",
        "invoices",
        "invoice_items",
        "payments",
        "stock_movements",
        "expenses",
        "settings",
        "activity_logs"
    )

    private val BLOCKED_SETTING_KEYS = setOf(
        "kpi_sales_baseline",
        "kpi_net_profit_baseline"
    )

    private fun nowString(): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

    suspend fun createJsonBackupFile(
        context: Context,
        dao: AllouDao,
        actionLabel: String = "BACKUP_CREATE"
    ): File = withContext(Dispatchers.IO) {
        val now = nowString()
        val categories = dao.getAllCategoriesOnce()
        val products = dao.getAllProductsOnce()
        val rawMaterials = dao.getAllRawMaterialsOnce()
        val customers = dao.getAllCustomersOnce()
        val invoices = dao.getAllInvoicesOnce()
        val invoiceItems = dao.getAllInvoiceItemsOnce()
        val payments = dao.getAllPaymentsOnce()
        val stockMovements = dao.getAllStockMovementsOnce()
        val expenses = dao.getAllExpensesOnce()
        val settings = dao.getAllSettingsOnce().filterNot { it.settingKey in BLOCKED_SETTING_KEYS }
        val activityLogs = dao.getAllActivityLogsOnce()

        val root = JSONObject().apply {
            put("backup_version", CURRENT_BACKUP_VERSION)
            put("app", "ALLOU FOOD")
            put("created_at", now)
            put("counts", JSONObject().apply {
                put("categories", categories.size)
                put("products", products.size)
                put("raw_materials", rawMaterials.size)
                put("customers", customers.size)
                put("invoices", invoices.size)
                put("invoice_items", invoiceItems.size)
                put("payments", payments.size)
                put("stock_movements", stockMovements.size)
                put("expenses", expenses.size)
                put("settings", settings.size)
                put("activity_logs", activityLogs.size)
            })

            put("categories", JSONArray().apply {
                categories.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name_ar", c.nameAr)
                        put("name_fr", c.nameFr ?: JSONObject.NULL)
                        put("code", c.code ?: JSONObject.NULL)
                    })
                }
            })

            put("products", JSONArray().apply {
                products.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("sku", p.sku)
                        put("name_ar", p.nameAr)
                        put("name_fr", p.nameFr)
                        put("category_id", p.categoryId ?: JSONObject.NULL)
                        put("net_weight_g", p.netWeightG)
                        put("sale_unit", p.saleUnit)
                        put("purchase_price_dh", p.purchasePriceDh)
                        put("wholesale_price_dh", p.wholesalePriceDh)
                        put("retail_price_dh", p.retailPriceDh)
                        put("current_stock", p.currentStock)
                        put("minimum_stock", p.minimumStock)
                        put("barcode", p.barcode ?: JSONObject.NULL)
                        put("is_active", p.isActive)
                        put("created_at", p.createdAt)
                    })
                }
            })

            put("raw_materials", JSONArray().apply {
                rawMaterials.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
                        put("code", m.code)
                        put("name_ar", m.nameAr)
                        put("name_fr", m.nameFr ?: JSONObject.NULL)
                        put("unit", m.unit)
                        put("purchase_cost_dh", m.purchaseCostDh)
                        put("current_stock", m.currentStock)
                        put("minimum_stock", m.minimumStock)
                        put("is_active", m.isActive)
                    })
                }
            })

            put("customers", JSONArray().apply {
                customers.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("phone", c.phone ?: JSONObject.NULL)
                        put("address", c.address ?: JSONObject.NULL)
                        put("city", c.city ?: JSONObject.NULL)
                        put("customer_type", c.customerType)
                        put("notes", c.notes ?: JSONObject.NULL)
                        put("created_at", c.createdAt)
                    })
                }
            })

            put("invoices", JSONArray().apply {
                invoices.forEach { inv ->
                    put(JSONObject().apply {
                        put("id", inv.id)
                        put("invoice_number", inv.invoiceNumber)
                        put("invoice_type", inv.invoiceType)
                        put("customer_id", inv.customerId ?: JSONObject.NULL)
                        put("invoice_date", inv.invoiceDate)
                        put("subtotal_dh", inv.subtotalDh)
                        put("discount_dh", inv.discountDh)
                        put("extra_expense_dh", inv.extraExpenseDh)
                        put("total_dh", inv.totalDh)
                        put("paid_dh", inv.paidDh)
                        put("payment_status", inv.paymentStatus)
                        put("payment_method", inv.paymentMethod ?: "cash")
                        put("sale_mode", inv.saleMode)
                        put("status", inv.status)
                        put("is_demo", inv.isDemo)
                        put("user_name", inv.userName ?: JSONObject.NULL)
                        put("notes", inv.notes ?: JSONObject.NULL)
                        put("created_by", inv.createdBy ?: JSONObject.NULL)
                        put("print_count", inv.printCount)
                        put("created_at", inv.createdAt)
                    })
                }
            })

            put("invoice_items", JSONArray().apply {
                invoiceItems.forEach { item ->
                    put(JSONObject().apply {
                        put("id", item.id)
                        put("invoice_id", item.invoiceId)
                        put("product_id", item.productId)
                        put("quantity", item.quantity)
                        put("unit_price_dh", item.unitPriceDh)
                        put("unit_cost_dh", item.unitCostDh ?: JSONObject.NULL)
                        put("discount_dh", item.discountDh)
                        put("line_total_dh", item.lineTotalDh)
                    })
                }
            })

            put("payments", JSONArray().apply {
                payments.forEach { pay ->
                    put(JSONObject().apply {
                        put("id", pay.id)
                        put("invoice_id", pay.invoiceId)
                        put("amount_dh", pay.amountDh)
                        put("payment_method", pay.paymentMethod)
                        put("payment_date", pay.paymentDate)
                        put("reference", pay.reference ?: JSONObject.NULL)
                        put("received_by", pay.receivedBy ?: JSONObject.NULL)
                        put("notes", pay.notes ?: JSONObject.NULL)
                    })
                }
            })

            put("stock_movements", JSONArray().apply {
                stockMovements.forEach { mov ->
                    put(JSONObject().apply {
                        put("id", mov.id)
                        put("item_type", mov.itemType)
                        put("raw_material_id", mov.rawMaterialId ?: JSONObject.NULL)
                        put("product_id", mov.productId ?: JSONObject.NULL)
                        put("movement_type", mov.movementType)
                        put("quantity", mov.quantity)
                        put("unit", mov.unit)
                        put("movement_date", mov.movementDate)
                        put("reference_type", mov.referenceType ?: JSONObject.NULL)
                        put("reference_id", mov.referenceId ?: JSONObject.NULL)
                        put("notes", mov.notes ?: JSONObject.NULL)
                        put("reason", mov.reason ?: JSONObject.NULL)
                        put("user_name", mov.userName ?: JSONObject.NULL)
                        put("stock_after", mov.stockAfter ?: JSONObject.NULL)
                        put("created_by", mov.createdBy ?: JSONObject.NULL)
                    })
                }
            })

            put("expenses", JSONArray().apply {
                expenses.forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id)
                        put("expense_date", e.expenseDate)
                        put("category", e.category)
                        put("description", e.description ?: JSONObject.NULL)
                        put("amount_dh", e.amountDh)
                        put("user_name", e.userName ?: JSONObject.NULL)
                        put("created_by", e.createdBy ?: JSONObject.NULL)
                    })
                }
            })

            put("settings", JSONArray().apply {
                settings.forEach { s ->
                    put(JSONObject().apply {
                        put("key", s.settingKey)
                        put("value", s.settingValue)
                    })
                }
            })

            put("activity_logs", JSONArray().apply {
                activityLogs.forEach { l ->
                    put(JSONObject().apply {
                        put("id", l.id)
                        put("action", l.action)
                        put("details", l.details)
                        put("user_name", l.userName)
                        put("created_at", l.createdAt)
                    })
                }
            })
        }

        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val file = File(dir, "allou_food_backup_v3_$stamp.json")
        file.writeText(root.toString(2), Charsets.UTF_8)
        dao.insertActivityLog(
            ActivityLogEntity(
                action = actionLabel,
                details = "Created full JSON backup ${file.name} (${products.size} prod, ${invoices.size} inv)",
                userName = "Admin",
                createdAt = now
            )
        )
        file
    }

    fun verifyBackupJson(jsonText: String): BackupVerificationReport {
        return parseAndValidate(jsonText).report
    }

    private fun parseAndValidate(jsonText: String): ParsedBackupPayload {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val now = nowString()

        val root = try {
            JSONObject(jsonText)
        } catch (e: Exception) {
            return ParsedBackupPayload(
                report = BackupVerificationReport(
                    isValid = false, backupVersion = 0, createdAt = "", counts = emptyMap(),
                    totalSalesDh = 0.0, totalPaidDh = 0.0, totalExpensesDh = 0.0, legacyCostFallbackItems = 0,
                    errors = listOf("Invalid JSON format: ${e.message ?: "parse error"}")
                ),
                hasCategories = false, hasRawMaterials = false,
                categories = emptyList(), products = emptyList(), rawMaterials = emptyList(),
                customers = emptyList(), invoices = emptyList(), invoiceItems = emptyList(),
                payments = emptyList(), stockMovements = emptyList(), expenses = emptyList(),
                settings = emptyList(), activityLogs = emptyList()
            )
        }

        val version = root.optInt("backup_version", 0)
        val createdAt = root.optString("created_at", "")
        if (version !in 2..CURRENT_BACKUP_VERSION) {
            errors.add("Unsupported backup_version: $version (supported: 2, 3)")
        }

        // Never silently ignore unsupported top-level sections/records
        val keysIter = root.keys()
        while (keysIter.hasNext()) {
            val k = keysIter.next()
            if (k !in SUPPORTED_ROOT_KEYS) {
                errors.add("Unsupported backup section: '$k'")
            }
        }

        fun checkUniqueLongIds(label: String, ids: List<Long>) {
            val seen = mutableSetOf<Long>()
            for (id in ids) {
                if (id <= 0L) {
                    errors.add("$label contains invalid id=$id")
                } else if (!seen.add(id)) {
                    errors.add("Duplicate id=$id found in $label")
                }
            }
        }

        fun optNullableLong(o: JSONObject, key: String): Long? =
            if (!o.has(key) || o.isNull(key)) null else o.optLong(key)

        fun optNullableDouble(o: JSONObject, key: String): Double? =
            if (!o.has(key) || o.isNull(key)) null else o.optDouble(key)

        fun optNullableString(o: JSONObject, key: String): String? =
            if (!o.has(key) || o.isNull(key)) null else o.optString(key)

        val hasCategories = root.has("categories")
        val categories = mutableListOf<ProductCategoryEntity>()
        root.optJSONArray("categories")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                categories.add(
                    ProductCategoryEntity(
                        id = o.optLong("id", 0L),
                        nameAr = o.optString("name_ar"),
                        nameFr = optNullableString(o, "name_fr"),
                        code = optNullableString(o, "code")
                    )
                )
            }
        }
        checkUniqueLongIds("categories", categories.map { it.id })

        val products = mutableListOf<ProductEntity>()
        val productSkus = mutableSetOf<String>()
        root.optJSONArray("products")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val sku = o.optString("sku").trim()
                if (sku.isBlank()) errors.add("products[$i] missing required sku")
                else if (!productSkus.add(sku)) errors.add("Duplicate product SKU '$sku'")
                products.add(
                    ProductEntity(
                        id = o.optLong("id", 0L),
                        sku = sku,
                        nameAr = o.optString("name_ar").ifBlank { o.optString("name_fr") },
                        nameFr = o.optString("name_fr").ifBlank { o.optString("name_ar") },
                        categoryId = optNullableLong(o, "category_id"),
                        netWeightG = o.optInt("net_weight_g", 500).coerceAtLeast(1),
                        saleUnit = o.optString("sale_unit", "علبة"),
                        purchasePriceDh = o.optDouble("purchase_price_dh", 0.0),
                        wholesalePriceDh = o.optDouble("wholesale_price_dh", 0.0),
                        retailPriceDh = o.optDouble("retail_price_dh", 0.0),
                        currentStock = o.optDouble("current_stock", 0.0),
                        minimumStock = o.optDouble("minimum_stock", 10.0),
                        barcode = optNullableString(o, "barcode")?.ifBlank { null },
                        isActive = o.optInt("is_active", 1),
                        createdAt = o.optString("created_at", now)
                    )
                )
            }
        }
        checkUniqueLongIds("products", products.map { it.id })

        val hasRawMaterials = root.has("raw_materials")
        val rawMaterials = mutableListOf<RawMaterialEntity>()
        root.optJSONArray("raw_materials")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                rawMaterials.add(
                    RawMaterialEntity(
                        id = o.optLong("id", 0L),
                        code = o.optString("code"),
                        nameAr = o.optString("name_ar"),
                        nameFr = optNullableString(o, "name_fr"),
                        unit = o.optString("unit", "Kg"),
                        purchaseCostDh = o.optDouble("purchase_cost_dh", 0.0),
                        currentStock = o.optDouble("current_stock", 0.0),
                        minimumStock = o.optDouble("minimum_stock", 0.0),
                        isActive = o.optInt("is_active", 1)
                    )
                )
            }
        }
        checkUniqueLongIds("raw_materials", rawMaterials.map { it.id })

        val customers = mutableListOf<CustomerEntity>()
        root.optJSONArray("customers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                customers.add(
                    CustomerEntity(
                        id = o.optLong("id", 0L),
                        name = o.optString("name"),
                        phone = optNullableString(o, "phone"),
                        address = optNullableString(o, "address"),
                        city = optNullableString(o, "city"),
                        customerType = o.optString("customer_type", "grossiste"),
                        notes = optNullableString(o, "notes"),
                        createdAt = o.optString("created_at", now)
                    )
                )
            }
        }
        checkUniqueLongIds("customers", customers.map { it.id })

        val invoices = mutableListOf<InvoiceEntity>()
        val invoiceNums = mutableSetOf<String>()
        root.optJSONArray("invoices")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val invNum = o.optString("invoice_number").trim()
                if (invNum.isBlank()) errors.add("invoices[$i] missing required invoice_number")
                else if (!invoiceNums.add(invNum)) errors.add("Duplicate invoice_number '$invNum'")
                invoices.add(
                    InvoiceEntity(
                        id = o.optLong("id", 0L),
                        invoiceNumber = invNum,
                        invoiceType = o.optString("invoice_type", "sale"),
                        customerId = optNullableLong(o, "customer_id"),
                        invoiceDate = o.optString("invoice_date", now),
                        subtotalDh = o.optDouble("subtotal_dh", 0.0),
                        discountDh = o.optDouble("discount_dh", 0.0),
                        extraExpenseDh = o.optDouble("extra_expense_dh", 0.0),
                        totalDh = o.optDouble("total_dh", 0.0),
                        paidDh = o.optDouble("paid_dh", 0.0),
                        paymentStatus = o.optString("payment_status", "paid"),
                        paymentMethod = optNullableString(o, "payment_method") ?: "cash",
                        saleMode = o.optString("sale_mode", "wholesale"),
                        status = o.optString("status", "confirmed"),
                        isDemo = o.optInt("is_demo", 0),
                        userName = optNullableString(o, "user_name"),
                        notes = optNullableString(o, "notes"),
                        createdBy = optNullableLong(o, "created_by"),
                        printCount = o.optInt("print_count", 0),
                        createdAt = o.optString("created_at", now)
                    )
                )
            }
        }
        checkUniqueLongIds("invoices", invoices.map { it.id })

        var legacyCostFallbackItems = 0
        val invoiceItems = mutableListOf<InvoiceItemEntity>()
        root.optJSONArray("invoice_items")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val unitCost = optNullableDouble(o, "unit_cost_dh")
                if (unitCost == null || unitCost <= 0.0) legacyCostFallbackItems++
                invoiceItems.add(
                    InvoiceItemEntity(
                        id = o.optLong("id", 0L),
                        invoiceId = o.optLong("invoice_id", 0L),
                        productId = o.optLong("product_id", 0L),
                        quantity = o.optDouble("quantity", 0.0),
                        unitPriceDh = o.optDouble("unit_price_dh", 0.0),
                        unitCostDh = unitCost,
                        discountDh = o.optDouble("discount_dh", 0.0),
                        lineTotalDh = o.optDouble("line_total_dh", 0.0)
                    )
                )
            }
        }
        checkUniqueLongIds("invoice_items", invoiceItems.map { it.id })

        val payments = mutableListOf<PaymentEntity>()
        root.optJSONArray("payments")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                payments.add(
                    PaymentEntity(
                        id = o.optLong("id", 0L),
                        invoiceId = o.optLong("invoice_id", 0L),
                        amountDh = o.optDouble("amount_dh", 0.0),
                        paymentMethod = o.optString("payment_method", "cash"),
                        paymentDate = o.optString("payment_date", now),
                        reference = optNullableString(o, "reference"),
                        receivedBy = optNullableLong(o, "received_by"),
                        notes = optNullableString(o, "notes")
                    )
                )
            }
        }
        checkUniqueLongIds("payments", payments.map { it.id })

        val stockMovements = mutableListOf<StockMovementEntity>()
        root.optJSONArray("stock_movements")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                stockMovements.add(
                    StockMovementEntity(
                        id = o.optLong("id", 0L),
                        itemType = o.optString("item_type", "product"),
                        rawMaterialId = optNullableLong(o, "raw_material_id"),
                        productId = optNullableLong(o, "product_id"),
                        movementType = o.optString("movement_type", "adjustment"),
                        quantity = o.optDouble("quantity", 0.0),
                        unit = o.optString("unit", "علبة"),
                        movementDate = o.optString("movement_date", now),
                        referenceType = optNullableString(o, "reference_type"),
                        referenceId = optNullableLong(o, "reference_id"),
                        notes = optNullableString(o, "notes"),
                        reason = optNullableString(o, "reason"),
                        userName = optNullableString(o, "user_name"),
                        stockAfter = optNullableDouble(o, "stock_after"),
                        createdBy = optNullableLong(o, "created_by")
                    )
                )
            }
        }
        checkUniqueLongIds("stock_movements", stockMovements.map { it.id })

        val expenses = mutableListOf<ExpenseEntity>()
        root.optJSONArray("expenses")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                expenses.add(
                    ExpenseEntity(
                        id = o.optLong("id", 0L),
                        expenseDate = o.optString("expense_date", now.take(10)),
                        category = o.optString("category", "other"),
                        description = optNullableString(o, "description"),
                        amountDh = o.optDouble("amount_dh", 0.0),
                        userName = optNullableString(o, "user_name"),
                        createdBy = optNullableLong(o, "created_by")
                    )
                )
            }
        }
        checkUniqueLongIds("expenses", expenses.map { it.id })

        val settings = mutableListOf<AppSettingEntity>()
        val settingKeys = mutableSetOf<String>()
        root.optJSONArray("settings")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val key = o.optString("key").trim()
                val value = o.optString("value")
                if (key.isNotBlank() && key !in BLOCKED_SETTING_KEYS && settingKeys.add(key)) {
                    settings.add(AppSettingEntity(key, value))
                } else if (key in BLOCKED_SETTING_KEYS) {
                    warnings.add("Legacy fake KPI setting '$key' will be skipped")
                }
            }
        }

        val activityLogs = mutableListOf<ActivityLogEntity>()
        root.optJSONArray("activity_logs")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                activityLogs.add(
                    ActivityLogEntity(
                        id = o.optLong("id", 0L),
                        action = o.optString("action", "LOG"),
                        details = o.optString("details", ""),
                        userName = o.optString("user_name", "Admin"),
                        createdAt = o.optString("created_at", now)
                    )
                )
            }
        }
        checkUniqueLongIds("activity_logs", activityLogs.map { it.id })

        // Referential integrity checks
        val categoryIds = categories.map { it.id }.toSet()
        val productIds = products.map { it.id }.toSet()
        val customerIds = customers.map { it.id }.toSet()
        val invoiceIds = invoices.map { it.id }.toSet()

        if (hasCategories) {
            products.forEach { p ->
                val cid = p.categoryId
                if (cid != null && cid !in categoryIds) {
                    errors.add("Product '${p.sku}' references missing category_id=$cid")
                }
            }
        }
        invoices.forEach { inv ->
            val cid = inv.customerId
            if (cid != null && cid !in customerIds) {
                errors.add("Invoice '${inv.invoiceNumber}' references missing customer_id=$cid")
            }
        }
        invoiceItems.forEach { item ->
            if (item.invoiceId !in invoiceIds) {
                errors.add("invoice_items[${item.id}] references missing invoice_id=${item.invoiceId}")
            }
            if (item.productId !in productIds) {
                errors.add("invoice_items[${item.id}] references missing product_id=${item.productId}")
            }
        }
        payments.forEach { pay ->
            if (pay.invoiceId !in invoiceIds) {
                errors.add("payments[${pay.id}] references missing invoice_id=${pay.invoiceId}")
            }
        }

        // Verify counts metadata matches actual arrays if present
        val counts = linkedMapOf(
            "categories" to categories.size,
            "products" to products.size,
            "raw_materials" to rawMaterials.size,
            "customers" to customers.size,
            "invoices" to invoices.size,
            "invoice_items" to invoiceItems.size,
            "payments" to payments.size,
            "stock_movements" to stockMovements.size,
            "expenses" to expenses.size,
            "settings" to settings.size,
            "activity_logs" to activityLogs.size
        )
        root.optJSONObject("counts")?.let { declared ->
            counts.forEach { (k, actual) ->
                if (declared.has(k) && declared.optInt(k) != actual) {
                    errors.add("Count mismatch for '$k': declared=${declared.optInt(k)}, actual=$actual")
                }
            }
        }

        if (version == 2 && !root.has("invoice_items")) {
            warnings.add("Legacy v2 backup omits invoice_items, payments, and stock_movements")
        }
        if (legacyCostFallbackItems > 0) {
            warnings.add("$legacyCostFallbackItems invoice item(s) lack unit_cost_dh and will use fallback product purchase price")
        }

        val confirmed = invoices.filter { it.invoiceType == "sale" && it.status == "confirmed" }
        val report = BackupVerificationReport(
            isValid = errors.isEmpty(),
            backupVersion = version,
            createdAt = createdAt,
            counts = counts,
            totalSalesDh = confirmed.sumOf { it.totalDh },
            totalPaidDh = confirmed.sumOf { it.paidDh },
            totalExpensesDh = expenses.sumOf { it.amountDh },
            legacyCostFallbackItems = legacyCostFallbackItems,
            errors = errors,
            warnings = warnings
        )

        return ParsedBackupPayload(
            report = report,
            hasCategories = hasCategories,
            hasRawMaterials = hasRawMaterials,
            categories = categories,
            products = products,
            rawMaterials = rawMaterials,
            customers = customers,
            invoices = invoices,
            invoiceItems = invoiceItems,
            payments = payments,
            stockMovements = stockMovements,
            expenses = expenses,
            settings = settings,
            activityLogs = activityLogs
        )
    }

    suspend fun restoreFullBackup(
        context: Context,
        dao: AllouDao,
        database: AllouDatabase?,
        jsonText: String
    ): Result<BackupVerificationReport> = runCatching {
        val parsed = parseAndValidate(jsonText)
        if (!parsed.report.isValid) {
            error("Backup validation failed: ${parsed.report.errors.joinToString("; ")}")
        }

        // Always create a safety backup BEFORE touching existing data
        createJsonBackupFile(context, dao, actionLabel = "BACKUP_PRE_RESTORE")

        val executeRestore: suspend () -> Unit = {
            // Clear child tables first to satisfy foreign key constraints cleanly
            dao.clearPayments()
            dao.clearInvoiceItems()
            dao.clearInvoices()
            dao.clearStockMovements()
            dao.clearExpenses()
            dao.clearActivityLogs()
            dao.clearCustomers()
            if (parsed.hasRawMaterials) {
                dao.clearConsumption()
            }
            dao.clearBatches()
            dao.clearProducts()
            if (parsed.hasCategories) {
                dao.clearCategories()
            }
            if (parsed.hasRawMaterials) {
                dao.clearRawMaterials()
            }
            dao.clearSettings()

            // Re-insert parent tables first with strict ABORT to guarantee zero duplicate IDs/SKUs
            if (parsed.categories.isNotEmpty()) dao.insertCategoriesStrict(parsed.categories)
            if (parsed.products.isNotEmpty()) dao.insertProductsStrict(parsed.products)
            if (parsed.rawMaterials.isNotEmpty()) dao.insertRawMaterialsStrict(parsed.rawMaterials)
            if (parsed.customers.isNotEmpty()) dao.insertCustomersStrict(parsed.customers)
            if (parsed.invoices.isNotEmpty()) dao.insertInvoicesStrict(parsed.invoices)
            if (parsed.invoiceItems.isNotEmpty()) dao.insertInvoiceItemsStrict(parsed.invoiceItems)
            if (parsed.payments.isNotEmpty()) dao.insertPaymentsStrict(parsed.payments)
            if (parsed.stockMovements.isNotEmpty()) dao.insertStockMovementsStrict(parsed.stockMovements)
            if (parsed.expenses.isNotEmpty()) dao.insertExpensesStrict(parsed.expenses)
            if (parsed.settings.isNotEmpty()) dao.insertSettings(parsed.settings)
            if (parsed.activityLogs.isNotEmpty()) dao.insertActivityLogsStrict(parsed.activityLogs)

            // Guarantee monotonic invoice sequence never collides or reuses restored invoice numbers
            val backupSeq = parsed.settings.firstOrNull { it.settingKey == "last_invoice_seq" }?.settingValue?.toIntOrNull() ?: 0
            val maxInvSeq = parsed.invoices.mapNotNull { inv ->
                Regex("(\\d+)$").find(inv.invoiceNumber)?.value?.toIntOrNull()
            }.maxOrNull() ?: 0
            val finalSeq = maxOf(backupSeq, maxInvSeq)
            if (finalSeq > 0) {
                dao.upsertSetting(AppSettingEntity("last_invoice_seq", finalSeq.toString()))
            }

            dao.removeLegacyFakeBaselines()
            dao.insertActivityLog(
                ActivityLogEntity(
                    action = "BACKUP_RESTORE",
                    details = "Restored backup v${parsed.report.backupVersion} (${parsed.report.summaryLine()})",
                    userName = "Admin",
                    createdAt = nowString()
                )
            )
        }

        if (database != null) {
            database.withTransaction { executeRestore() }
        } else {
            executeRestore()
        }

        parsed.report
    }
}
