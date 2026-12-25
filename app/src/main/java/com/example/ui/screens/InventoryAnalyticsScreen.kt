package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.ui.AllouUiState
import com.example.ui.theme.*
import com.example.ui.util.AppLang
import com.example.ui.util.FormatUtils
import com.example.ui.util.LocalAppLang
import com.example.ui.util.ProductThumbImage
import com.example.ui.util.tr

private enum class StockChartTab { RAW_MATERIALS, PRODUCTS, CATEGORIES }

@Composable
fun InventoryAnalyticsScreen(
    uiState: AllouUiState,
    onQuickRestockRaw: (materialId: Long, amount: Double) -> Unit,
    onQuickRestockProduct: (productId: Long, amount: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current
    val analytics = uiState.inventoryAnalytics
    val summary = analytics.summary
    var stockTab by remember { mutableStateOf(StockChartTab.RAW_MATERIALS) }

    val lowRawAlerts = analytics.lowStockRawMaterials
    val zeroProducts = analytics.outOfStockProducts
    val totalAlerts = lowRawAlerts.size + zeroProducts.size

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .testTag("inventory_analytics_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Live SQLite Source Banner
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.horizontalGradient(listOf(palette.mid, palette.primary)))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Storage,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tr("تحليل مباشر من قاعدة SQLite", "Analyse SQLite en direct"),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.90f)
                            )
                        }
                        Text(
                            text = "ALLOU FOOD — Gestion",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                            color = Color.White
                        )
                        Text(
                            text = tr(
                                "حالة المخزون، التنبيهات، ومؤشرات المبيعات الحقيقية",
                                "État du stock, alertes et tendances de ventes"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (totalAlerts > 0) AmberSoftBg else palette.bright
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = totalAlerts.toString(),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                                color = if (totalAlerts > 0) AmberTextDark else Color.White
                            )
                            Text(
                                text = if (totalAlerts > 0) tr("تنبيه", "Alerte") else tr("ممتاز", "OK"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (totalAlerts > 0) AmberTextDark else Color.White
                            )
                        }
                    }
                }
            }
        }

        // 2x2 Summary KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnalyticsStatCard(
                        labelPrimary = tr("الطلبات", "Commandes"),
                        labelSecondary = tr("Commandes", "الطلبات"),
                        value = summary.totalOrdersCount.toString(),
                        accent = palette.mid,
                        softBg = palette.soft,
                        icon = Icons.Filled.ReceiptLong,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("analytics_kpi_orders")
                    )
                    AnalyticsStatCard(
                        labelPrimary = tr("المبيعات المسلمة", "CA livré"),
                        labelSecondary = tr("CA livré", "المبيعات"),
                        value = FormatUtils.formatDh(summary.deliveredRevenueDh),
                        accent = palette.primary,
                        softBg = palette.soft,
                        icon = Icons.Filled.Payments,
                        isLtrValue = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("analytics_kpi_revenue")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnalyticsStatCard(
                        labelPrimary = tr("الزبناء", "Clients"),
                        labelSecondary = tr("Clients", "الزبناء"),
                        value = summary.totalCustomersCount.toString(),
                        accent = TextPrimary,
                        softBg = SurfaceMuted,
                        icon = Icons.Filled.Groups,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("analytics_kpi_clients")
                    )
                    AnalyticsStatCard(
                        labelPrimary = tr("المنتجات", "Produits"),
                        labelSecondary = tr("Produits", "المنتجات"),
                        value = summary.totalProducts.toString(),
                        accent = palette.mid,
                        softBg = palette.soft,
                        icon = Icons.Filled.Inventory2,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("analytics_kpi_products")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ValuationPill(
                        title = tr("قيمة المواد الأولية", "Valeur matières"),
                        valueDh = summary.rawMaterialsValueDh,
                        subtitle = tr(
                            "${FormatUtils.formatWhole(summary.rawMaterialsStockQty)} Kg متوفرة",
                            "${FormatUtils.formatWhole(summary.rawMaterialsStockQty)} Kg dispo"
                        ),
                        color = palette.primary,
                        modifier = Modifier.weight(1f)
                    )
                    ValuationPill(
                        title = tr("قيمة المنتجات الجاهزة", "Valeur produits"),
                        valueDh = summary.productsValueDh,
                        subtitle = tr(
                            "${FormatUtils.formatWhole(summary.productsStockQty)} وحدة متوفرة",
                            "${FormatUtils.formatWhole(summary.productsStockQty)} unités dispo"
                        ),
                        color = palette.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Low-Stock Raw Material Alerts Section
        item {
            SectionHeader(
                title = tr("تنبيهات المواد الأولية دون الحد الأدنى", "Matières sous le seuil minimum"),
                badge = "${lowRawAlerts.size}",
                badgeBg = if (lowRawAlerts.isNotEmpty()) Color(0xFFFEF3C7) else palette.soft,
                badgeTextColor = if (lowRawAlerts.isNotEmpty()) AmberTextDark else palette.mid
            )
        }

        if (lowRawAlerts.isEmpty()) {
            item {
                HealthyBannerCard(
                    title = tr("جميع المواد الأولية فوق الحد الأدنى", "Toutes les matières sont suffisantes"),
                    subtitle = tr("لا توجد حاجة عاجلة للتزويد حالياً.", "Aucun réapprovisionnement urgent.")
                )
            }
        } else {
            items(lowRawAlerts, key = { "low_raw_${it.id}" }) { mat ->
                val ratio = if (mat.minimumStock > 0) (mat.currentStock / mat.minimumStock).toFloat().coerceIn(0f, 1f) else 0f
                val deficit = (mat.minimumStock - mat.currentStock).coerceAtLeast(0.0)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = AmberSoftBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, AmberBorder, RoundedCornerShape(20.dp))
                        .testTag("analytics_low_raw_${mat.code}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFFEF3C7)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Warning,
                                        contentDescription = null,
                                        tint = AmberTextDark,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (lang == AppLang.FR) {
                                            "${mat.nameFr ?: mat.code} (${mat.nameAr})"
                                        } else {
                                            "${mat.nameAr} (${mat.nameFr ?: mat.code})"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = AmberTextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tr(
                                            "المتوفر: ${FormatUtils.formatQty(mat.currentStock)} / الحد الأدنى: ${FormatUtils.formatQty(mat.minimumStock)} ${mat.unit}",
                                            "Dispo : ${FormatUtils.formatQty(mat.currentStock)} / Min : ${FormatUtils.formatQty(mat.minimumStock)} ${mat.unit}"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberTextDark.copy(alpha = 0.85f)
                                    )
                                }
                            }

                            Button(
                                onClick = { onQuickRestockRaw(mat.id, (deficit + 50.0).coerceAtLeast(50.0)) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("restock_raw_${mat.code}")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("تزويد", "Ajouter"), style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        LinearProgressIndicator(
                            progress = { ratio },
                            color = if (ratio < 0.5f) AlertRed else AmberTextDark,
                            trackColor = Color(0xFFFDE68A),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }

        // Out-of-Stock Products Section
        item {
            SectionHeader(
                title = tr("منتجات بدون مخزون", "Produits sans stock"),
                badge = "${zeroProducts.size}",
                badgeBg = if (zeroProducts.isNotEmpty()) AlertRedSoft else palette.soft,
                badgeTextColor = if (zeroProducts.isNotEmpty()) AlertRed else palette.mid
            )
        }

        if (zeroProducts.isEmpty()) {
            item {
                HealthyBannerCard(
                    title = tr("لا توجد منتجات نافدة (0 بدون مخزون)", "Aucun produit en rupture (0)"),
                    subtitle = tr(
                        "جميع المنتجات الجاهزة (${summary.totalProducts}) تحتوي على رصيد متاح.",
                        "Tous les produits (${summary.totalProducts}) sont en stock."
                    )
                )
            }
        } else {
            items(zeroProducts, key = { "zero_prod_${it.id}" }) { prod ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = AlertRedSoft,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AlertRed.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                        .testTag("analytics_out_of_stock_${prod.sku}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${if (lang == AppLang.FR) prod.nameFr else prod.nameAr} (0)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = AlertRed
                            )
                            Text(
                                text = if (lang == AppLang.FR) prod.nameAr else prod.nameFr,
                                style = MaterialTheme.typography.labelSmall,
                                color = AlertRed.copy(alpha = 0.8f)
                            )
                        }
                        Button(
                            onClick = { onQuickRestockProduct(prod.id, 100.0) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("+100 ${prod.saleUnit}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Stock Levels Chart Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = SurfaceWhite,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, palette.border.copy(alpha = 0.75f), RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = tr("مستويات المخزون الحالية", "Niveaux de stock actuels"),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.primary
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.bg)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StockFilterChip(
                            label = tr("المواد الأولية", "Matières"),
                            selected = stockTab == StockChartTab.RAW_MATERIALS,
                            onClick = { stockTab = StockChartTab.RAW_MATERIALS },
                            modifier = Modifier.weight(1f),
                            testTag = "analytics_stock_tab_raw"
                        )
                        StockFilterChip(
                            label = tr("المنتجات", "Produits"),
                            selected = stockTab == StockChartTab.PRODUCTS,
                            onClick = { stockTab = StockChartTab.PRODUCTS },
                            modifier = Modifier.weight(1f),
                            testTag = "analytics_stock_tab_products"
                        )
                        StockFilterChip(
                            label = tr("حسب الفئة", "Catégories"),
                            selected = stockTab == StockChartTab.CATEGORIES,
                            onClick = { stockTab = StockChartTab.CATEGORIES },
                            modifier = Modifier.weight(1f),
                            testTag = "analytics_stock_tab_categories"
                        )
                    }

                    when (stockTab) {
                        StockChartTab.RAW_MATERIALS -> {
                            val maxQty = (uiState.rawMaterials.maxOfOrNull {
                                maxOf(it.currentStock, it.minimumStock)
                            } ?: 1.0).coerceAtLeast(1.0)

                            uiState.rawMaterials.forEach { mat ->
                                val isLow = mat.currentStock <= mat.minimumStock
                                RawMaterialLevelBar(
                                    material = mat,
                                    maxStock = maxQty,
                                    isLow = isLow
                                )
                            }
                        }

                        StockChartTab.PRODUCTS -> {
                            val maxQty = (uiState.products.maxOfOrNull { it.currentStock } ?: 1.0).coerceAtLeast(1.0)
                            uiState.products.forEach { prod ->
                                ProductLevelBar(product = prod, maxStock = maxQty)
                            }
                        }

                        StockChartTab.CATEGORIES -> {
                            val maxQty = (analytics.stockByCategory.maxOfOrNull { it.totalStock } ?: 1.0).coerceAtLeast(1.0)
                            if (analytics.stockByCategory.isEmpty()) {
                                Text(tr("لا توجد فئات مسجلة.", "Aucune catégorie."), color = TextSecondary)
                            } else {
                                analytics.stockByCategory.forEach { cat ->
                                    CategoryLevelBar(row = cat, maxStock = maxQty)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Sales Trends
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = SurfaceWhite,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, palette.border.copy(alpha = 0.75f), RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = tr("اتجاهات المبيعات الأخيرة", "Tendances des ventes récentes"),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.primary
                            )
                            Text(
                                text = tr("بيانات حقيقية من جدول الفواتير (SQLite)", "Données réelles des factures (SQLite)"),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = null,
                            tint = palette.mid
                        )
                    }

                    val dailyRows = analytics.recentSalesByDate.reversed()
                    if (dailyRows.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = tr(
                                    "لا توجد مبيعات مسجلة في قاعدة البيانات بعد. أصدر فاتورة من تبويب المبيعات لعرض الاتجاه.",
                                    "Aucune vente enregistrée. Émettez une facture depuis l'onglet Ventes."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        SalesTrendBarChart(rows = dailyRows)

                        dailyRows.reversed().forEach { row ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.bg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(palette.bright)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                text = row.saleDate,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = palette.primary
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = tr("(${row.invoiceCount} فاتورة)", "(${row.invoiceCount} factures)"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = FormatUtils.formatDh(row.totalDh),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                            color = palette.mid
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top Selling Products
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = SurfaceWhite,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, palette.border.copy(alpha = 0.75f), RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = tr("أكثر المنتجات مبيعاً", "Meilleures ventes"),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.primary
                    )

                    if (analytics.topSellingProducts.isEmpty()) {
                        Text(
                            text = tr(
                                "ستظهر المنتجات الأكثر مبيعاً هنا بعد إصدار الفواتير.",
                                "Les produits les plus vendus apparaîtront ici."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        val maxRevenue = (analytics.topSellingProducts.maxOfOrNull { it.totalDh } ?: 1.0).coerceAtLeast(1.0)
                        analytics.topSellingProducts.forEach { prod ->
                            val frac = (prod.totalDh / maxRevenue).toFloat().coerceIn(0.05f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        ProductThumbImage(
                                            sku = prod.sku,
                                            customImagePath = uiState.productImagePath(prod.productId),
                                            contentDescription = prod.nameAr,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .border(1.dp, palette.border, RoundedCornerShape(9.dp))
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = if (lang == AppLang.FR) prod.nameFr else prod.nameAr,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = palette.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = tr(
                                                    "${FormatUtils.formatQty(prod.totalQty)} وحدة مباعة",
                                                    "${FormatUtils.formatQty(prod.totalQty)} unités vendues"
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = FormatUtils.formatDh(prod.totalDh),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                            color = palette.mid
                                        )
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { frac },
                                    color = palette.bright,
                                    trackColor = palette.soft,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun AnalyticsStatCard(
    labelPrimary: String,
    labelSecondary: String,
    value: String,
    accent: Color,
    softBg: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    isLtrValue: Boolean = false
) {
    val palette = LocalBrandPalette.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SurfaceWhite,
        shadowElevation = 2.dp,
        modifier = modifier
            .border(1.dp, palette.border.copy(alpha = 0.75f), RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(softBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = labelSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            if (isLtrValue) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp
                        ),
                        color = palette.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = palette.primary
                )
            }
            Text(
                text = labelPrimary,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
private fun ValuationPill(
    title: String,
    valueDh: Double,
    subtitle: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceWhite,
        modifier = modifier.border(1.dp, palette.border, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "${FormatUtils.formatWhole(valueDh)} DH",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                    color = color
                )
            }
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = palette.mid)
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    badge: String,
    badgeBg: Color,
    badgeTextColor: Color
) {
    val palette = LocalBrandPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = palette.primary,
            modifier = Modifier.weight(1f)
        )
        Surface(shape = RoundedCornerShape(50), color = badgeBg) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                color = badgeTextColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun HealthyBannerCard(title: String, subtitle: String) {
    val palette = LocalBrandPalette.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.soft,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, palette.border, RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = palette.bright, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.labelLarge, color = palette.primary)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = palette.mid)
            }
        }
    }
}

@Composable
private fun StockFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    val palette = LocalBrandPalette.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) palette.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = if (selected) Color.White else TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun RawMaterialLevelBar(
    material: RawMaterialEntity,
    maxStock: Double,
    isLow: Boolean
) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current
    val stockRatio = (material.currentStock / maxStock).toFloat().coerceIn(0f, 1f)
    val minRatio = (material.minimumStock / maxStock).toFloat().coerceIn(0f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (lang == AppLang.FR) {
                    "${material.nameFr ?: material.code} (${material.nameAr})"
                } else {
                    "${material.nameAr} (${material.nameFr ?: material.code})"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (isLow) AmberTextDark else palette.primary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "${FormatUtils.formatQty(material.currentStock)} / min ${FormatUtils.formatQty(material.minimumStock)} ${material.unit}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isLow) AlertRed else palette.mid
                )
            }
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            ) {
                val h = size.height
                val w = size.width
                drawRoundRect(
                    color = Color(0xFFE5ECE6),
                    cornerRadius = CornerRadius(h / 2f, h / 2f),
                    size = Size(w, h)
                )
                drawRoundRect(
                    color = if (isLow) AmberTextDark else palette.bright,
                    cornerRadius = CornerRadius(h / 2f, h / 2f),
                    size = Size(w * stockRatio, h)
                )
                val markerX = (w * minRatio).coerceIn(2f, w - 2f)
                drawLine(
                    color = palette.primary,
                    start = Offset(markerX, -2f),
                    end = Offset(markerX, h + 2f),
                    strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                )
            }
        }
    }
}

@Composable
private fun ProductLevelBar(product: ProductEntity, maxStock: Double) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current
    val ratio = (product.currentStock / maxStock).toFloat().coerceIn(0f, 1f)
    val valueDh = product.currentStock * product.wholesalePriceDh
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (lang == AppLang.FR) product.nameFr else product.nameAr,
                style = MaterialTheme.typography.labelLarge,
                color = palette.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "${FormatUtils.formatWhole(product.currentStock)} • ${FormatUtils.formatWhole(valueDh)} DH",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.primary
                )
            }
        }
        LinearProgressIndicator(
            progress = { ratio },
            color = if (product.currentStock <= 0.0) AlertRed else palette.primary,
            trackColor = palette.soft,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun CategoryLevelBar(row: CategoryStockRow, maxStock: Double) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current
    val ratio = (row.totalStock / maxStock).toFloat().coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${if (lang == AppLang.FR) (row.nameFr ?: row.nameAr) else row.nameAr} (${row.productCount})",
                style = MaterialTheme.typography.labelLarge,
                color = palette.primary
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "${FormatUtils.formatWhole(row.totalStock)} • ${FormatUtils.formatWhole(row.stockValueDh)} DH",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.primary
                )
            }
        }
        LinearProgressIndicator(
            progress = { ratio },
            color = palette.mid,
            trackColor = palette.soft,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun SalesTrendBarChart(rows: List<DailySalesRow>) {
    val palette = LocalBrandPalette.current
    val maxVal = (rows.maxOfOrNull { it.totalDh } ?: 100.0).coerceAtLeast(100.0)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(128.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                val w = size.width
                val h = size.height
                drawLine(
                    color = Color(0xFFE5ECE6),
                    start = Offset(0f, h),
                    end = Offset(w, h),
                    strokeWidth = 2f
                )

                val count = rows.size
                val slotW = w / count.coerceAtLeast(1)
                val barW = (slotW * 0.45f).coerceAtMost(56f)
                val linePoints = mutableListOf<Offset>()

                rows.forEachIndexed { idx, row ->
                    val ratio = (row.totalDh / maxVal).coerceIn(0.08, 1.0).toFloat()
                    val barH = ratio * (h - 14f)
                    val cx = slotW * idx + slotW / 2f
                    val topY = h - barH

                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(palette.bright, palette.mid)),
                        topLeft = Offset(cx - barW / 2f, topY),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    linePoints.add(Offset(cx, topY))
                }

                if (linePoints.size >= 2) {
                    val path = Path().apply {
                        moveTo(linePoints.first().x, linePoints.first().y)
                        for (i in 1 until linePoints.size) {
                            lineTo(linePoints[i].x, linePoints[i].y)
                        }
                    }
                    drawPath(
                        path = path,
                        color = palette.primary,
                        style = Stroke(width = 4f, cap = StrokeCap.Round)
                    )
                    linePoints.forEach { pt ->
                        drawCircle(color = Color.White, radius = 8f, center = pt)
                        drawCircle(color = palette.primary, radius = 5f, center = pt)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                rows.forEach { row ->
                    Text(
                        text = row.saleDate.takeLast(5),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextSecondary
                    )
                }
            }
        }
    }
}
