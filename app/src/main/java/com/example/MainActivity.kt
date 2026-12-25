package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.AllouUiState
import com.example.ui.AllouViewModel
import com.example.ui.AppTab
import com.example.ui.MoreSubScreen
import com.example.ui.components.AllouCleanTopBar
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.ui.util.AppLang
import com.example.ui.util.FormatUtils
import com.example.ui.util.tr

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must execute before setContent, ViewModels, or any Firebase AI call so
        // debug App Check intent extras are persisted synchronously.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            val viewModel: AllouViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            AllouFoodTheme(
                palette = uiState.themePalette,
                language = uiState.language
            ) {
                AllouFoodApp(viewModel = viewModel, uiState = uiState)
            }
        }
    }
}

private data class BottomNavEntry(
    val tab: AppTab,
    val labelAr: String,
    val labelFr: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun AllouFoodApp(
    viewModel: AllouViewModel,
    uiState: AllouUiState
) {
    val palette = LocalBrandPalette.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackMessage) {
        uiState.snackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackMessage()
        }
    }

    if (uiState.showSplash) {
        SplashScreen(onFinished = { viewModel.dismissSplash() })
        return
    }

    BackHandler(enabled = uiState.moreSubScreen != MoreSubScreen.NONE || uiState.currentTab != AppTab.DASHBOARD) {
        if (uiState.moreSubScreen != MoreSubScreen.NONE) viewModel.closeSubScreen()
        else viewModel.navigateTo(AppTab.DASHBOARD)
    }

    val navItems = remember {
        listOf(
            BottomNavEntry(AppTab.DASHBOARD, "الرئيسية", "Accueil", Icons.Filled.Home, Icons.Outlined.Home),
            BottomNavEntry(AppTab.SALES, "المبيعات", "Ventes", Icons.Filled.PointOfSale, Icons.Outlined.PointOfSale),
            BottomNavEntry(AppTab.INVENTORY, "المخزون", "Stock", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
            BottomNavEntry(AppTab.PRODUCTS, "المنتجات", "Produits", Icons.Filled.Category, Icons.Outlined.Category),
            BottomNavEntry(AppTab.MORE, "المزيد", "Plus", Icons.Filled.Menu, Icons.Outlined.Menu)
        )
    }

    val (topTitle, topSubtitle) = when {
        uiState.currentTab == AppTab.MORE && uiState.moreSubScreen != MoreSubScreen.NONE -> when (uiState.moreSubScreen) {
            MoreSubScreen.AI_ASSISTANT -> tr("المساعد الذكي (Gemini)", "Assistant IA (Gemini)") to tr("تحليل مباشر من أرقامك الحقيقية", "Analyse en direct de vos données")
            MoreSubScreen.INVOICES -> tr("إدارة الفواتير", "Factures") to tr("طباعة 80mm / A4 وسجل الفواتير", "80mm / A4 & historique")
            MoreSubScreen.CUSTOMERS -> tr("الزبناء والديون", "Clients & Créances") to tr("كشف الحساب والدفعات", "Relevés & paiements")
            MoreSubScreen.EXPENSES -> tr("المصاريف والأرباح", "Dépenses & P&L") to tr("حساب صافي الربح الحقيقي", "Bénéfice net réel")
            MoreSubScreen.REPORTS -> tr("التقارير والتصدير", "Rapports & Exports") to "PDF • Excel / CSV"
            MoreSubScreen.SETTINGS -> tr("الإعدادات المتقدمة", "Paramètres") to tr("النظام والنسخ الاحتياطي", "Système & sauvegarde")
            MoreSubScreen.PRODUCTION -> tr("الإنتاج", "Production") to tr("إدارة دفعات الإنتاج", "Lots de production")
            MoreSubScreen.ANALYTICS -> tr("تحليلات المخزون", "Analyses Stock") to tr("بيانات SQLite المباشرة", "Données SQLite en direct")
            MoreSubScreen.NONE -> tr("المزيد", "Plus") to null
        }
        uiState.currentTab == AppTab.DASHBOARD -> "ALLOU FOOD" to tr("لوحة التحكم الحقيقية", "Tableau de bord réel")
        uiState.currentTab == AppTab.SALES -> tr("نقطة البيع (POS)", "Point de vente (POS)") to tr("بيع بالجملة أو التقسيط", "Gros ou détail")
        uiState.currentTab == AppTab.INVENTORY -> tr("إدارة المخزون", "Gestion du stock") to tr("المنتجات، المواد والحركات", "Produits, matières & mouvements")
        uiState.currentTab == AppTab.PRODUCTS -> tr("كتالوج المنتجات", "Catalogue produits") to tr("${uiState.products.size} منتجات مسجلة", "${uiState.products.size} produits")
        else -> tr("المزيد", "Plus") to tr("الفواتير، الزبناء، التقارير والإعدادات", "Factures, clients, rapports & paramètres")
    }

    val isSubScreenOpen = uiState.currentTab == AppTab.MORE && uiState.moreSubScreen != MoreSubScreen.NONE

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = palette.bg,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = TextPrimary,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
            },
            topBar = {
                AllouCleanTopBar(
                    title = topTitle,
                    subtitle = topSubtitle,
                    showBack = isSubScreenOpen,
                    showLogo = uiState.currentTab == AppTab.DASHBOARD && !isSubScreenOpen,
                    alertCount = uiState.totalAlertsCount,
                    onBackClick = { viewModel.closeSubScreen() },
                    onToggleLanguage = {
                        val next = if (uiState.language == AppLang.AR) AppLang.FR else AppLang.AR
                        viewModel.setLanguage(next)
                    },
                    onNotificationClick = { viewModel.setNotificationsVisible(true) }
                )
            },
            bottomBar = {
                if (!useRail && !isSubScreenOpen) {
                    AllouCleanBottomNavigationBar(
                        items = navItems,
                        currentTab = uiState.currentTab,
                        onSelectTab = { viewModel.navigateTo(it) }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = SurfaceWhite,
                        contentColor = TextPrimary,
                        modifier = Modifier.width(80.dp)
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))
                        navItems.forEach { entry ->
                            val selected = uiState.currentTab == entry.tab
                            val label = tr(entry.labelAr, entry.labelFr)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(entry.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) entry.selectedIcon else entry.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = palette.primary,
                                    selectedTextColor = palette.primary,
                                    indicatorColor = palette.soft,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                    VerticalDivider(color = BorderHairline, thickness = 1.dp)
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (uiState.isLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = palette.primary)
                        }
                    } else if (isSubScreenOpen) {
                        when (uiState.moreSubScreen) {
                            MoreSubScreen.AI_ASSISTANT -> AiAssistantScreen(
                                uiState = uiState,
                                onShowMessage = { viewModel.showMessage(it) }
                            )
                            MoreSubScreen.INVOICES -> InvoicesScreen(
                                uiState = uiState,
                                onOpenReceipt = { viewModel.openReceiptPreview(it) },
                                onCancelInvoice = { id, reason -> viewModel.cancelInvoice(id, reason) },
                                onDeleteInvoice = { id -> viewModel.deleteInvoice(id) },
                                onRecordPayment = { id, amt, method, ref, notes ->
                                    viewModel.recordPayment(id, amt, method, ref, notes)
                                }
                            )
                            MoreSubScreen.CUSTOMERS -> CustomersScreen(
                                uiState = uiState,
                                onAddCustomer = { name, city, phone, addr, type, notes ->
                                    viewModel.addCustomer(name, city, phone, addr, type, notes)
                                },
                                onUpdateCustomer = { viewModel.updateCustomer(it) },
                                onDeleteCustomer = { viewModel.deleteCustomer(it) },
                                onOpenReceipt = { viewModel.openReceiptPreview(it) },
                                onRecordPayment = { id, amt, method, ref, notes ->
                                    viewModel.recordPayment(id, amt, method, ref, notes)
                                }
                            )
                            MoreSubScreen.EXPENSES -> ExpensesScreen(
                                uiState = uiState,
                                onAddExpense = { cat, amt, desc, date -> viewModel.addExpense(cat, amt, desc, date) },
                                onDeleteExpense = { viewModel.deleteExpense(it) }
                            )
                            MoreSubScreen.REPORTS -> ReportsScreen(
                                uiState = uiState,
                                onShowMessage = { viewModel.showMessage(it) }
                            )
                            MoreSubScreen.SETTINGS -> SettingsScreen(
                                uiState = uiState,
                                onUpdateSetting = { k, v, t -> viewModel.updateSetting(k, v, t) },
                                onSelectLanguage = { viewModel.setLanguage(it) },
                                onSelectThemePalette = { viewModel.setThemePalette(it) },
                                onAddCategory = { ar, fr -> viewModel.addCategory(ar, fr) },
                                onDeleteCategory = { viewModel.deleteCategory(it) },
                                onAddUser = { full, user, pass, role, phone ->
                                    viewModel.addUser(full, user, pass, role, phone)
                                },
                                onUpdateUser = { user, newPass ->
                                    viewModel.updateUser(user, newPass)
                                },
                                onDeleteUser = { viewModel.deleteUser(it) },
                                onCreateBackup = { cb -> viewModel.createBackup(cb) },
                                onVerifyBackupUri = { uri, cb -> viewModel.verifyBackupFromUri(uri, cb) },
                                onRestoreBackupUri = { uri -> viewModel.restoreBackupFromUri(uri) },
                                onRestoreBackupJson = { json -> viewModel.restoreBackupFromJson(json) },
                                onCleanDemoData = { viewModel.cleanDemoRecordsOnly() },
                                onResetTransactions = { viewModel.resetAllTransactionsKeepingCatalog() },
                                onSyncNow = { viewModel.syncPendingData() },
                                onShowMessage = { viewModel.showMessage(it) }
                            )
                            MoreSubScreen.PRODUCTION -> ProductionScreen(
                                uiState = uiState,
                                onSaveBatch = { pid, qty, unit, matIds, notes ->
                                    viewModel.addProductionBatch(pid, qty, unit, matIds, notes)
                                },
                                onShowError = { viewModel.showMessage(it) }
                            )
                            MoreSubScreen.ANALYTICS -> InventoryAnalyticsScreen(
                                uiState = uiState,
                                onQuickRestockRaw = { matId, amount ->
                                    viewModel.adjustRawMaterialStock(matId, amount, "in", "Réapprovisionnement rapide")
                                },
                                onQuickRestockProduct = { prodId, amount ->
                                    viewModel.recordProductStockMovement(prodId, "in", amount, "Réapprovisionnement rapide")
                                }
                            )
                            MoreSubScreen.NONE -> Unit
                        }
                    } else {
                        AnimatedContent(
                            targetState = uiState.currentTab,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "tab_content"
                        ) { tab ->
                            when (tab) {
                                AppTab.DASHBOARD -> DashboardScreen(
                                    uiState = uiState,
                                    onNavigate = { viewModel.navigateTo(it) },
                                    onOpenSubScreen = { viewModel.openSubScreen(it) },
                                    onOpenInvoice = { viewModel.openReceiptPreview(it) }
                                )
                                AppTab.SALES -> SalesScreen(
                                    uiState = uiState,
                                    onSelectCustomer = { viewModel.selectCustomer(it) },
                                    onAddCustomer = { name, city, phone, addr, type ->
                                        viewModel.addCustomer(name, city, phone, addr, type, "")
                                    },
                                    onSetSaleMode = { viewModel.setSaleMode(it) },
                                    onUpdateCartQty = { pid, delta -> viewModel.updateCartQuantity(pid, delta) },
                                    onOverridePrice = { pid, price -> viewModel.setCartItemPriceOverride(pid, price) },
                                    onClearCart = { viewModel.clearCart() },
                                    onConfirmSale = { discount, extra, method, paid, notes ->
                                        viewModel.issueInvoice(discount, extra, method, paid, notes)
                                    }
                                )
                                AppTab.INVENTORY -> InventoryScreen(
                                    uiState = uiState,
                                    onProductMovement = { pid, type, qty, reason ->
                                        viewModel.recordProductStockMovement(pid, type, qty, reason)
                                    },
                                    onRawMovement = { mid, delta, type, reason ->
                                        viewModel.adjustRawMaterialStock(mid, delta, type, reason)
                                    },
                                    onAddRawMaterial = { ar, fr, code, unit, cost, stock, min ->
                                        viewModel.addRawMaterial(ar, fr, code, unit, cost, stock, min)
                                    }
                                )
                                AppTab.PRODUCTS -> ProductsScreen(
                                    uiState = uiState,
                                    onAddProduct = { ar, fr, sku, barcode, cat, weight, unit, buy, wholesale, retail, stock, min ->
                                        viewModel.addProduct(ar, fr, sku, barcode, cat, weight, unit, buy, wholesale, retail, stock, min)
                                    },
                                    onUpdateProduct = { viewModel.updateProduct(it) },
                                    onDeleteProduct = { viewModel.deleteProduct(it) },
                                    onSaveProductImage = { pid, uri -> viewModel.saveCustomProductImage(pid, uri) },
                                    onResetProductImage = { pid -> viewModel.resetCustomProductImage(pid) }
                                )
                                AppTab.MORE -> MoreScreen(
                                    uiState = uiState,
                                    onOpenSubScreen = { viewModel.openSubScreen(it) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Notifications Modal (real low-stock products & raw materials)
    if (uiState.showNotifications) {
        AlertDialog(
            onDismissRequest = { viewModel.setNotificationsVisible(false) },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Notifications, contentDescription = null, tint = palette.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        tr("التنبيهات والإشعارات", "Alertes & Notifications"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = TextPrimary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.lowStockProducts.isEmpty() && uiState.lowStockMaterials.isEmpty()) {
                        Text(
                            tr("المخزون في حالة جيدة، لا توجد تنبيهات حالياً.", "Aucune alerte de stock actuellement."),
                            color = TextSecondary
                        )
                    } else {
                        uiState.lowStockProducts.forEach { prod ->
                            Surface(shape = RoundedCornerShape(12.dp), color = AlertRedSoft, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = AlertRed, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            tr("منتج منخفض: ${prod.nameAr}", "Produit bas : ${prod.nameFr}"),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = AlertRed
                                        )
                                        Text(
                                            "${FormatUtils.formatQty(prod.currentStock)} / min ${FormatUtils.formatQty(prod.minimumStock)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AlertRed
                                        )
                                    }
                                }
                            }
                        }
                        uiState.lowStockMaterials.forEach { mat ->
                            Surface(shape = RoundedCornerShape(12.dp), color = AmberSoftBg, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = AmberTextDark, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            tr("مادة منخفضة: ${mat.nameAr}", "Matière basse : ${mat.nameFr ?: mat.nameAr}"),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = AmberTextDark
                                        )
                                        Text(
                                            "${FormatUtils.formatQty(mat.currentStock)} / min ${FormatUtils.formatQty(mat.minimumStock)} ${mat.unit}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AmberTextDark
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.setNotificationsVisible(false) }) {
                    Text(tr("إغلاق", "Fermer"), color = palette.primary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Dual-format Invoice Preview & Print Dialog (Thermal 80mm / Standard A4)
    uiState.receiptPreview?.let { receipt ->
        ReceiptPreviewDialog(
            receipt = receipt,
            company = uiState.companyInfo,
            customer = uiState.customersMap[receipt.invoice.customerId],
            productsMap = uiState.allProductsMap,
            onDismiss = { viewModel.closeReceiptPreview() },
            onPrinted = { invId -> viewModel.recordInvoicePrinted(invId) },
            onShowMessage = { msg -> viewModel.showMessage(msg) }
        )
    }
}

@Composable
private fun AllouCleanBottomNavigationBar(
    items: List<BottomNavEntry>,
    currentTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val palette = LocalBrandPalette.current
    Surface(
        color = SurfaceWhite,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider(color = BorderHairline, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { entry ->
                    val selected = currentTab == entry.tab
                    val label = tr(entry.labelAr, entry.labelFr)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) palette.soft else Color.Transparent)
                            .clickable { onSelectTab(entry.tab) }
                            .padding(vertical = 6.dp, horizontal = 2.dp)
                            .testTag("nav_tab_${entry.tab.route}")
                    ) {
                        Icon(
                            imageVector = if (selected) entry.selectedIcon else entry.unselectedIcon,
                            contentDescription = label,
                            tint = if (selected) palette.primary else TextSecondary,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                            ),
                            color = if (selected) palette.primary else TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
