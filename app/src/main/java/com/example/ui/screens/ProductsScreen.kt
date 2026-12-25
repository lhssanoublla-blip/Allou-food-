package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.ProductEntity
import com.example.ui.AllouUiState
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.ErpStatusBadge
import com.example.ui.theme.*
import com.example.ui.util.AppLang
import com.example.ui.util.FormatUtils
import com.example.ui.util.LocalAppLang
import com.example.ui.util.ProductThumbImage
import com.example.ui.util.tr
import java.util.Locale

@Composable
fun ProductsScreen(
    uiState: AllouUiState,
    onAddProduct: (
        nameAr: String, nameFr: String, sku: String, barcode: String?,
        categoryId: Long?, netWeightG: Int, saleUnit: String,
        purchasePriceDh: Double, wholesalePriceDh: Double, retailPriceDh: Double,
        initialStock: Double, minimumStock: Double
    ) -> Unit,
    onUpdateProduct: (ProductEntity) -> Unit,
    onDeleteProduct: (Long) -> Unit,
    onSaveProductImage: (Long, Uri) -> Unit,
    onResetProductImage: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var lowStockOnly by remember { mutableStateOf(false) }
    var showFormDialog by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var pendingDeleteProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var imagePickProductId by remember { mutableStateOf<Long?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val pid = imagePickProductId
        if (uri != null && pid != null) {
            onSaveProductImage(pid, uri)
        }
        imagePickProductId = null
    }

    val categoryCounts = remember(uiState.products) {
        uiState.products.groupingBy { it.categoryId }.eachCount()
    }

    val filteredProducts = remember(uiState.products, searchQuery, selectedCategoryId, lowStockOnly) {
        uiState.products.filter { prod ->
            val matchCat = selectedCategoryId == null || prod.categoryId == selectedCategoryId
            val matchLow = !lowStockOnly || prod.currentStock <= prod.minimumStock
            val matchQ = searchQuery.isBlank() ||
                prod.nameFr.contains(searchQuery, ignoreCase = true) ||
                prod.nameAr.contains(searchQuery, ignoreCase = true) ||
                prod.sku.contains(searchQuery, ignoreCase = true) ||
                (prod.barcode?.contains(searchQuery, ignoreCase = true) == true)
            matchCat && matchLow && matchQ
        }
    }

    Scaffold(
        containerColor = palette.bg,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editingProduct = null; showFormDialog = true },
                containerColor = palette.primary,
                contentColor = Color.White,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(tr("منتج جديد", "Ajouter produit"), fontWeight = FontWeight.Bold) },
                modifier = Modifier.testTag("products_add_fab")
            )
        }
    ) { inner ->
        Column(modifier = modifier.fillMaxSize().padding(inner)) {
            // Search & Category filter strip
            Surface(color = SurfaceWhite, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(tr("بحث عن منتج، SKU أو باركود...", "Rechercher produit, SKU ou code-barres..."), style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = TextSecondary) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = tr("مسح", "Effacer"), tint = TextSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceMuted,
                            unfocusedContainerColor = SurfaceMuted,
                            focusedBorderColor = palette.primary,
                            unfocusedBorderColor = BorderHairline
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("products_search_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategoryId == null && !lowStockOnly,
                            onClick = { selectedCategoryId = null; lowStockOnly = false },
                            label = { Text(tr("الكل (${uiState.products.size})", "Tous (${uiState.products.size})")) },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.soft, selectedLabelColor = palette.primary)
                        )
                        FilterChip(
                            selected = lowStockOnly,
                            onClick = { lowStockOnly = !lowStockOnly },
                            label = { Text(tr("نقص المخزون (${uiState.lowStockProducts.size})", "Stock bas (${uiState.lowStockProducts.size})")) },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AmberSoftBg, selectedLabelColor = AmberTextDark)
                        )
                        uiState.categories.forEach { cat ->
                            val isSel = selectedCategoryId == cat.id
                            val catCount = categoryCounts[cat.id] ?: 0
                            val catLabel = if (lang == AppLang.FR) (cat.nameFr ?: cat.nameAr) else cat.nameAr
                            FilterChip(
                                selected = isSel,
                                onClick = { selectedCategoryId = if (isSel) null else cat.id },
                                label = { Text("$catLabel ($catCount)") },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.soft, selectedLabelColor = palette.primary)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = BorderHairline, thickness = 1.dp)

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filteredProducts.isEmpty()) {
                    item {
                        ErpEmptyState(
                            icon = Icons.Outlined.Inventory2,
                            title = tr("لا توجد منتجات", "Aucun produit"),
                            actionLabel = tr("إضافة منتج", "Ajouter un produit"),
                            onAction = { editingProduct = null; showFormDialog = true }
                        )
                    }
                } else {
                    items(filteredProducts, key = { it.id }) { prod ->
                        val hasCost = prod.purchasePriceDh > 0.0
                        val marginDh = prod.wholesalePriceDh - prod.purchasePriceDh
                        val marginPct = if (hasCost && prod.wholesalePriceDh > 0.0) (marginDh / prod.wholesalePriceDh * 100.0) else 0.0
                        val isLoss = hasCost && marginDh < -0.005
                        val cat = uiState.categoriesMap[prod.categoryId]
                        val isLow = prod.currentStock <= prod.minimumStock

                        ErpCard(contentPadding = 12.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                ProductThumbImage(
                                    sku = prod.sku,
                                    customImagePath = uiState.productImagePath(prod.id),
                                    contentDescription = prod.nameFr,
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (lang == AppLang.FR) prod.nameFr else prod.nameAr,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${prod.sku} • ${prod.netWeightG}g • ${if (lang == AppLang.FR) (cat?.nameFr ?: "-") else (cat?.nameAr ?: "-")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ErpStatusBadge(
                                            text = "${tr("المتوفر", "Stock")}: ${FormatUtils.formatQty(prod.currentStock)} ${prod.saleUnit}",
                                            containerColor = if (isLow) AmberSoftBg else palette.soft,
                                            contentColor = if (isLow) AmberTextDark else palette.primary
                                        )
                                        ErpStatusBadge(
                                            text = when {
                                                !hasCost -> tr("بدون تكلفة", "Sans coût")
                                                else -> "${tr("هامش", "Marge")}: ${String.format(Locale.US, "%.0f%%", marginPct)}"
                                            },
                                            containerColor = when {
                                                !hasCost -> AmberSoftBg
                                                isLoss -> AlertRedSoft
                                                else -> SurfaceMuted
                                            },
                                            contentColor = when {
                                                !hasCost -> AmberTextDark
                                                isLoss -> AlertRed
                                                else -> TextPrimary
                                            }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = BorderHairline, thickness = 0.8.dp)
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PriceMiniCol(tr("شراء", "Achat"), prod.purchasePriceDh, TextSecondary)
                                PriceMiniCol(tr("جملة", "Gros"), prod.wholesalePriceDh, palette.primary)
                                PriceMiniCol(tr("تقسيط", "Détail"), prod.retailPriceDh, TextPrimary)
                                Row {
                                    IconButton(onClick = {
                                        imagePickProductId = prod.id
                                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }) {
                                        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = tr("تغيير الصورة", "Changer image"), tint = TextSecondary, modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { editingProduct = prod; showFormDialog = true }) {
                                        Icon(Icons.Outlined.Edit, contentDescription = tr("تعديل", "Modifier"), tint = palette.primary, modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { pendingDeleteProduct = prod }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = tr("حذف", "Supprimer"), tint = AlertRed, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFormDialog) {
        ProductFormDialog(
            existing = editingProduct,
            categories = uiState.categories,
            hasCustomImage = editingProduct?.let { !uiState.productImagePath(it.id).isNullOrBlank() } == true,
            onDismiss = { showFormDialog = false },
            onResetImage = { editingProduct?.let { onResetProductImage(it.id) } },
            onSave = { nameAr, nameFr, sku, barcode, catId, weightG, unit, purchase, wholesale, retail, stock, minStock ->
                val ex = editingProduct
                if (ex == null) {
                    onAddProduct(nameAr, nameFr, sku, barcode, catId, weightG, unit, purchase, wholesale, retail, stock, minStock)
                } else {
                    onUpdateProduct(
                        ex.copy(
                            nameAr = nameAr.ifBlank { ex.nameAr },
                            nameFr = nameFr.ifBlank { ex.nameFr },
                            sku = sku.ifBlank { ex.sku },
                            barcode = barcode?.ifBlank { null },
                            categoryId = catId,
                            netWeightG = weightG,
                            saleUnit = unit,
                            purchasePriceDh = purchase,
                            wholesalePriceDh = wholesale,
                            retailPriceDh = retail,
                            minimumStock = minStock
                        )
                    )
                }
                showFormDialog = false
            }
        )
    }

    pendingDeleteProduct?.let { prod ->
        AlertDialog(
            onDismissRequest = { pendingDeleteProduct = null },
            containerColor = SurfaceWhite,
            title = { Text(tr("حذف المنتج؟", "Supprimer le produit ?")) },
            text = { Text(tr("هل أنت متأكد من أرشفة \"${prod.nameAr}\"؟", "Voulez-vous archiver \"${prod.nameFr}\" ?")) },
            confirmButton = {
                Button(
                    onClick = { onDeleteProduct(prod.id); pendingDeleteProduct = null },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed)
                ) { Text(tr("حذف", "Supprimer")) }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteProduct = null }) { Text(tr("إلغاء", "Annuler")) } }
        )
    }
}

@Composable
private fun PriceMiniCol(label: String, value: Double, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = String.format(Locale.US, "%.2f DH", value),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = color
            )
        }
    }
}

@Composable
private fun ProductFormDialog(
    existing: ProductEntity?,
    categories: List<com.example.data.local.ProductCategoryEntity>,
    hasCustomImage: Boolean,
    onDismiss: () -> Unit,
    onResetImage: () -> Unit,
    onSave: (String, String, String, String?, Long?, Int, String, Double, Double, Double, Double, Double) -> Unit
) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current

    var nameFr by remember { mutableStateOf(existing?.nameFr ?: "") }
    var nameAr by remember { mutableStateOf(existing?.nameAr ?: "") }
    var sku by remember { mutableStateOf(existing?.sku ?: "") }
    var barcode by remember { mutableStateOf(existing?.barcode ?: "") }
    var catId by remember { mutableStateOf(existing?.categoryId ?: categories.firstOrNull()?.id) }
    var weight by remember { mutableStateOf((existing?.netWeightG ?: 500).toString()) }
    var unit by remember { mutableStateOf(existing?.saleUnit ?: "علبة") }
    var purchase by remember { mutableStateOf((existing?.purchasePriceDh ?: 0.0).toString()) }
    var wholesale by remember { mutableStateOf((existing?.wholesalePriceDh ?: 0.0).toString()) }
    var retail by remember { mutableStateOf((existing?.retailPriceDh ?: 0.0).toString()) }
    var stock by remember { mutableStateOf((existing?.currentStock ?: 0.0).toString()) }
    var minStock by remember { mutableStateOf((existing?.minimumStock ?: 20.0).toString()) }
    var catExpanded by remember { mutableStateOf(false) }

    val pVal = FormatUtils.parseDecimal(purchase) ?: 0.0
    val wVal = FormatUtils.parseDecimal(wholesale) ?: 0.0
    val autoMargin = if (wVal > 0) ((wVal - pVal) / wVal * 100.0) else 0.0

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceWhite,
            border = BorderStroke(1.dp, BorderHairline),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (existing == null) tr("إضافة منتج جديد", "Nouveau produit") else tr("تعديل المنتج", "Modifier le produit"),
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )

                OutlinedTextField(value = nameFr, onValueChange = { nameFr = it }, label = { Text("Nom produit (FR)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = nameAr, onValueChange = { nameAr = it }, label = { Text("اسم المنتج (AR)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("SKU") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = barcode, onValueChange = { barcode = it }, label = { Text(tr("باركود", "Code-barres")) }, singleLine = true, modifier = Modifier.weight(1f))
                }

                // Category selector
                Box {
                    OutlinedTextField(
                        value = categories.firstOrNull { it.id == catId }?.let { if (lang == AppLang.FR) (it.nameFr ?: it.nameAr) else it.nameAr } ?: "-",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(tr("الفئة", "Catégorie")) },
                        trailingIcon = { IconButton(onClick = { catExpanded = true }) { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) } },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { catExpanded = true }
                    )
                    DropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        categories.forEach { c ->
                            DropdownMenuItem(
                                text = { Text(if (lang == AppLang.FR) (c.nameFr ?: c.nameAr) else c.nameAr) },
                                onClick = { catId = c.id; catExpanded = false }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = weight, onValueChange = { weight = it.filter { c -> c.isDigit() } }, label = { Text(tr("الوزن (g)", "Poids (g)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text(tr("الوحدة", "Unité")) }, singleLine = true, modifier = Modifier.weight(1f))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = purchase, onValueChange = { purchase = FormatUtils.filterDecimalInput(it) }, label = { Text(tr("سعر الشراء", "P. Achat")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = wholesale, onValueChange = { wholesale = FormatUtils.filterDecimalInput(it) }, label = { Text(tr("سعر الجملة", "P. Gros")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = retail, onValueChange = { retail = FormatUtils.filterDecimalInput(it) }, label = { Text(tr("سعر التقسيط", "P. Détail")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }

                val hasFormCost = pVal > 0.0
                val isFormLoss = hasFormCost && wVal < pVal
                ErpCard(
                    backgroundColor = when {
                        !hasFormCost -> AmberSoftBg
                        isFormLoss -> AlertRedSoft
                        else -> palette.soft
                    },
                    borderColor = when {
                        !hasFormCost -> AmberBorder
                        isFormLoss -> AlertRed.copy(alpha = 0.4f)
                        else -> palette.border
                    },
                    contentPadding = 10.dp
                ) {
                    Text(
                        text = if (!hasFormCost) {
                            tr(
                                "أدخل ثمن الشراء لحساب هامش الربح بدقة.",
                                "Renseignez le prix d'achat pour calculer la marge réelle."
                            )
                        } else {
                            tr(
                                "هامش الربح (الجملة): ${String.format(Locale.US, "%.2f DH (%.1f%%)", wVal - pVal, autoMargin)}",
                                "Marge bénéficiaire (Gros) : ${String.format(Locale.US, "%.2f DH (%.1f%%)", wVal - pVal, autoMargin)}"
                            )
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = when {
                            !hasFormCost -> AmberTextDark
                            isFormLoss -> AlertRed
                            else -> palette.primary
                        }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (existing == null) {
                        OutlinedTextField(value = stock, onValueChange = { stock = FormatUtils.filterDecimalInput(it) }, label = { Text(tr("المخزون الأولي", "Stock initial")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = minStock, onValueChange = { minStock = FormatUtils.filterDecimalInput(it) }, label = { Text(tr("الحد الأدنى للمخزون", "Stock minimum")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }

                if (hasCustomImage) {
                    TextButton(onClick = onResetImage) {
                        Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("استعادة الصورة الافتراضية", "Réinitialiser l'image"))
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(tr("إلغاء", "Annuler"))
                    }
                    Button(
                        onClick = {
                            if (nameFr.isNotBlank() || nameAr.isNotBlank()) {
                                onSave(
                                    nameAr, nameFr, sku, barcode, catId,
                                    weight.toIntOrNull() ?: 500,
                                    unit.ifBlank { "علبة" },
                                    pVal, wVal,
                                    FormatUtils.parseDecimal(retail) ?: 0.0,
                                    FormatUtils.parseDecimal(stock) ?: 0.0,
                                    FormatUtils.parseDecimal(minStock) ?: 10.0
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text(tr("حفظ المنتج", "Enregistrer")) }
                }
            }
        }
    }
}
