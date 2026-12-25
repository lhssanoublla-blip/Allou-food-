package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AllouRepository
import com.example.data.CartItemModel
import com.example.data.local.*
import com.example.ui.theme.AppThemePalette
import com.example.ui.util.AppLang
import com.example.ui.util.CompanyInvoiceInfo
import com.example.ui.util.ProductImageHelper
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppTab(val route: String) {
    DASHBOARD("home"),
    SALES("sales"),
    INVENTORY("inventory"),
    PRODUCTS("products"),
    MORE("more")
}

enum class MoreSubScreen {
    NONE,
    AI_ASSISTANT,
    INVOICES,
    CUSTOMERS,
    EXPENSES,
    REPORTS,
    SETTINGS,
    PRODUCTION,
    ANALYTICS
}

enum class SalesFilterRange {
    TODAY, WEEK, MONTH, YEAR
}

data class ReceiptPreviewState(
    val invoice: InvoiceEntity,
    val items: List<InvoiceItemEntity>,
    val customerName: String
)

data class InvoiceProfitSummary(
    val totalPurchaseCostDh: Double,
    val totalSalesDh: Double,
    val totalProfitDh: Double,
    val marginPercent: Double,
    val hasCompleteCostData: Boolean,
    val hasLegacyFallback: Boolean,
    val missingCostItemsCount: Int
)

/**
 * Resolve an invoice line item's purchase unit cost in DH.
 *
 * Precedence:
 * 1. Valid positive historical snapshot saved on `invoice_items.unit_cost_dh` (> 0.0).
 * 2. Fallback to the product catalog's positive `purchase_price_dh` (> 0.0) when the snapshot
 *    is NULL or invalid (`<= 0.0`, e.g. from pre-v3 migration before catalog costs were entered).
 * 3. Otherwise returns `0.0` flagged as fallback/missing so callers mark profit incomplete rather
 *    than silently treating cost as valid zero.
 */
fun resolveItemUnitCostDh(
    item: InvoiceItemEntity,
    productsMap: Map<Long, ProductEntity>
): Pair<Double, Boolean> {
    val saved = item.unitCostDh
    if (saved != null && saved > 0.0) {
        return saved to false
    }
    val catalogCost = productsMap[item.productId]?.purchasePriceDh
    if (catalogCost != null && catalogCost > 0.0) {
        return catalogCost to true
    }
    return 0.0 to true
}

fun calculateInvoiceProfit(
    invoice: InvoiceEntity,
    items: List<InvoiceItemEntity>,
    productsMap: Map<Long, ProductEntity>
): InvoiceProfitSummary {
    val grossProducts = if (items.isNotEmpty()) items.sumOf { it.lineTotalDh } else invoice.subtotalDh
    // Strictly excludes delivery/transportation charges (extraExpenseDh) and general operating expenses
    val productSales = (grossProducts - invoice.discountDh).coerceAtLeast(0.0)
    var purchaseCost = 0.0
    var hasLegacyFallback = false
    var missingCount = 0

    for (item in items) {
        val (unitCost, usedFallback) = resolveItemUnitCostDh(item, productsMap)
        if (usedFallback) {
            hasLegacyFallback = true
        }
        if (unitCost <= 0.0) {
            missingCount++
        }
        purchaseCost += unitCost * item.quantity
    }

    val profit = productSales - purchaseCost
    val marginPct = if (productSales > 0.009) (profit / productSales) * 100.0 else 0.0
    val complete = items.isNotEmpty() && missingCount == 0

    return InvoiceProfitSummary(
        totalPurchaseCostDh = purchaseCost,
        totalSalesDh = productSales,
        totalProfitDh = profit,
        marginPercent = marginPct,
        hasCompleteCostData = complete,
        hasLegacyFallback = hasLegacyFallback,
        missingCostItemsCount = missingCount
    )
}


data class InventoryAnalyticsState(
    val summary: InventorySummaryRow = InventorySummaryRow(),
    val lowStockRawMaterials: List<RawMaterialEntity> = emptyList(),
    val outOfStockProducts: List<ProductEntity> = emptyList(),
    val stockByCategory: List<CategoryStockRow> = emptyList(),
    val recentSalesByDate: List<DailySalesRow> = emptyList(),
    val topSellingProducts: List<TopProductSalesRow> = emptyList()
)

data class AllouUiState(
    val isLoading: Boolean = true,
    val showSplash: Boolean = true,
    val currentTab: AppTab = AppTab.DASHBOARD,
    val moreSubScreen: MoreSubScreen = MoreSubScreen.NONE,
    val inventoryAnalytics: InventoryAnalyticsState = InventoryAnalyticsState(),
    val roles: List<RoleEntity> = emptyList(),
    val users: List<UserEntity> = emptyList(),
    val categories: List<ProductCategoryEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val allProducts: List<ProductEntity> = emptyList(),
    val rawMaterials: List<RawMaterialEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val productionBatches: List<ProductionBatchEntity> = emptyList(),
    val productionConsumptions: List<ProductionConsumptionEntity> = emptyList(),
    val stockMovements: List<StockMovementEntity> = emptyList(),
    val invoices: List<InvoiceEntity> = emptyList(),
    val invoiceItems: List<InvoiceItemEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val activityLogs: List<ActivityLogEntity> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
    val pendingSyncItems: List<SyncQueueEntity> = emptyList(),
    val selectedCustomerId: Long? = null,
    val saleMode: String = "wholesale", // "wholesale" | "retail"
    val cartQuantities: Map<Long, Int> = emptyMap(),
    val cartPriceOverrides: Map<Long, Double> = emptyMap(),
    val receiptPreview: ReceiptPreviewState? = null,
    val showNotifications: Boolean = false,
    val snackMessage: String? = null
) {
    val productsMap: Map<Long, ProductEntity> get() = products.associateBy { it.id }
    val allProductsMap: Map<Long, ProductEntity> get() = (if (allProducts.isNotEmpty()) allProducts else products).associateBy { it.id }
    val customersMap: Map<Long, CustomerEntity> get() = customers.associateBy { it.id }
    val categoriesMap: Map<Long, ProductCategoryEntity> get() = categories.associateBy { it.id }
    val rawMaterialsMap: Map<Long, RawMaterialEntity> get() = rawMaterials.associateBy { it.id }
    val rolesMap: Map<Long, RoleEntity> get() = roles.associateBy { it.id }

    private val todayPrefix: String
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private val monthPrefix: String
        get() = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    private val yearPrefix: String
        get() = SimpleDateFormat("yyyy", Locale.US).format(Date())

    // ONLY real confirmed sales (exclude cancelled!)
    val confirmedInvoices: List<InvoiceEntity>
        get() = invoices.filter { it.invoiceType == "sale" && it.status == "confirmed" }

    val demoInvoicesCount: Int
        get() = invoices.count { it.isDemo == 1 }

    val todaySalesDh: Double
        get() = confirmedInvoices.filter { it.invoiceDate.startsWith(todayPrefix) }.sumOf { it.totalDh }

    val monthlySalesDh: Double
        get() = confirmedInvoices.filter { it.invoiceDate.startsWith(monthPrefix) }.sumOf { it.totalDh }

    val yearlySalesDh: Double
        get() = confirmedInvoices.filter { it.invoiceDate.startsWith(yearPrefix) }.sumOf { it.totalDh }

    val totalSalesDh: Double
        get() = confirmedInvoices.sumOf { it.totalDh }

    val totalProductSalesDh: Double
        get() = confirmedInvoices.sumOf { invoiceProductSalesDh(it) }

    val totalDiscountsDh: Double
        get() = confirmedInvoices.sumOf { it.discountDh }

    val totalExpensesDh: Double
        get() = expenses.sumOf { it.amountDh }

    /**
     * Exact product-level profit summary for an invoice (owner-only, never printed on customer docs).
     *
     * Rules:
     * - Purchase cost = SUM(quantity * saved unit_cost_dh snapshot; fallback to product.purchasePriceDh ONLY for legacy null rows).
     * - Product sales = SUM(line_total_dh) - invoice.discountDh (STRICTLY excludes delivery/transportation charges `extraExpenseDh` and general expenses).
     * - Product profit = Product sales - Purchase cost.
     * - Missing purchase cost (<= 0.0) marks the calculation incomplete; cost is never assumed to be valid zero.
     */
    fun invoiceProfitSummary(invoice: InvoiceEntity): InvoiceProfitSummary =
        calculateInvoiceProfit(
            invoice = invoice,
            items = invoiceItems.filter { it.invoiceId == invoice.id },
            productsMap = allProductsMap
        )

    fun invoiceCostDh(invoiceId: Long): Double = invoiceItems
        .filter { it.invoiceId == invoiceId }
        .sumOf { item ->
            val (cost, _) = resolveItemUnitCostDh(item, allProductsMap)
            cost * item.quantity
        }

    fun invoiceProductSalesDh(invoice: InvoiceEntity): Double {
        val items = invoiceItems.filter { it.invoiceId == invoice.id }
        val grossProducts = if (items.isNotEmpty()) items.sumOf { it.lineTotalDh } else invoice.subtotalDh
        return (grossProducts - invoice.discountDh).coerceAtLeast(0.0)
    }

    fun invoiceProfitDh(invoice: InvoiceEntity): Double =
        invoiceProductSalesDh(invoice) - invoiceCostDh(invoice.id)

    fun invoiceMarginPercent(invoice: InvoiceEntity): Double {
        val productSales = invoiceProductSalesDh(invoice)
        return if (productSales > 0.009) (invoiceProfitDh(invoice) / productSales) * 100.0 else 0.0
    }

    fun invoiceHasLegacyCostFallback(invoiceId: Long): Boolean =
        invoiceItems.any { it.invoiceId == invoiceId && (it.unitCostDh == null || it.unitCostDh <= 0.0) }

    fun invoiceHasCompleteCostData(invoiceId: Long): Boolean {
        val items = invoiceItems.filter { it.invoiceId == invoiceId }
        if (items.isEmpty()) return false
        return items.all { item ->
            val (cost, _) = resolveItemUnitCostDh(item, allProductsMap)
            cost > 0.0
        }
    }

    /**
     * Real Cost of Goods Sold (COGS) calculated from saved per-line historical cost snapshots
     * (`invoice_items.unit_cost_dh`). Falls back safely to the product's current `purchase_price_dh`
     * only for legacy rows whose snapshot is NULL or invalid (`<= 0.0`).
     */
    val totalCogsDh: Double
        get() = confirmedInvoices.sumOf { invoiceCostDh(it.id) }

    val legacyCostFallbackItemsCount: Int
        get() {
            val confirmedIds = confirmedInvoices.map { it.id }.toSet()
            return invoiceItems.count {
                confirmedIds.contains(it.invoiceId) && (it.unitCostDh == null || it.unitCostDh <= 0.0)
            }
        }

    val missingCostItemsCount: Int
        get() {
            val confirmedIds = confirmedInvoices.map { it.id }.toSet()
            return invoiceItems.count { item ->
                if (!confirmedIds.contains(item.invoiceId)) false
                else {
                    val (cost, _) = resolveItemUnitCostDh(item, allProductsMap)
                    cost <= 0.0
                }
            }
        }

    /**
     * True only when there is at least one confirmed sale AND every line item has a recorded
     * positive purchase cost (snapshot or product purchase price fallback).
     */
    val hasCompleteCostData: Boolean
        get() = confirmedInvoices.isNotEmpty() && missingCostItemsCount == 0

    /**
     * Product Gross Profit across all confirmed sales (excludes delivery charges & general expenses).
     */
    val grossMarginDh: Double
        get() = confirmedInvoices.sumOf { invoiceProfitDh(it) }

    /**
     * Net Profit = Product Gross Profit - Operating Expenses.
     */
    val netProfitDh: Double
        get() = grossMarginDh - totalExpensesDh

    val totalInvoicesCount: Int
        get() = confirmedInvoices.size

    val lowStockProducts: List<ProductEntity>
        get() = products.filter { it.currentStock <= it.minimumStock }

    val lowStockMaterials: List<RawMaterialEntity>
        get() = rawMaterials.filter { it.currentStock <= it.minimumStock }

    val totalAlertsCount: Int
        get() = lowStockProducts.size

    val inventoryValueDh: Double
        get() = products.sumOf { it.currentStock.coerceAtLeast(0.0) * it.purchasePriceDh.coerceAtLeast(0.0) }

    val productsMissingCostCount: Int
        get() = products.count { it.purchasePriceDh <= 0.0 }

    val dailyProductionQty: Double
        get() = productionBatches.filter { it.productionDate.startsWith(todayPrefix) }.sumOf { it.producedQuantity }

    val totalReceivablesDh: Double
        get() = confirmedInvoices.sumOf { (it.totalDh - it.paidDh).coerceAtLeast(0.0) }

    val cartItems: List<CartItemModel>
        get() = cartQuantities.mapNotNull { (pid, qty) ->
            if (qty <= 0) null
            else productsMap[pid]?.let {
                CartItemModel(
                    product = it,
                    quantity = qty,
                    unitPriceOverrideDh = cartPriceOverrides[pid],
                    saleMode = saleMode
                )
            }
        }

    val cartSubtotalDh: Double
        get() = cartItems.sumOf { it.lineTotalDh }

    val cartCostDh: Double
        get() = cartItems.sumOf { it.product.purchasePriceDh * it.quantity }

    val cartProfitDh: Double
        get() = cartSubtotalDh - cartCostDh

    val language: AppLang
        get() = AppLang.fromCode(settings["language"])

    val themePalette: AppThemePalette
        get() = AppThemePalette.fromKey(settings["theme_palette"])

    val allowNegativeStock: Boolean
        get() = settings["allow_negative_stock"] == "true"

    val confirmSensitiveOps: Boolean
        get() = settings["confirm_sensitive_ops"] != "false"

    val printerPaperWidthMm: Int
        get() = settings["printer_paper_width_mm"]?.toIntOrNull() ?: 80

    val printerDeviceName: String
        get() = settings["printer_device_name"] ?: "POS-80-BT-ALLOU"

    val invoicePrefix: String
        get() = settings["invoice_prefix"] ?: "INV-${yearPrefix}-"

    val companyInfo: CompanyInvoiceInfo
        get() = CompanyInvoiceInfo(
            name = settings["company_name"] ?: "ALLOU FOOD",
            address = settings["company_address"] ?: "Tanger, Maroc",
            phone = settings["company_phone"] ?: "",
            email = settings["company_email"] ?: "",
            ice = settings["company_ice"] ?: "",
            footer = settings["invoice_footer"] ?: if (language == AppLang.FR) {
                "Merci pour votre confiance en ALLOU FOOD"
            } else {
                "شكراً لثقتكم في ALLOU FOOD"
            },
            taxRatePercent = settings["tax_rate_percent"]?.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
        )

    fun productImagePath(productId: Long): String? = settings["product_image_$productId"]

    fun customerTotalPurchases(customerId: Long): Double {
        return confirmedInvoices.filter { it.customerId == customerId }.sumOf { it.totalDh }
    }

    fun customerTotalPaid(customerId: Long): Double {
        return confirmedInvoices.filter { it.customerId == customerId }.sumOf { it.paidDh }
    }

    fun customerBalanceDue(customerId: Long): Double {
        return (customerTotalPurchases(customerId) - customerTotalPaid(customerId)).coerceAtLeast(0.0)
    }
}

class AllouViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AllouDatabase.getInstance(application)
    private val repository = AllouRepository(database.allouDao(), database)

    private val _localState = MutableStateFlow(LocalUiControls())

    private data class LocalUiControls(
        val isReady: Boolean = false,
        val showSplash: Boolean = true,
        val currentTab: AppTab = AppTab.DASHBOARD,
        val moreSubScreen: MoreSubScreen = MoreSubScreen.NONE,
        val selectedCustomerId: Long? = null,
        val saleMode: String = "wholesale",
        val cartQuantities: Map<Long, Int> = emptyMap(),
        val cartPriceOverrides: Map<Long, Double> = emptyMap(),
        val receiptPreview: ReceiptPreviewState? = null,
        val showNotifications: Boolean = false,
        val snackMessage: String? = null
    )

    private val catalogFlow = combine(
        repository.roles,
        repository.users,
        repository.categories,
        repository.allProducts,
        repository.rawMaterials
    ) { roles, users, cats, allProds, mats ->
        CatalogBundle(roles, users, cats, allProds.filter { it.isActive == 1 }, allProds, mats)
    }

    private val opsFlow = combine(
        repository.customers,
        repository.productionBatches,
        repository.productionConsumptions,
        repository.stockMovements,
        repository.expenses
    ) { customers, batches, consumptions, movements, expenses ->
        OpsBundle(customers, batches, consumptions, movements, expenses)
    }

    private val salesFlow = combine(
        repository.invoices,
        repository.invoiceItems,
        repository.payments,
        repository.settings,
        repository.activityLogs
    ) { invoices, items, payments, settingsList, logs ->
        SalesBundle(
            invoices = invoices,
            invoiceItems = items,
            payments = payments,
            settings = settingsList.associate { it.settingKey to it.settingValue },
            activityLogs = logs
        )
    }

    private val analyticsFlow = combine(
        combine(repository.inventorySummary, repository.lowStockRawMaterials, repository.outOfStockProducts) { s, l, o -> Triple(s, l, o) },
        combine(repository.stockByCategory, repository.recentSalesByDate, repository.topSellingProducts) { c, d, t -> Triple(c, d, t) },
        repository.pendingSyncItems
    ) { left, right, sync ->
        Pair(
            InventoryAnalyticsState(left.first, left.second, left.third, right.first, right.second, right.third),
            sync
        )
    }

    val uiState: StateFlow<AllouUiState> = combine(
        catalogFlow,
        opsFlow,
        salesFlow,
        analyticsFlow,
        _localState
    ) { catalog, ops, sales, analyticsPair, local ->
        val validCustomerId = local.selectedCustomerId?.takeIf { id -> ops.customers.any { it.id == id } }

        AllouUiState(
            isLoading = !local.isReady,
            showSplash = local.showSplash,
            currentTab = local.currentTab,
            moreSubScreen = local.moreSubScreen,
            inventoryAnalytics = analyticsPair.first,
            roles = catalog.roles,
            users = catalog.users,
            categories = catalog.categories,
            products = catalog.products,
            allProducts = catalog.allProducts,
            rawMaterials = catalog.rawMaterials,
            customers = ops.customers,
            productionBatches = ops.batches,
            productionConsumptions = ops.consumptions,
            stockMovements = ops.movements,
            invoices = sales.invoices,
            invoiceItems = sales.invoiceItems,
            payments = sales.payments,
            expenses = ops.expenses,
            activityLogs = sales.activityLogs,
            settings = sales.settings,
            pendingSyncItems = analyticsPair.second,
            selectedCustomerId = validCustomerId,
            saleMode = local.saleMode,
            cartQuantities = local.cartQuantities,
            cartPriceOverrides = local.cartPriceOverrides,
            receiptPreview = local.receiptPreview,
            showNotifications = local.showNotifications,
            snackMessage = local.snackMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AllouUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureSeeded(getApplication())
            _localState.update { it.copy(isReady = true) }
        }
    }

    private fun msg(ar: String, fr: String): String = if (uiState.value.language == AppLang.FR) fr else ar

    fun dismissSplash() { _localState.update { it.copy(showSplash = false) } }

    fun navigateTo(tab: AppTab) {
        _localState.update { it.copy(currentTab = tab, moreSubScreen = MoreSubScreen.NONE) }
    }

    fun openSubScreen(sub: MoreSubScreen) {
        _localState.update { it.copy(currentTab = AppTab.MORE, moreSubScreen = sub) }
    }

    fun closeSubScreen() {
        _localState.update { it.copy(moreSubScreen = MoreSubScreen.NONE) }
    }

    fun setNotificationsVisible(visible: Boolean) { _localState.update { it.copy(showNotifications = visible) } }
    fun clearSnackMessage() { _localState.update { it.copy(snackMessage = null) } }
    fun showMessage(text: String) { _localState.update { it.copy(snackMessage = text) } }

    // ---- POS / Cart ----
    fun selectCustomer(customerId: Long?) { _localState.update { it.copy(selectedCustomerId = customerId) } }
    fun setSaleMode(mode: String) { _localState.update { it.copy(saleMode = mode, cartPriceOverrides = emptyMap()) } }

    fun updateCartQuantity(productId: Long, delta: Int) {
        val current = uiState.value
        val prod = current.productsMap[productId]
        _localState.update { state ->
            val oldQty = state.cartQuantities[productId] ?: 0
            val next = (oldQty + delta).coerceAtLeast(0)
            if (delta > 0 && !current.allowNegativeStock && prod != null && next > prod.currentStock) {
                return@update state.copy(
                    snackMessage = msg(
                        "المخزون غير كافٍ (${prod.currentStock.toInt()} متوفر)",
                        "Stock insuffisant (${prod.currentStock.toInt()} dispo)"
                    )
                )
            }
            val map = state.cartQuantities.toMutableMap()
            if (next == 0) map.remove(productId) else map[productId] = next
            state.copy(cartQuantities = map)
        }
    }

    fun setCartItemPriceOverride(productId: Long, price: Double?) {
        _localState.update { state ->
            val map = state.cartPriceOverrides.toMutableMap()
            if (price == null || price < 0.0) map.remove(productId) else map[productId] = price
            state.copy(cartPriceOverrides = map)
        }
    }

    fun clearCart() {
        _localState.update { it.copy(cartQuantities = emptyMap(), cartPriceOverrides = emptyMap()) }
    }

    fun issueInvoice(
        discountDh: Double = 0.0,
        extraExpenseDh: Double = 0.0,
        paymentMethod: String = "cash",
        paidDhInput: Double? = null,
        notes: String? = null
    ) {
        val current = uiState.value
        val items = current.cartItems
        if (items.isEmpty()) {
            showMessage(msg("اختر منتجاً واحداً على الأقل", "Ajoutez au moins un produit"))
            return
        }
        val customer = current.selectedCustomerId?.let { current.customersMap[it] }
        val customerName = customer?.name ?: msg("زبون مباشر", "Client comptoir")

        viewModelScope.launch {
            val result = repository.issueInvoice(
                customerId = customer?.id,
                cartItems = items,
                discountDh = discountDh,
                extraExpenseDh = extraExpenseDh,
                paymentMethod = paymentMethod,
                paidDhInput = paidDhInput,
                saleMode = current.saleMode,
                notes = notes,
                allowNegativeStock = current.allowNegativeStock
            )
            result.onSuccess { invoice ->
                val previewItems = repository.getInvoiceItemsByInvoiceId(invoice.id).ifEmpty {
                    items.map { ci ->
                        InvoiceItemEntity(
                            invoiceId = invoice.id,
                            productId = ci.product.id,
                            quantity = ci.quantity.toDouble(),
                            unitPriceDh = ci.effectiveUnitPriceDh,
                            unitCostDh = ci.unitCostDh,
                            discountDh = 0.0,
                            lineTotalDh = ci.lineTotalDh
                        )
                    }
                }
                _localState.update {
                    it.copy(
                        cartQuantities = emptyMap(),
                        cartPriceOverrides = emptyMap(),
                        receiptPreview = ReceiptPreviewState(invoice, previewItems, customerName),
                        snackMessage = msg("تم إصدار الفاتورة ${invoice.invoiceNumber}", "Facture ${invoice.invoiceNumber} créée")
                    )
                }
            }.onFailure { err ->
                val m = err.message ?: "Error"
                if (m.startsWith("INSUFFICIENT_STOCK:")) {
                    val parts = m.split(":")
                    val name = parts.getOrNull(1) ?: ""
                    val avail = parts.getOrNull(2) ?: "0"
                    showMessage(msg("المخزون غير كافٍ: $name ($avail متوفر)", "Stock insuffisant : $name ($avail dispo)"))
                } else {
                    showMessage(m)
                }
            }
        }
    }

    fun openReceiptPreview(invoice: InvoiceEntity) {
        val current = uiState.value
        val items = current.invoiceItems.filter { it.invoiceId == invoice.id }
        val customerName = current.customersMap[invoice.customerId]?.name ?: msg("زبون مباشر", "Client comptoir")
        _localState.update { it.copy(receiptPreview = ReceiptPreviewState(invoice, items, customerName)) }
    }

    fun closeReceiptPreview() { _localState.update { it.copy(receiptPreview = null) } }
    fun recordInvoicePrinted(invoiceId: Long) { viewModelScope.launch { repository.incrementPrintCount(invoiceId) } }

    fun cancelInvoice(invoiceId: Long, reason: String) {
        viewModelScope.launch {
            repository.cancelInvoice(invoiceId, reason).onSuccess {
                showMessage(msg("تم إلغاء الفاتورة واسترجاع المخزون", "Facture annulée et stock restauré"))
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Error")
            }
        }
    }

    fun deleteInvoice(invoiceId: Long) {
        viewModelScope.launch {
            repository.deleteInvoicePermanently(invoiceId)
            showMessage(msg("تم حذف الفاتورة", "Facture supprimée"))
        }
    }

    fun recordPayment(invoiceId: Long, amountDh: Double, method: String, reference: String?, notes: String?) {
        viewModelScope.launch {
            repository.recordCustomerPayment(invoiceId, amountDh, method, reference, notes)
            showMessage(msg("تم تسجيل الدفعة بنجاح", "Paiement enregistré"))
        }
    }

    // ---- Product CRUD ----
    fun addProduct(
        nameAr: String, nameFr: String, sku: String, barcode: String?,
        categoryId: Long?, netWeightG: Int, saleUnit: String,
        purchasePriceDh: Double, wholesalePriceDh: Double, retailPriceDh: Double,
        initialStock: Double, minimumStock: Double
    ) {
        viewModelScope.launch {
            repository.addProduct(
                nameAr, nameFr, sku, barcode, categoryId, netWeightG, saleUnit,
                purchasePriceDh, wholesalePriceDh, retailPriceDh, initialStock, minimumStock
            ).onSuccess {
                showMessage(msg("تمت إضافة المنتج بنجاح", "Produit ajouté avec succès"))
            }.onFailure { err ->
                showMessage(msg("خطأ (SKU أو الباركود مكرر): ${err.localizedMessage}", "Erreur : ${err.localizedMessage}"))
            }
        }
    }

    fun updateProduct(product: ProductEntity) {
        viewModelScope.launch {
            repository.updateProduct(product).onSuccess {
                showMessage(msg("تم تحديث المنتج", "Produit mis à jour"))
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Error")
            }
        }
    }

    fun deleteProduct(productId: Long) {
        viewModelScope.launch {
            repository.deleteProduct(productId)
            showMessage(msg("تم حذف المنتج", "Produit archivé"))
        }
    }

    fun addCategory(nameAr: String, nameFr: String) {
        viewModelScope.launch {
            repository.addCategory(nameAr, nameFr)
            showMessage(msg("تمت إضافة الفئة", "Catégorie ajoutée"))
        }
    }

    fun deleteCategory(id: Long) {
        viewModelScope.launch { repository.deleteCategory(id) }
    }

    // ---- Production & Inventory ----
    fun addProductionBatch(productId: Long, quantity: Double, unit: String, selectedMaterialIds: List<Long>, notes: String) {
        viewModelScope.launch {
            val code = repository.recordProductionBatch(productId, quantity, unit, selectedMaterialIds, notes)
            showMessage(msg("تم تسجيل دفعة الإنتاج $code", "Lot enregistré : $code"))
        }
    }

    fun recordProductStockMovement(productId: Long, movementType: String, quantity: Double, reason: String) {
        viewModelScope.launch {
            repository.recordProductStockMovement(productId, movementType, quantity, reason)
            showMessage(msg("تم تحديث المخزون وحفظ الحركة", "Stock mis à jour"))
        }
    }

    fun adjustRawMaterialStock(materialId: Long, delta: Double, movementType: String = if (delta >= 0) "in" else "out", reason: String = "") {
        viewModelScope.launch {
            repository.adjustRawMaterialStock(materialId, delta, movementType, reason)
            showMessage(msg("تم تحديث المادة الأولية", "Matière première mise à jour"))
        }
    }

    fun addRawMaterial(nameAr: String, nameFr: String, code: String, unit: String, costDh: Double, initialStock: Double, minStock: Double) {
        viewModelScope.launch {
            repository.addRawMaterial(nameAr, nameFr, code, unit, costDh, initialStock, minStock)
            showMessage(msg("تمت إضافة المادة الأولية", "Matière ajoutée"))
        }
    }

    // ---- Customer CRUD ----
    fun addCustomer(name: String, city: String, phone: String, address: String = "", type: String = "grossiste", notes: String = "") {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.addCustomer(name, city, phone, address, type, notes)
            _localState.update {
                it.copy(
                    selectedCustomerId = id,
                    snackMessage = msg("تمت إضافة الزبون \"$name\"", "Client \"$name\" ajouté")
                )
            }
        }
    }

    fun updateCustomer(customer: CustomerEntity) {
        viewModelScope.launch {
            repository.updateCustomer(customer)
            showMessage(msg("تم تحديث بيانات الزبون", "Client mis à jour"))
        }
    }

    fun deleteCustomer(customerId: Long) {
        viewModelScope.launch {
            repository.deleteCustomer(customerId)
            showMessage(msg("تم حذف الزبون", "Client supprimé"))
        }
    }

    // ---- Expenses CRUD ----
    fun addExpense(category: String, amountDh: Double, description: String, date: String) {
        if (amountDh <= 0.0) return
        viewModelScope.launch {
            repository.addExpense(category, amountDh, description, date)
            showMessage(msg("تم تسجيل المصروف", "Dépense enregistrée"))
        }
    }

    fun deleteExpense(expenseId: Long) {
        viewModelScope.launch {
            repository.deleteExpense(expenseId)
            showMessage(msg("تم حذف المصروف", "Dépense supprimée"))
        }
    }

    // ---- Users ----
    fun addUser(fullName: String, username: String, password: String, roleId: Long, phone: String) {
        viewModelScope.launch {
            repository.addUser(fullName, username, password, roleId, phone).onSuccess {
                showMessage(msg("تمت إضافة المستخدم", "Utilisateur ajouté"))
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Error")
            }
        }
    }

    fun updateUser(user: UserEntity, newPassword: String? = null) {
        viewModelScope.launch {
            repository.updateUser(user, newPassword).onSuccess {
                showMessage(msg("تم تحديث المستخدم بنجاح", "Utilisateur mis à jour"))
            }.onFailure { err ->
                if (err.message == "LAST_ADMIN_PROTECTED") {
                    showMessage(
                        msg(
                            "لا يمكن إزالة صلاحية آخر مدير نظام",
                            "Impossible de retirer le dernier administrateur"
                        )
                    )
                } else {
                    showMessage(err.localizedMessage ?: "Error")
                }
            }
        }
    }

    fun deleteUser(userId: Long) {
        viewModelScope.launch {
            repository.deleteUser(userId).onSuccess {
                showMessage(msg("تم حذف المستخدم", "Utilisateur supprimé"))
            }.onFailure { err ->
                if (err.message == "LAST_ADMIN_PROTECTED") {
                    showMessage(
                        msg(
                            "لا يمكن حذف آخر مدير نظام متبقٍ",
                            "Impossible de supprimer le dernier administrateur"
                        )
                    )
                } else {
                    showMessage(err.localizedMessage ?: "Error")
                }
            }
        }
    }

    // ---- Settings & Appearance ----
    fun updateSetting(key: String, value: String, toast: String? = null) {
        viewModelScope.launch {
            repository.updateSetting(key, value)
            if (toast != null) showMessage(toast)
        }
    }

    fun setLanguage(lang: AppLang) {
        viewModelScope.launch {
            repository.updateSetting("language", lang.code)
            showMessage(if (lang == AppLang.FR) "Langue : Français" else "اللغة: العربية")
        }
    }

    fun setThemePalette(palette: AppThemePalette) {
        viewModelScope.launch {
            repository.updateSetting("theme_palette", palette.key)
            showMessage(msg("تم تطبيق المظهر: ${palette.labelAr}", "Thème : ${palette.labelFr}"))
        }
    }

    fun saveCustomProductImage(productId: Long, uri: Uri) {
        viewModelScope.launch {
            val savedPath = ProductImageHelper.saveCustomProductImage(getApplication(), productId, uri)
            if (savedPath != null) {
                repository.updateSetting("product_image_$productId", savedPath)
                showMessage(msg("تم تحديث صورة المنتج", "Image du produit mise à jour"))
            }
        }
    }

    fun resetCustomProductImage(productId: Long) {
        viewModelScope.launch {
            ProductImageHelper.clearCustomProductImage(getApplication(), productId)
            repository.updateSetting("product_image_$productId", "")
            showMessage(msg("تمت استعادة الصورة الافتراضية", "Image par défaut restaurée"))
        }
    }

    fun syncPendingData() {
        viewModelScope.launch {
            repository.syncPendingQueue()
            showMessage(msg("تمت مزامنة السجل المحلي", "File de synchronisation traitée"))
        }
    }

    // ---- Backup & Safe Database Cleanup ----
    fun createBackup(onReady: (File) -> Unit) {
        viewModelScope.launch {
            runCatching {
                repository.createJsonBackupFile(getApplication())
            }.onSuccess { file ->
                showMessage(msg("تم إنشاء النسخة الاحتياطية: ${file.name}", "Sauvegarde créée : ${file.name}"))
                onReady(file)
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Backup failed")
            }
        }
    }

    fun verifyBackupFromUri(uri: Uri, onResult: (com.example.data.BackupVerificationReport, String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Empty file")
                repository.verifyBackupJson(text) to text
            }.onSuccess { (report, rawJson) ->
                onResult(report, rawJson)
            }.onFailure { err ->
                showMessage(msg("فشل فحص الملف: ${err.localizedMessage}", "Erreur vérification : ${err.localizedMessage}"))
            }
        }
    }

    fun restoreBackupFromJson(jsonText: String) {
        viewModelScope.launch {
            repository.restoreFullBackup(getApplication(), jsonText)
                .onSuccess { report ->
                    showMessage(
                        msg(
                            "تمت الاستعادة الكاملة بنجاح (${report.summaryLine()})",
                            "Restauration complète réussie (${report.summaryLine()})"
                        )
                    )
                }.onFailure { err ->
                    showMessage(
                        msg(
                            "فشل الاستعادة (تم التراجع تلقائياً): ${err.localizedMessage}",
                            "Échec restauration (annulé) : ${err.localizedMessage}"
                        )
                    )
                }
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Empty file")
                repository.restoreFullBackup(getApplication(), text).getOrThrow()
            }.onSuccess { report ->
                showMessage(
                    msg(
                        "تمت الاستعادة الكاملة بنجاح (${report.summaryLine()})",
                        "Restauration complète réussie (${report.summaryLine()})"
                    )
                )
            }.onFailure { err ->
                showMessage(
                    msg(
                        "فشل الاستعادة (تم التراجع تلقائياً): ${err.localizedMessage}",
                        "Échec restauration (annulé) : ${err.localizedMessage}"
                    )
                )
            }
        }
    }

    fun cleanDemoRecordsOnly() {
        viewModelScope.launch {
            val count = repository.cleanDemoRecordsOnly(getApplication())
            showMessage(
                msg(
                    "تم حذف $count فاتورة تجريبية بعد أخذ نسخة احتياطية آمنة",
                    "$count facture(s) démo supprimée(s) (sauvegarde effectuée)"
                )
            )
        }
    }

    fun resetAllTransactionsKeepingCatalog() {
        viewModelScope.launch {
            repository.resetAllTransactionsKeepingCatalog(getApplication())
            _localState.update {
                it.copy(
                    cartQuantities = emptyMap(),
                    cartPriceOverrides = emptyMap(),
                    snackMessage = msg(
                        "تم تصفير المبيعات والفواتير وحفظ نسخة احتياطية (المنتجات والإعدادات محفوظة)",
                        "Transactions réinitialisées avec sauvegarde (produits et paramètres conservés)"
                    )
                )
            }
        }
    }

    private data class CatalogBundle(
        val roles: List<RoleEntity>,
        val users: List<UserEntity>,
        val categories: List<ProductCategoryEntity>,
        val products: List<ProductEntity>,
        val allProducts: List<ProductEntity>,
        val rawMaterials: List<RawMaterialEntity>
    )

    private data class OpsBundle(
        val customers: List<CustomerEntity>,
        val batches: List<ProductionBatchEntity>,
        val consumptions: List<ProductionConsumptionEntity>,
        val movements: List<StockMovementEntity>,
        val expenses: List<ExpenseEntity>
    )

    private data class SalesBundle(
        val invoices: List<InvoiceEntity>,
        val invoiceItems: List<InvoiceItemEntity>,
        val payments: List<PaymentEntity>,
        val settings: Map<String, String>,
        val activityLogs: List<ActivityLogEntity>
    )
}
