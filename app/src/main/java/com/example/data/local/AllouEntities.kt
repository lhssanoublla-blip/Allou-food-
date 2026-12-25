package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "roles",
    indices = [Index(value = ["code"], unique = true)]
)
data class RoleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    @ColumnInfo(name = "name_ar") val nameAr: String,
    val description: String? = null
)

@Entity(
    tableName = "users",
    indices = [
        Index(value = ["username"], unique = true),
        Index(value = ["role_id"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = RoleEntity::class,
            parentColumns = ["id"],
            childColumns = ["role_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "full_name") val fullName: String,
    val username: String,
    @ColumnInfo(name = "password_hash") val passwordHash: String,
    @ColumnInfo(name = "role_id") val roleId: Long,
    val phone: String? = null,
    @ColumnInfo(name = "is_active") val isActive: Int = 1,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String? = null
)

@Entity(
    tableName = "product_categories",
    indices = [Index(value = ["code"], unique = true)]
)
data class ProductCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "name_ar") val nameAr: String,
    @ColumnInfo(name = "name_fr") val nameFr: String? = null,
    val code: String? = null
)

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["sku"], unique = true),
        Index(value = ["barcode"], unique = true),
        Index(value = ["category_id"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = ProductCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sku: String,
    @ColumnInfo(name = "name_ar") val nameAr: String,
    @ColumnInfo(name = "name_fr") val nameFr: String,
    @ColumnInfo(name = "category_id") val categoryId: Long? = null,
    @ColumnInfo(name = "net_weight_g") val netWeightG: Int,
    @ColumnInfo(name = "sale_unit") val saleUnit: String = "علبة",
    @ColumnInfo(name = "purchase_price_dh", defaultValue = "0.0") val purchasePriceDh: Double = 0.0,
    @ColumnInfo(name = "wholesale_price_dh") val wholesalePriceDh: Double = 0.0,
    @ColumnInfo(name = "retail_price_dh") val retailPriceDh: Double = 0.0,
    @ColumnInfo(name = "current_stock") val currentStock: Double = 0.0,
    @ColumnInfo(name = "minimum_stock", defaultValue = "10.0") val minimumStock: Double = 10.0,
    val barcode: String? = null,
    @ColumnInfo(name = "is_active") val isActive: Int = 1,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "raw_materials",
    indices = [Index(value = ["code"], unique = true)]
)
data class RawMaterialEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    @ColumnInfo(name = "name_ar") val nameAr: String,
    @ColumnInfo(name = "name_fr") val nameFr: String? = null,
    val unit: String = "Kg",
    @ColumnInfo(name = "purchase_cost_dh") val purchaseCostDh: Double = 0.0,
    @ColumnInfo(name = "current_stock") val currentStock: Double = 0.0,
    @ColumnInfo(name = "minimum_stock") val minimumStock: Double = 0.0,
    @ColumnInfo(name = "is_active") val isActive: Int = 1
)

@Entity(
    tableName = "recipes",
    indices = [
        Index(value = ["product_id", "version"], unique = true),
        Index(value = ["product_id"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["product_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "product_id") val productId: Long,
    val version: Int = 1,
    @ColumnInfo(name = "batch_output_qty") val batchOutputQty: Double = 1.0,
    @ColumnInfo(name = "output_unit") val outputUnit: String = "علبة",
    @ColumnInfo(name = "is_active") val isActive: Int = 1,
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "recipe_items",
    indices = [
        Index(value = ["recipe_id", "raw_material_id"], unique = true),
        Index(value = ["raw_material_id"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipe_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = RawMaterialEntity::class,
            parentColumns = ["id"],
            childColumns = ["raw_material_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ]
)
data class RecipeItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "recipe_id") val recipeId: Long,
    @ColumnInfo(name = "raw_material_id") val rawMaterialId: Long,
    val quantity: Double,
    val unit: String = "g"
)

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String? = null,
    val address: String? = null,
    val city: String? = null,
    @ColumnInfo(name = "customer_type") val customerType: String = "grossiste",
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String? = null,
    val address: String? = null,
    val notes: String? = null
)

@Entity(
    tableName = "purchases",
    indices = [Index(value = ["supplier_id"]), Index(value = ["created_by"])],
    foreignKeys = [
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplier_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ]
)
data class PurchaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "supplier_id") val supplierId: Long? = null,
    val reference: String? = null,
    @ColumnInfo(name = "purchase_date") val purchaseDate: String,
    @ColumnInfo(name = "total_dh") val totalDh: Double = 0.0,
    val status: String = "confirmed",
    @ColumnInfo(name = "created_by") val createdBy: Long? = null,
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "purchase_items",
    indices = [Index(value = ["purchase_id"]), Index(value = ["raw_material_id"])],
    foreignKeys = [
        ForeignKey(
            entity = PurchaseEntity::class,
            parentColumns = ["id"],
            childColumns = ["purchase_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = RawMaterialEntity::class,
            parentColumns = ["id"],
            childColumns = ["raw_material_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ]
)
data class PurchaseItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "purchase_id") val purchaseId: Long,
    @ColumnInfo(name = "raw_material_id") val rawMaterialId: Long,
    val quantity: Double,
    val unit: String,
    @ColumnInfo(name = "unit_cost_dh") val unitCostDh: Double = 0.0,
    @ColumnInfo(name = "line_total_dh") val lineTotalDh: Double = 0.0
)

@Entity(
    tableName = "production_batches",
    indices = [
        Index(value = ["batch_code"], unique = true),
        Index(value = ["production_date"]),
        Index(value = ["product_id"]),
        Index(value = ["recipe_id"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["product_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ]
)
data class ProductionBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "batch_code") val batchCode: String,
    @ColumnInfo(name = "product_id") val productId: Long,
    @ColumnInfo(name = "recipe_id") val recipeId: Long? = null,
    @ColumnInfo(name = "planned_quantity") val plannedQuantity: Double,
    @ColumnInfo(name = "produced_quantity") val producedQuantity: Double = 0.0,
    val unit: String = "Kg",
    @ColumnInfo(name = "production_date") val productionDate: String,
    @ColumnInfo(name = "expiry_date") val expiryDate: String? = null,
    val status: String = "completed",
    @ColumnInfo(name = "created_by") val createdBy: Long? = null,
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "production_consumption",
    indices = [Index(value = ["batch_id"]), Index(value = ["raw_material_id"])],
    foreignKeys = [
        ForeignKey(
            entity = ProductionBatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["batch_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = RawMaterialEntity::class,
            parentColumns = ["id"],
            childColumns = ["raw_material_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ]
)
data class ProductionConsumptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "batch_id") val batchId: Long,
    @ColumnInfo(name = "raw_material_id") val rawMaterialId: Long,
    val quantity: Double,
    val unit: String
)

@Entity(
    tableName = "stock_movements",
    indices = [
        Index(value = ["movement_date"]),
        Index(value = ["product_id"]),
        Index(value = ["raw_material_id"])
    ]
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "item_type") val itemType: String, // "raw_material" | "product"
    @ColumnInfo(name = "raw_material_id") val rawMaterialId: Long? = null,
    @ColumnInfo(name = "product_id") val productId: Long? = null,
    @ColumnInfo(name = "movement_type") val movementType: String, // "in", "out", "transfer", "count", "sale", "sale_cancel", "production_in", "adjustment"
    val quantity: Double,
    val unit: String,
    @ColumnInfo(name = "movement_date") val movementDate: String,
    @ColumnInfo(name = "reference_type") val referenceType: String? = null,
    @ColumnInfo(name = "reference_id") val referenceId: Long? = null,
    val notes: String? = null,
    val reason: String? = null,
    @ColumnInfo(name = "user_name") val userName: String? = null,
    @ColumnInfo(name = "stock_after") val stockAfter: Double? = null,
    @ColumnInfo(name = "created_by") val createdBy: Long? = null
)

@Entity(
    tableName = "invoices",
    indices = [
        Index(value = ["invoice_number"], unique = true),
        Index(value = ["invoice_date"]),
        Index(value = ["customer_id"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customer_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ]
)
data class InvoiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "invoice_number") val invoiceNumber: String,
    @ColumnInfo(name = "invoice_type") val invoiceType: String = "sale",
    @ColumnInfo(name = "customer_id") val customerId: Long? = null,
    @ColumnInfo(name = "invoice_date") val invoiceDate: String,
    @ColumnInfo(name = "subtotal_dh") val subtotalDh: Double = 0.0,
    @ColumnInfo(name = "discount_dh") val discountDh: Double = 0.0,
    @ColumnInfo(name = "extra_expense_dh", defaultValue = "0.0") val extraExpenseDh: Double = 0.0,
    @ColumnInfo(name = "total_dh") val totalDh: Double = 0.0,
    @ColumnInfo(name = "paid_dh") val paidDh: Double = 0.0,
    @ColumnInfo(name = "payment_status") val paymentStatus: String = "paid", // "paid" | "partial" | "unpaid" | "cancelled"
    @ColumnInfo(name = "payment_method") val paymentMethod: String? = "cash", // "cash" | "bank_transfer" | "credit"
    @ColumnInfo(name = "sale_mode", defaultValue = "'wholesale'") val saleMode: String = "wholesale", // "wholesale" | "retail"
    @ColumnInfo(name = "status", defaultValue = "'confirmed'") val status: String = "confirmed", // "confirmed" | "cancelled"
    @ColumnInfo(name = "is_demo", defaultValue = "0") val isDemo: Int = 0,
    @ColumnInfo(name = "user_name") val userName: String? = null,
    val notes: String? = null,
    @ColumnInfo(name = "created_by") val createdBy: Long? = null,
    @ColumnInfo(name = "print_count") val printCount: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "invoice_items",
    indices = [Index(value = ["invoice_id"]), Index(value = ["product_id"])],
    foreignKeys = [
        ForeignKey(
            entity = InvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoice_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["product_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ]
)
data class InvoiceItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "invoice_id") val invoiceId: Long,
    @ColumnInfo(name = "product_id") val productId: Long,
    val quantity: Double,
    @ColumnInfo(name = "unit_price_dh") val unitPriceDh: Double,
    @ColumnInfo(name = "unit_cost_dh") val unitCostDh: Double? = null,
    @ColumnInfo(name = "discount_dh") val discountDh: Double = 0.0,
    @ColumnInfo(name = "line_total_dh") val lineTotalDh: Double
)

@Entity(
    tableName = "payments",
    indices = [Index(value = ["invoice_id"])],
    foreignKeys = [
        ForeignKey(
            entity = InvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoice_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "invoice_id") val invoiceId: Long,
    @ColumnInfo(name = "amount_dh") val amountDh: Double,
    @ColumnInfo(name = "payment_method") val paymentMethod: String = "cash",
    @ColumnInfo(name = "payment_date") val paymentDate: String,
    val reference: String? = null,
    @ColumnInfo(name = "received_by") val receivedBy: Long? = null,
    val notes: String? = null
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "expense_date") val expenseDate: String,
    val category: String,
    val description: String? = null,
    @ColumnInfo(name = "amount_dh") val amountDh: Double,
    @ColumnInfo(name = "user_name") val userName: String? = null,
    @ColumnInfo(name = "created_by") val createdBy: Long? = null
)

@Entity(tableName = "app_settings")
data class AppSettingEntity(
    @PrimaryKey
    @ColumnInfo(name = "setting_key") val settingKey: String,
    @ColumnInfo(name = "setting_value") val settingValue: String
)

@Entity(
    tableName = "sync_queue",
    indices = [Index(value = ["sync_status", "created_at"])]
)
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "table_name") val tableName: String,
    @ColumnInfo(name = "record_id") val recordId: Long,
    val operation: String,
    @ColumnInfo(name = "payload_json") val payloadJson: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "synced_at") val syncedAt: String? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: String = "pending",
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0
)

@Entity(
    tableName = "activity_logs",
    indices = [Index(value = ["created_at"])]
)
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val action: String,
    val details: String,
    @ColumnInfo(name = "user_name") val userName: String = "Admin",
    @ColumnInfo(name = "created_at") val createdAt: String
)
