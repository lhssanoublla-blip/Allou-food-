package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.AllouUiState
import com.example.ui.components.CleanSegmentedTabs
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
fun SalesScreen(
    uiState: AllouUiState,
    onSelectCustomer: (Long?) -> Unit,
    onAddCustomer: (name: String, city: String, phone: String, address: String, type: String) -> Unit,
    onSetSaleMode: (String) -> Unit,
    onUpdateCartQty: (productId: Long, delta: Int) -> Unit,
    onOverridePrice: (productId: Long, price: Double?) -> Unit,
    onClearCart: () -> Unit,
    onConfirmSale: (discountDh: Double, extraDh: Double, paymentMethod: String, paidDh: Double?, notes: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var showCheckoutDialog by remember { mutableStateOf(false) }
    var showAddCustomerDialog by remember { mutableStateOf(false) }
    var priceEditProductId by remember { mutableStateOf<Long?>(null) }

    val filteredProducts = remember(uiState.products, searchQuery, selectedCategoryId) {
        uiState.products.filter { prod ->
            val matchCat = selectedCategoryId == null || prod.categoryId == selectedCategoryId
            val matchQuery = searchQuery.isBlank() ||
                prod.nameFr.contains(searchQuery, ignoreCase = true) ||
                prod.nameAr.contains(searchQuery, ignoreCase = true) ||
                prod.sku.contains(searchQuery, ignoreCase = true) ||
                (prod.barcode?.contains(searchQuery, ignoreCase = true) == true)
            matchCat && matchQuery
        }
    }

    val totalItemsInCart = remember(uiState.cartQuantities) { uiState.cartQuantities.values.sum() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Wholesale / Retail Switch + Search Bar on clean white header strip
        Surface(color = SurfaceWhite, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CleanSegmentedTabs(
                    tabs = listOf(
                        tr("بيع بالجملة", "Gros"),
                        tr("بيع بالتقسيط", "Détail")
                    ),
                    selectedIndex = if (uiState.saleMode == "wholesale") 0 else 1,
                    onSelect = { onSetSaleMode(if (it == 0) "wholesale" else "retail") },
                    testTagPrefix = "pos_sale_mode"
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(tr("ابحث بالاسم، SKU أو الباركود...", "Rechercher produit, SKU ou code-barres..."), style = MaterialTheme.typography.bodySmall)
                    },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = TextSecondary) },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = tr("مسح", "Effacer"), modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceMuted,
                        unfocusedContainerColor = SurfaceMuted,
                        focusedBorderColor = palette.primary,
                        unfocusedBorderColor = BorderHairline
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("pos_search_input")
                )

                // Category Chips
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCategoryId == null,
                        onClick = { selectedCategoryId = null },
                        label = { Text(tr("الكل", "Tous")) },
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.soft,
                            selectedLabelColor = palette.primary
                        )
                    )
                    uiState.categories.forEach { cat ->
                        val isSel = selectedCategoryId == cat.id
                        FilterChip(
                            selected = isSel,
                            onClick = { selectedCategoryId = if (isSel) null else cat.id },
                            label = { Text(if (lang == AppLang.FR) (cat.nameFr ?: cat.nameAr) else cat.nameAr) },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.soft,
                                selectedLabelColor = palette.primary
                            )
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = BorderHairline, thickness = 1.dp)

        // Product Grid/List
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (filteredProducts.isEmpty()) {
                item {
                    ErpEmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = tr("لا توجد منتجات مطابقة", "Aucun produit trouvé")
                    )
                }
            } else {
                items(filteredProducts, key = { it.id }) { prod ->
                    val qty = uiState.cartQuantities[prod.id] ?: 0
                    val defaultPrice = if (uiState.saleMode == "retail") prod.retailPriceDh else prod.wholesalePriceDh
                    val effectivePrice = uiState.cartPriceOverrides[prod.id] ?: defaultPrice
                    val outOfStock = prod.currentStock <= 0.0

                    ErpCard(
                        backgroundColor = if (qty > 0) palette.soft else SurfaceWhite,
                        borderColor = if (qty > 0) palette.primary else BorderHairline,
                        contentPadding = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProductThumbImage(
                                sku = prod.sku,
                                customImagePath = uiState.productImagePath(prod.id),
                                contentDescription = prod.nameFr,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (lang == AppLang.FR) prod.nameFr else prod.nameAr,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = FormatUtils.formatDh(effectivePrice),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                            color = palette.primary,
                                            modifier = Modifier.clickable { priceEditProductId = prod.id }
                                        )
                                    }
                                    ErpStatusBadge(
                                        text = if (outOfStock) tr("نفد", "0 stock") else "${FormatUtils.formatQty(prod.currentStock)} ${prod.saleUnit}",
                                        containerColor = if (outOfStock) AlertRedSoft else if (prod.currentStock <= prod.minimumStock) AmberSoftBg else SurfaceMuted,
                                        contentColor = if (outOfStock) AlertRed else if (prod.currentStock <= prod.minimumStock) AmberTextDark else TextSecondary
                                    )
                                }
                            }

                            // Stepper with guaranteed 48.dp touch targets
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SurfaceWhite)
                                    .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
                            ) {
                                IconButton(
                                    onClick = { onUpdateCartQty(prod.id, -1) },
                                    modifier = Modifier.testTag("pos_minus_${prod.sku}")
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = tr("نقص", "Moins"), tint = TextPrimary, modifier = Modifier.size(18.dp))
                                }
                                Text(
                                    text = qty.toString(),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                                    color = if (qty > 0) palette.primary else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                                IconButton(
                                    onClick = { onUpdateCartQty(prod.id, 1) },
                                    modifier = Modifier.testTag("pos_plus_${prod.sku}")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = tr("زيادة", "Plus"), tint = palette.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sleek Clean POS Bottom Checkout Bar (inspired by mobile POS reference screenshot)
        Surface(
            color = SurfaceWhite,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                HorizontalDivider(color = BorderHairline, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (totalItemsInCart > 0) {
                        IconButton(onClick = onClearCart) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = tr("إفراغ السلة", "Vider panier"), tint = TextSecondary)
                        }
                    }
                    Button(
                        onClick = { showCheckoutDialog = true },
                        enabled = totalItemsInCart > 0,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            disabledContainerColor = SurfaceHover,
                            disabledContentColor = TextMuted
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("pos_checkout_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = tr("تأكيد البيع ($totalItemsInCart)", "Valider ($totalItemsInCart articles)"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = FormatUtils.formatDh(uiState.cartSubtotalDh),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Price Override Dialog
    priceEditProductId?.let { pid ->
        val prod = uiState.productsMap[pid]
        if (prod != null) {
            val defaultPrice = if (uiState.saleMode == "retail") prod.retailPriceDh else prod.wholesalePriceDh
            var priceInput by remember(pid) { mutableStateOf((uiState.cartPriceOverrides[pid] ?: defaultPrice).toString()) }
            AlertDialog(
                onDismissRequest = { priceEditProductId = null },
                containerColor = SurfaceWhite,
                title = { Text(tr("تعديل السعر: ${prod.nameAr}", "Modifier prix : ${prod.nameFr}"), style = MaterialTheme.typography.titleSmall) },
                text = {
                    OutlinedTextField(
                        value = priceInput,
                        onValueChange = { v -> priceInput = FormatUtils.filterDecimalInput(v) },
                        label = { Text(tr("السعر الجديد (DH)", "Nouveau prix (DH)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onOverridePrice(pid, FormatUtils.parseDecimal(priceInput))
                            priceEditProductId = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                    ) { Text(tr("حفظ", "OK")) }
                },
                dismissButton = {
                    TextButton(onClick = { onOverridePrice(pid, null); priceEditProductId = null }) {
                        Text(tr("استعادة", "Défaut"))
                    }
                }
            )
        }
    }

    // Full Checkout Confirmation Dialog (Discount, Extra Fee, Customer, Payment Method, Partial Paid / Remaining)
    if (showCheckoutDialog) {
        var discountText by remember { mutableStateOf("0") }
        var extraText by remember { mutableStateOf("0") }
        var paymentMethod by remember { mutableStateOf("cash") } // cash | bank_transfer | credit
        var notesText by remember { mutableStateOf("") }
        var customerMenu by remember { mutableStateOf(false) }

        val subtotal = uiState.cartSubtotalDh
        val discount = (FormatUtils.parseDecimal(discountText) ?: 0.0).coerceIn(0.0, subtotal)
        val extra = (FormatUtils.parseDecimal(extraText) ?: 0.0).coerceAtLeast(0.0)
        val finalTotal = (subtotal - discount + extra).coerceAtLeast(0.0)

        var paidText by remember(finalTotal, paymentMethod) {
            mutableStateOf(if (paymentMethod == "credit") "0" else FormatUtils.formatInputDecimal(finalTotal))
        }
        val paidAmount = (FormatUtils.parseDecimal(paidText) ?: 0.0).coerceIn(0.0, finalTotal)
        val remaining = (finalTotal - paidAmount).coerceAtLeast(0.0)
        val selectedCustomer = uiState.selectedCustomerId?.let { uiState.customersMap[it] }

        Dialog(
            onDismissRequest = { showCheckoutDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp)
            ) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("إتمام الفاتورة", "Finaliser la vente"), style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        IconButton(onClick = { showCheckoutDialog = false }) {
                            Icon(Icons.Filled.Close, contentDescription = tr("إغلاق", "Fermer"))
                        }
                    }

                    // Customer Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SurfaceMuted,
                                border = BorderStroke(1.dp, BorderHairline),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { customerMenu = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = selectedCustomer?.name ?: tr("زبون مباشر (Comptoir)", "Client comptoir"),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                                }
                            }
                            DropdownMenu(expanded = customerMenu, onDismissRequest = { customerMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(tr("زبون مباشر", "Client comptoir")) },
                                    onClick = { onSelectCustomer(null); customerMenu = false }
                                )
                                uiState.customers.forEach { c ->
                                    DropdownMenuItem(
                                        text = { Text("${c.name} (${c.city ?: "-"})") },
                                        onClick = { onSelectCustomer(c.id); customerMenu = false }
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { showAddCustomerDialog = true },
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(palette.soft)
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = tr("زبون جديد", "Nouveau client"), tint = palette.primary)
                        }
                    }

                    // Discount & Extra Expense Row
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = discountText,
                            onValueChange = { v -> discountText = FormatUtils.filterDecimalInput(v) },
                            label = { Text(tr("الخصم (DH)", "Remise (DH)")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = extraText,
                            onValueChange = { v -> extraText = FormatUtils.filterDecimalInput(v) },
                            label = { Text(tr("مصاريف إضافية", "Frais suppl.")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Payment Method Chips
                    Text(tr("طريقة الدفع", "Mode de paiement"), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(
                            "cash" to tr("نقداً", "Espèces"),
                            "bank_transfer" to tr("تحويل بنكي", "Virement"),
                            "credit" to tr("آجل / دين", "Crédit")
                        ).forEach { (code, label) ->
                            val sel = paymentMethod == code
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) palette.soft else SurfaceMuted,
                                border = BorderStroke(1.dp, if (sel) palette.primary else BorderHairline),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { paymentMethod = code }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                    Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (sel) palette.primary else TextSecondary, maxLines = 1)
                                }
                            }
                        }
                    }

                    // Paid Amount input
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { v -> paidText = FormatUtils.filterDecimalInput(v) },
                        label = { Text(tr("المبلغ المدفوع (DH)", "Montant payé (DH)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text(tr("ملاحظات (اختياري)", "Notes (optionnel)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Cost Breakdown Summary
                    ErpCard(backgroundColor = SurfaceMuted, contentPadding = 12.dp) {
                        SummaryPair(tr("المجموع الفرعي", "Sous-total"), FormatUtils.formatDh(subtotal))
                        if (discount > 0) SummaryPair(tr("الخصم", "Remise"), "-${FormatUtils.formatDh(discount)}")
                        if (extra > 0) SummaryPair(tr("مصاريف إضافية", "Frais suppl."), "+${FormatUtils.formatDh(extra)}")
                        HorizontalDivider(color = BorderStrong, modifier = Modifier.padding(vertical = 4.dp))
                        SummaryPair(tr("المجموع النهائي", "TOTAL NET"), FormatUtils.formatDh(finalTotal), bold = true, valueColor = palette.primary)
                        SummaryPair(tr("الباقي (ذمة)", "Reste dû"), FormatUtils.formatDh(remaining), bold = remaining > 0.009, valueColor = if (remaining > 0.009) AlertRed else TextSecondary)
                        val estProfit = finalTotal - uiState.cartCostDh
                        val estMarginPct = if (finalTotal > 0.009) (estProfit / finalTotal) * 100.0 else 0.0
                        val estSign = if (estProfit > 0.005) "+" else ""
                        HorizontalDivider(color = BorderHairline, modifier = Modifier.padding(vertical = 4.dp))
                        SummaryPair(
                            label = tr("هامش الربح المتوقع (داخلي)", "Marge estimée (interne)"),
                            value = "$estSign${FormatUtils.formatDh(estProfit)} (${String.format(Locale.US, "%.1f%%", estMarginPct)})",
                            bold = true,
                            valueColor = if (estProfit >= 0.0) palette.primary else AlertRed
                        )
                    }

                    Button(
                        onClick = {
                            onConfirmSale(discount, extra, paymentMethod, paidAmount, notesText)
                            showCheckoutDialog = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("pos_confirm_sale_button")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("تأكيد وإصدار الفاتورة", "Confirmer & Générer la facture"), fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }

    // Quick Add Customer Dialog
    if (showAddCustomerDialog) {
        var name by remember { mutableStateOf("") }
        var city by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var addr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCustomerDialog = false },
            containerColor = SurfaceWhite,
            title = { Text(tr("زبون جديد", "Nouveau client"), color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr("اسم الزبون / المحل", "Nom")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(tr("الهاتف", "Téléphone")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text(tr("المدينة", "Ville")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = addr, onValueChange = { addr = it }, label = { Text(tr("العنوان", "Adresse")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onAddCustomer(name, city, phone, addr, "grossiste")
                            showAddCustomerDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                ) { Text(tr("حفظ", "Enregistrer")) }
            },
            dismissButton = {
                TextButton(onClick = { showAddCustomerDialog = false }) { Text(tr("إلغاء", "Annuler")) }
            }
        )
    }
}

@Composable
private fun SummaryPair(label: String, value: String, bold: Boolean = false, valueColor: Color = TextPrimary) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal), color = if (bold) TextPrimary else TextSecondary)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(value, style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (bold) FontWeight.Black else FontWeight.Bold, fontSize = if (bold) 15.sp else 12.sp), color = valueColor)
        }
    }
}
