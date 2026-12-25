package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RoleEntity::class,
        UserEntity::class,
        ProductCategoryEntity::class,
        ProductEntity::class,
        RawMaterialEntity::class,
        RecipeEntity::class,
        RecipeItemEntity::class,
        CustomerEntity::class,
        SupplierEntity::class,
        PurchaseEntity::class,
        PurchaseItemEntity::class,
        ProductionBatchEntity::class,
        ProductionConsumptionEntity::class,
        StockMovementEntity::class,
        InvoiceEntity::class,
        InvoiceItemEntity::class,
        PaymentEntity::class,
        ExpenseEntity::class,
        AppSettingEntity::class,
        SyncQueueEntity::class,
        ActivityLogEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AllouDatabase : RoomDatabase() {
    abstract fun allouDao(): AllouDao

    companion object {
        @Volatile
        private var INSTANCE: AllouDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN purchase_price_dh REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE products ADD COLUMN minimum_stock REAL NOT NULL DEFAULT 10.0")

                db.execSQL("ALTER TABLE stock_movements ADD COLUMN reason TEXT")
                db.execSQL("ALTER TABLE stock_movements ADD COLUMN user_name TEXT")
                db.execSQL("ALTER TABLE stock_movements ADD COLUMN stock_after REAL")

                db.execSQL("ALTER TABLE invoices ADD COLUMN extra_expense_dh REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE invoices ADD COLUMN sale_mode TEXT NOT NULL DEFAULT 'wholesale'")
                db.execSQL("ALTER TABLE invoices ADD COLUMN status TEXT NOT NULL DEFAULT 'confirmed'")
                db.execSQL("ALTER TABLE invoices ADD COLUMN is_demo INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE invoices ADD COLUMN user_name TEXT")

                // Flag legacy pre-seeded sample invoice as demo so user can safely clean it up
                db.execSQL("UPDATE invoices SET is_demo = 1 WHERE invoice_number = 'INV-2026-1001'")

                db.execSQL("ALTER TABLE expenses ADD COLUMN user_name TEXT")

                // Remove legacy fake baseline KPI keys so statistics are always real
                db.execSQL("DELETE FROM app_settings WHERE setting_key IN ('kpi_sales_baseline', 'kpi_net_profit_baseline')")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS activity_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        action TEXT NOT NULL,
                        details TEXT NOT NULL,
                        user_name TEXT NOT NULL,
                        created_at TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_logs_created_at ON activity_logs (created_at)")
            }
        }

        /**
         * v2 -> v3: Add historical purchase cost snapshot column (`unit_cost_dh`) to `invoice_items`.
         *
         * Legacy fallback behavior:
         * - Existing rows created before v3 did not record purchase cost at sale time, so they are
         *   backfilled with each product's `purchase_price_dh` at the moment of migration to freeze
         *   them against future edits.
         * - If any imported/legacy row still has `unit_cost_dh IS NULL`, COGS calculation falls back
         *   to the product's current `purchase_price_dh` (or `0.0` if missing).
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE invoice_items ADD COLUMN unit_cost_dh REAL")
                db.execSQL(
                    """
                    UPDATE invoice_items
                    SET unit_cost_dh = (
                        SELECT p.purchase_price_dh
                        FROM products p
                        WHERE p.id = invoice_items.product_id
                    )
                    WHERE unit_cost_dh IS NULL
                      AND EXISTS (
                          SELECT 1
                          FROM products p
                          WHERE p.id = invoice_items.product_id
                            AND p.purchase_price_dh > 0.0
                      )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AllouDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AllouDatabase::class.java,
                    "allou_food_v1.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .addCallback(object : Callback() {
                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            db.setForeignKeyConstraintsEnabled(true)
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
