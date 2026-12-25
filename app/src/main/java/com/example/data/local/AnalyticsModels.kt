package com.example.data.local

import androidx.room.ColumnInfo

data class InventorySummaryRow(
    @ColumnInfo(name = "total_raw_materials") val totalRawMaterials: Int = 0,
    @ColumnInfo(name = "raw_materials_stock_qty") val rawMaterialsStockQty: Double = 0.0,
    @ColumnInfo(name = "raw_materials_value_dh") val rawMaterialsValueDh: Double = 0.0,
    @ColumnInfo(name = "low_raw_materials_count") val lowRawMaterialsCount: Int = 0,
    @ColumnInfo(name = "total_products") val totalProducts: Int = 0,
    @ColumnInfo(name = "products_stock_qty") val productsStockQty: Double = 0.0,
    @ColumnInfo(name = "products_value_dh") val productsValueDh: Double = 0.0,
    @ColumnInfo(name = "out_of_stock_products_count") val outOfStockProductsCount: Int = 0,
    @ColumnInfo(name = "total_orders_count") val totalOrdersCount: Int = 0,
    @ColumnInfo(name = "delivered_revenue_dh") val deliveredRevenueDh: Double = 0.0,
    @ColumnInfo(name = "total_customers_count") val totalCustomersCount: Int = 0
)

data class CategoryStockRow(
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "name_ar") val nameAr: String,
    @ColumnInfo(name = "name_fr") val nameFr: String?,
    @ColumnInfo(name = "product_count") val productCount: Int,
    @ColumnInfo(name = "total_stock") val totalStock: Double,
    @ColumnInfo(name = "stock_value_dh") val stockValueDh: Double
)

data class DailySalesRow(
    @ColumnInfo(name = "sale_date") val saleDate: String,
    @ColumnInfo(name = "invoice_count") val invoiceCount: Int,
    @ColumnInfo(name = "total_dh") val totalDh: Double
)

data class TopProductSalesRow(
    @ColumnInfo(name = "product_id") val productId: Long,
    @ColumnInfo(name = "name_ar") val nameAr: String,
    @ColumnInfo(name = "name_fr") val nameFr: String,
    @ColumnInfo(name = "sku") val sku: String,
    @ColumnInfo(name = "total_qty") val totalQty: Double,
    @ColumnInfo(name = "total_dh") val totalDh: Double
)
