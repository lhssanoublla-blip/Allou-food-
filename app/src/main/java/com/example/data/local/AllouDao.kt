package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AllouDao {
    // Roles & Users
    @Query("SELECT * FROM roles ORDER BY id ASC")
    fun observeRoles(): Flow<List<RoleEntity>>

    @Query("SELECT * FROM users ORDER BY id ASC")
    fun observeUsers(): Flow<List<UserEntity>>

    @Query("SELECT COUNT(*) FROM roles")
    suspend fun countRoles(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRoles(roles: List<RoleEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUsers(users: List<UserEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserEntity): Long

    @Update
    suspend fun updateUser(user: UserEntity)

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun getUserById(userId: Long): UserEntity?

    @Query("SELECT COUNT(*) FROM users WHERE role_id = 1 AND is_active = 1")
    suspend fun countAdmins(): Int

    @Query(
        """
        UPDATE users
        SET full_name = :newName, updated_at = :updatedAt
        WHERE username = 'admin'
          AND (
            trim(full_name) IN ('أحمد علّو', 'أحمد علو', 'احمد علّو', 'احمد علو', 'ALLOU FOOD Admin')
            OR full_name LIKE '%علّو%'
            OR full_name LIKE '%علو%'
          )
        """
    )
    suspend fun replaceLegacyAdminName(newName: String, updatedAt: String): Int

    @Query("DELETE FROM users WHERE id = :userId")
    suspend fun deleteUserById(userId: Long)

    // Categories
    @Query("SELECT * FROM product_categories ORDER BY id ASC")
    fun observeCategories(): Flow<List<ProductCategoryEntity>>

    @Query("SELECT * FROM product_categories ORDER BY id ASC")
    suspend fun getAllCategoriesOnce(): List<ProductCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategoriesStrict(categories: List<ProductCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategories(categories: List<ProductCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: ProductCategoryEntity): Long

    @Query("DELETE FROM product_categories WHERE id = :id")
    suspend fun deleteCategoryById(id: Long)

    // Products
    @Query("SELECT * FROM products WHERE is_active = 1 ORDER BY id ASC")
    fun observeProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY id ASC")
    fun observeAllProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY id ASC")
    suspend fun getAllProductsOnce(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: Long): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProducts(products: List<ProductEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProductsStrict(products: List<ProductEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProduct(product: ProductEntity): Long

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Query("UPDATE products SET is_active = 0 WHERE id = :productId")
    suspend fun softDeleteProduct(productId: Long)

    @Query("UPDATE products SET current_stock = current_stock + :delta WHERE id = :productId")
    suspend fun adjustProductStockRaw(productId: Long, delta: Double)

    @Query("UPDATE products SET current_stock = MAX(0, current_stock + :delta) WHERE id = :productId")
    suspend fun adjustProductStock(productId: Long, delta: Double)

    @Query("UPDATE products SET current_stock = :newStock WHERE id = :productId")
    suspend fun setProductStock(productId: Long, newStock: Double)

    // Raw Materials
    @Query("SELECT * FROM raw_materials WHERE is_active = 1 ORDER BY id ASC")
    fun observeRawMaterials(): Flow<List<RawMaterialEntity>>

    @Query("SELECT * FROM raw_materials WHERE id = :id LIMIT 1")
    suspend fun getRawMaterialById(id: Long): RawMaterialEntity?

    @Query("SELECT * FROM raw_materials ORDER BY id ASC")
    suspend fun getAllRawMaterialsOnce(): List<RawMaterialEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRawMaterials(materials: List<RawMaterialEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRawMaterialsStrict(materials: List<RawMaterialEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRawMaterial(material: RawMaterialEntity): Long

    @Query("UPDATE raw_materials SET current_stock = MAX(0, current_stock + :delta) WHERE id = :materialId")
    suspend fun adjustRawMaterialStock(materialId: Long, delta: Double)

    @Query("UPDATE raw_materials SET current_stock = :newStock WHERE id = :materialId")
    suspend fun setRawMaterialStock(materialId: Long, newStock: Double)

    @Query("UPDATE raw_materials SET minimum_stock = :minStock WHERE id = :materialId")
    suspend fun updateRawMaterialMinStock(materialId: Long, minStock: Double)

    // Customers & Suppliers
    @Query("SELECT * FROM customers ORDER BY id DESC")
    fun observeCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers ORDER BY id ASC")
    suspend fun getAllCustomersOnce(): List<CustomerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomer(customer: CustomerEntity): Long

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    @Query("DELETE FROM customers WHERE id = :customerId")
    suspend fun deleteCustomerById(customerId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCustomers(customers: List<CustomerEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCustomersStrict(customers: List<CustomerEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSuppliers(suppliers: List<SupplierEntity>)

    // Production Batches & Consumption
    @Query("SELECT * FROM production_batches ORDER BY id DESC")
    fun observeProductionBatches(): Flow<List<ProductionBatchEntity>>

    @Query("SELECT * FROM production_consumption ORDER BY id DESC")
    fun observeProductionConsumption(): Flow<List<ProductionConsumptionEntity>>

    @Query("SELECT COUNT(*) FROM production_batches")
    suspend fun countProductionBatches(): Int

    @Query("SELECT batch_code FROM production_batches")
    suspend fun getAllBatchCodes(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProductionBatch(batch: ProductionBatchEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProductionConsumptions(items: List<ProductionConsumptionEntity>)

    // Stock Movements
    @Query("SELECT * FROM stock_movements ORDER BY id DESC LIMIT 200")
    fun observeStockMovements(): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements ORDER BY id ASC")
    suspend fun getAllStockMovementsOnce(): List<StockMovementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockMovement(movement: StockMovementEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStockMovementsStrict(movements: List<StockMovementEntity>)

    // Invoices, Invoice Items & Payments
    @Query("SELECT * FROM invoices ORDER BY id DESC")
    fun observeInvoices(): Flow<List<InvoiceEntity>>

    @Query("SELECT * FROM invoices ORDER BY id ASC")
    suspend fun getAllInvoicesOnce(): List<InvoiceEntity>

    @Query("SELECT * FROM invoices WHERE id = :invoiceId LIMIT 1")
    suspend fun getInvoiceById(invoiceId: Long): InvoiceEntity?

    @Query("SELECT invoice_number FROM invoices")
    suspend fun getAllInvoiceNumbers(): List<String>

    @Query("SELECT * FROM invoice_items")
    fun observeAllInvoiceItems(): Flow<List<InvoiceItemEntity>>

    @Query("SELECT * FROM invoice_items ORDER BY id ASC")
    suspend fun getAllInvoiceItemsOnce(): List<InvoiceItemEntity>

    @Query("SELECT * FROM invoice_items WHERE invoice_id = :invoiceId")
    suspend fun getInvoiceItemsByInvoiceId(invoiceId: Long): List<InvoiceItemEntity>

    @Query(
        """
        SELECT COUNT(*) FROM invoice_items ii
        INNER JOIN products p ON p.id = ii.product_id
        WHERE (ii.unit_cost_dh IS NULL OR ii.unit_cost_dh <= 0.0)
          AND p.purchase_price_dh > 0.0
        """
    )
    suspend fun countBackfillableInvoiceItems(): Int

    @Query(
        """
        UPDATE invoice_items
        SET unit_cost_dh = (
            SELECT p.purchase_price_dh
            FROM products p
            WHERE p.id = invoice_items.product_id
        )
        WHERE (unit_cost_dh IS NULL OR unit_cost_dh <= 0.0)
          AND EXISTS (
              SELECT 1
              FROM products p
              WHERE p.id = invoice_items.product_id
                AND p.purchase_price_dh > 0.0
          )
        """
    )
    suspend fun backfillMissingInvoiceItemCosts(): Int

    @Query("SELECT * FROM payments ORDER BY id DESC")
    fun observePayments(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments ORDER BY id ASC")
    suspend fun getAllPaymentsOnce(): List<PaymentEntity>

    @Query("SELECT COUNT(*) FROM invoices")
    suspend fun countInvoices(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInvoice(invoice: InvoiceEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInvoicesStrict(invoices: List<InvoiceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvoiceItems(items: List<InvoiceItemEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInvoiceItemsStrict(items: List<InvoiceItemEntity>)

    @Update
    suspend fun updateInvoice(invoice: InvoiceEntity)

    @Query("DELETE FROM invoices WHERE id = :invoiceId")
    suspend fun deleteInvoiceById(invoiceId: Long)

    @Query("DELETE FROM invoices WHERE is_demo = 1")
    suspend fun deleteDemoInvoices(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: PaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPaymentsStrict(payments: List<PaymentEntity>)

    @Query("UPDATE invoices SET print_count = print_count + 1 WHERE id = :invoiceId")
    suspend fun incrementInvoicePrintCount(invoiceId: Long)

    // Expenses
    @Query("SELECT * FROM expenses ORDER BY id DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY id ASC")
    suspend fun getAllExpensesOnce(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Query("DELETE FROM expenses WHERE id = :expenseId")
    suspend fun deleteExpenseById(expenseId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExpensesStrict(expenses: List<ExpenseEntity>)

    // App Settings
    @Query("SELECT * FROM app_settings")
    fun observeSettings(): Flow<List<AppSettingEntity>>

    @Query("SELECT * FROM app_settings")
    suspend fun getAllSettingsOnce(): List<AppSettingEntity>

    @Query("SELECT setting_value FROM app_settings WHERE setting_key = :key LIMIT 1")
    suspend fun getSettingValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSetting(setting: AppSettingEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSettings(settings: List<AppSettingEntity>)

    // Activity Logs
    @Query("SELECT * FROM activity_logs ORDER BY id DESC LIMIT 150")
    fun observeActivityLogs(): Flow<List<ActivityLogEntity>>

    @Query("SELECT * FROM activity_logs ORDER BY id ASC")
    suspend fun getAllActivityLogsOnce(): List<ActivityLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivityLog(log: ActivityLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertActivityLogsStrict(logs: List<ActivityLogEntity>)

    // Sync Queue
    @Query("SELECT * FROM sync_queue WHERE sync_status = 'pending' ORDER BY created_at DESC")
    fun observePendingSyncItems(): Flow<List<SyncQueueEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSyncItem(item: SyncQueueEntity): Long

    @Query("UPDATE sync_queue SET sync_status = 'synced', synced_at = :syncedAt WHERE sync_status = 'pending'")
    suspend fun markAllSyncItemsSynced(syncedAt: String)

    // Inventory & Sales Analytics (ONLY real confirmed sales!)
    @Query(
        """
        SELECT * FROM raw_materials
        WHERE is_active = 1 AND current_stock <= minimum_stock
        ORDER BY (current_stock - minimum_stock) ASC
        """
    )
    fun observeLowStockRawMaterials(): Flow<List<RawMaterialEntity>>

    @Query(
        """
        SELECT * FROM products
        WHERE is_active = 1 AND current_stock <= 0
        ORDER BY name_fr ASC
        """
    )
    fun observeOutOfStockProducts(): Flow<List<ProductEntity>>

    @Query(
        """
        SELECT
            (SELECT COUNT(*) FROM raw_materials WHERE is_active = 1) AS total_raw_materials,
            (SELECT COALESCE(SUM(current_stock), 0) FROM raw_materials WHERE is_active = 1) AS raw_materials_stock_qty,
            (SELECT COALESCE(SUM(current_stock * purchase_cost_dh), 0) FROM raw_materials WHERE is_active = 1) AS raw_materials_value_dh,
            (SELECT COUNT(*) FROM raw_materials WHERE is_active = 1 AND current_stock <= minimum_stock) AS low_raw_materials_count,
            (SELECT COUNT(*) FROM products WHERE is_active = 1) AS total_products,
            (SELECT COALESCE(SUM(current_stock), 0) FROM products WHERE is_active = 1) AS products_stock_qty,
            (SELECT COALESCE(SUM(current_stock * CASE WHEN purchase_price_dh > 0 THEN purchase_price_dh ELSE 0 END), 0) FROM products WHERE is_active = 1) AS products_value_dh,
            (SELECT COUNT(*) FROM products WHERE is_active = 1 AND current_stock <= 0) AS out_of_stock_products_count,
            (SELECT COUNT(*) FROM invoices WHERE invoice_type = 'sale' AND status = 'confirmed') AS total_orders_count,
            (SELECT COALESCE(SUM(total_dh), 0) FROM invoices WHERE invoice_type = 'sale' AND status = 'confirmed') AS delivered_revenue_dh,
            (SELECT COUNT(*) FROM customers) AS total_customers_count
        """
    )
    fun observeInventorySummary(): Flow<InventorySummaryRow>

    @Query(
        """
        SELECT
            c.id AS category_id,
            c.name_ar AS name_ar,
            c.name_fr AS name_fr,
            COUNT(p.id) AS product_count,
            COALESCE(SUM(p.current_stock), 0) AS total_stock,
            COALESCE(SUM(p.current_stock * p.wholesale_price_dh), 0) AS stock_value_dh
        FROM product_categories c
        LEFT JOIN products p ON p.category_id = c.id AND p.is_active = 1
        GROUP BY c.id
        ORDER BY total_stock DESC
        """
    )
    fun observeStockByCategory(): Flow<List<CategoryStockRow>>

    @Query(
        """
        SELECT
            substr(invoice_date, 1, 10) AS sale_date,
            COUNT(*) AS invoice_count,
            COALESCE(SUM(total_dh), 0) AS total_dh
        FROM invoices
        WHERE invoice_type = 'sale' AND status = 'confirmed'
        GROUP BY substr(invoice_date, 1, 10)
        ORDER BY sale_date DESC
        LIMIT 14
        """
    )
    fun observeRecentSalesByDate(): Flow<List<DailySalesRow>>

    @Query(
        """
        SELECT
            p.id AS product_id,
            p.name_ar AS name_ar,
            p.name_fr AS name_fr,
            p.sku AS sku,
            COALESCE(SUM(ii.quantity), 0) AS total_qty,
            COALESCE(SUM(ii.line_total_dh), 0) AS total_dh
        FROM invoice_items ii
        INNER JOIN products p ON p.id = ii.product_id
        INNER JOIN invoices inv ON inv.id = ii.invoice_id
        WHERE inv.invoice_type = 'sale' AND inv.status = 'confirmed'
        GROUP BY p.id
        ORDER BY total_dh DESC
        LIMIT 10
        """
    )
    fun observeTopSellingProducts(): Flow<List<TopProductSalesRow>>

    // Cleanup helpers (preserve products & settings unless explicitly requested)
    @Query("DELETE FROM production_consumption")
    suspend fun clearConsumption()

    @Query("DELETE FROM production_batches")
    suspend fun clearBatches()

    @Query("DELETE FROM invoice_items")
    suspend fun clearInvoiceItems()

    @Query("DELETE FROM payments")
    suspend fun clearPayments()

    @Query("DELETE FROM invoices")
    suspend fun clearInvoices()

    @Query("DELETE FROM stock_movements")
    suspend fun clearStockMovements()

    @Query("DELETE FROM sync_queue")
    suspend fun clearSyncQueue()

    @Query("DELETE FROM expenses")
    suspend fun clearExpenses()

    @Query("DELETE FROM activity_logs")
    suspend fun clearActivityLogs()

    @Query("DELETE FROM customers")
    suspend fun clearCustomers()

    @Query("DELETE FROM products")
    suspend fun clearProducts()

    @Query("DELETE FROM raw_materials")
    suspend fun clearRawMaterials()

    @Query("DELETE FROM product_categories")
    suspend fun clearCategories()

    @Query("DELETE FROM app_settings")
    suspend fun clearSettings()

    @Query("DELETE FROM app_settings WHERE setting_key IN ('kpi_sales_baseline', 'kpi_net_profit_baseline')")
    suspend fun removeLegacyFakeBaselines()
}
