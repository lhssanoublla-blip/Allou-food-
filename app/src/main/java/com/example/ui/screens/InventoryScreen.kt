package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.ProductEntity
import com.example.data.local.RawMaterialEntity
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

private sealed class InvEditTarget {
    data class Product(val item: ProductEntity) : InvEditTarget()
    data class Raw(val item: RawMaterialEntity) : InvEditTarget()
}

@Composable
fun InventoryScreen(
    uiState: AllouUiState,
    onProductMovement: (productId: Long, movementType: String, quantity: Double, reason: String) -> Unit,
    onRawMovement: (materialId: Long, delta: Double, movementType: String, reason: String) -> Unit,
    onAddRawMaterial: (nameAr: String, nameFr: String, code: String, unit: String, cost: Double, initStock: Double, minStock: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current

    var tabIndex by remember { mutableStateOf(0) } // 0 = Products, 1 = Raw, 2 = Movements History
    var searchQuery by remember { mutableStateOf("") }
    var editTarget by remember { mutableStateOf<InvEditTarget?>(null) }
    var showAddRawDialog by remember { mutableStateOf(false) }

    val products = remember(uiState.products, searchQuery) {
        uiState.products.filter {
            searchQuery.isBlank() ||
                it.nameFr.contains(searchQuery, ignoreCase = true) ||
                it.nameAr.contains(searchQuery, ignoreCase = true) ||
                it.sku.contains(searchQuery, ignoreCase = true)
        }
    }

    val rawMaterials = remember(uiState.rawMaterials, searchQuery) {
        uiState.rawMaterials.filter {
            searchQuery.isBlank() ||
                (it.nameFr?.contains(searchQuery, ignoreCase = true) == true) ||
                it.nameAr.contains(searchQuery, ignoreCase = true) ||
                it.code.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        Surface(color = SurfaceWhite, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CleanSegmentedTabs(
                    tabs = listOf(
                        tr("المنتجات (${uiState.products.size})", "Produits (${uiState.products.size})"),
                        tr("المواد (${uiState.rawMaterials.size})", "Matières (${uiState.rawMaterials.size})"),
                        tr("السجل (${uiState.stockMovements.size})", "Historique")
                    ),
                    selectedIndex = tabIndex,
                    onSelect = { tabIndex = it },
                    testTagPrefix = "inv_tab"
                )

                if (tabIndex < 2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(tr("بحث في المخزون...", "Rechercher dans le stock..."), style = MaterialTheme.typography.bodySmall) },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = TextSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SurfaceMuted,
                                unfocusedContainerColor = SurfaceMuted,
                                focusedBorderColor = palette.primary,
                                unfocusedBorderColor = BorderHairline
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        if (tabIndex == 1) {
                            IconButton(
                                onClick = { showAddRawDialog = true },
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(palette.primary)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = tr("مادة جديدة", "Ajouter matière"), tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = BorderHairline, thickness = 1.dp)

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (tabIndex) {
                0 -> {
                    items(products, key = { it.id }) { prod ->
                        val isLow = prod.currentStock <= prod.minimumStock
                        ErpCard(
                            borderColor = if (isLow) AmberBorder else BorderHairline,
                            backgroundColor = SurfaceWhite,
                            onClick = { editTarget = InvEditTarget.Product(prod) },
                            contentPadding = 12.dp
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
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (lang == AppLang.FR) prod.nameFr else prod.nameAr,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${prod.sku} • ${tr("الحد الأدنى", "Min")}: ${FormatUtils.formatQty(prod.minimumStock)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isLow) AmberTextDark else TextSecondary
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = "${FormatUtils.formatQty(prod.currentStock)} ${prod.saleUnit}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                                            color = if (prod.currentStock <= 0) AlertRed else if (isLow) AmberTextDark else palette.primary
                                        )
                                    }
                                    Text(tr("تعديل / جرد", "Ajuster"), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                            }
                        }
                    }
                }
                1 -> {
                    items(rawMaterials, key = { it.id }) { mat ->
                        val isLow = mat.currentStock <= mat.minimumStock
                        ErpCard(
                            borderColor = if (isLow) AmberBorder else BorderHairline,
                            onClick = { editTarget = InvEditTarget.Raw(mat) },
                            contentPadding = 12.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Image(
                                    painter = painterResource(id = FormatUtils.rawMaterialImageRes(mat.code)),
                                    contentDescription = mat.nameAr,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (lang == AppLang.FR) (mat.nameFr ?: mat.nameAr) else mat.nameAr,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${mat.code} • ${tr("الحد", "Min")}: ${FormatUtils.formatQty(mat.minimumStock)} ${mat.unit}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isLow) AmberTextDark else TextSecondary
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = "${FormatUtils.formatQty(mat.currentStock)} ${mat.unit}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                                            color = if (isLow) AmberTextDark else palette.primary
                                        )
                                    }
                                    Text(tr("تعديل", "Ajuster"), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                            }
                        }
                    }
                }
                2 -> {
                    if (uiState.stockMovements.isEmpty()) {
                        item {
                            ErpEmptyState(
                                icon = Icons.Outlined.History,
                                title = tr("لا توجد حركات مخزون بعد", "Aucun mouvement enregistré"),
                                subtitle = tr("كل عملية إدخال، إخراج، تحويل، جرد أو بيع ستُسجل هنا مع التاريخ والمستخدم والسبب.", "Chaque entrée, sortie, transfert ou vente est tracé ici.")
                            )
                        }
                    } else {
                        items(uiState.stockMovements, key = { it.id }) { mov ->
                            val itemName = if (mov.itemType == "product") {
                                uiState.productsMap[mov.productId]?.let { if (lang == AppLang.FR) it.nameFr else it.nameAr } ?: "#${mov.productId}"
                            } else {
                                uiState.rawMaterialsMap[mov.rawMaterialId]?.let { if (lang == AppLang.FR) (it.nameFr ?: it.nameAr) else it.nameAr } ?: "#${mov.rawMaterialId}"
                            }
                            val isOut = mov.movementType in listOf("out", "sale", "transfer")
                            val badgeColor = when (mov.movementType) {
                                "in", "production_in", "sale_cancel" -> palette.soft
                                "out", "sale" -> AlertRedSoft
                                "transfer" -> InfoBlueSoft
                                else -> AmberSoftBg
                            }
                            val textColor = when (mov.movementType) {
                                "in", "production_in", "sale_cancel" -> palette.primary
                                "out", "sale" -> AlertRed
                                "transfer" -> InfoBlue
                                else -> AmberTextDark
                            }
                            ErpCard(contentPadding = 12.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            ErpStatusBadge(
                                                text = mov.movementType.uppercase(Locale.US),
                                                containerColor = badgeColor,
                                                contentColor = textColor
                                            )
                                            Text(itemName, style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(
                                            text = "${mov.reason ?: mov.notes ?: "-"} • ${mov.userName ?: "Admin"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(mov.movementDate, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                text = "${if (isOut) "-" else "+"}${FormatUtils.formatQty(mov.quantity)} ${mov.unit}",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                                color = textColor
                                            )
                                        }
                                        if (mov.stockAfter != null) {
                                            Text(
                                                text = "${tr("بعد", "Solde")}: ${FormatUtils.formatQty(mov.stockAfter)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Complete Stock Movement Dialog (Entry / Exit / Transfer / Physical Count)
    editTarget?.let { target ->
        val (title, currentQty, unit) = when (target) {
            is InvEditTarget.Product -> Triple(if (lang == AppLang.FR) target.item.nameFr else target.item.nameAr, target.item.currentStock, target.item.saleUnit)
            is InvEditTarget.Raw -> Triple(if (lang == AppLang.FR) (target.item.nameFr ?: target.item.nameAr) else target.item.nameAr, target.item.currentStock, target.item.unit)
        }
        var moveType by remember { mutableStateOf("in") } // in | out | transfer | count
        var qtyInput by remember { mutableStateOf("") }
        var reasonInput by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { editTarget = null },
            containerColor = SurfaceWhite,
            shape = RoundedCornerShape(18.dp),
            title = {
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(tr("المتوفر حالياً: ${FormatUtils.formatQty(currentQty)} $unit", "Stock actuel : ${FormatUtils.formatQty(currentQty)} $unit"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(
                            "in" to tr("إدخال", "Entrée"),
                            "out" to tr("إخراج", "Sortie"),
                            "transfer" to tr("تحويل", "Transf."),
                            "count" to tr("جرد", "Invent.")
                        ).forEach { (k, lbl) ->
                            val sel = moveType == k
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) palette.soft else SurfaceMuted,
                                border = BorderStroke(1.dp, if (sel) palette.primary else BorderHairline),
                                modifier = Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).clickable { moveType = k }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(lbl, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (sel) palette.primary else TextSecondary, maxLines = 1)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = qtyInput,
                        onValueChange = { v -> qtyInput = FormatUtils.filterDecimalInput(v) },
                        label = {
                            Text(if (moveType == "count") tr("الكمية الفعلية الجديدة", "Nouveau stock compté") else tr("الكمية ($unit)", "Quantité ($unit)"))
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = reasonInput,
                        onValueChange = { reasonInput = it },
                        label = { Text(tr("السبب / الملاحظة", "Motif / Observation")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val qty = FormatUtils.parseDecimal(qtyInput) ?: return@Button
                        val reason = reasonInput.ifBlank { moveType }
                        when (target) {
                            is InvEditTarget.Product -> onProductMovement(target.item.id, moveType, qty, reason)
                            is InvEditTarget.Raw -> {
                                val delta = when (moveType) {
                                    "out", "transfer" -> -qty
                                    else -> qty
                                }
                                onRawMovement(target.item.id, delta, moveType, reason)
                            }
                        }
                        editTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                ) { Text(tr("حفظ الحركة", "Enregistrer")) }
            },
            dismissButton = {
                TextButton(onClick = { editTarget = null }) { Text(tr("إلغاء", "Annuler")) }
            }
        )
    }

    // Add Raw Material Dialog
    if (showAddRawDialog) {
        var nameAr by remember { mutableStateOf("") }
        var nameFr by remember { mutableStateOf("") }
        var code by remember { mutableStateOf("") }
        var cost by remember { mutableStateOf("0") }
        var stock by remember { mutableStateOf("0") }
        var minStock by remember { mutableStateOf("10") }
        AlertDialog(
            onDismissRequest = { showAddRawDialog = false },
            containerColor = SurfaceWhite,
            title = { Text(tr("مادة أولية جديدة", "Nouvelle matière première")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = nameFr, onValueChange = { nameFr = it }, label = { Text("Nom (FR)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = nameAr, onValueChange = { nameAr = it }, label = { Text("الاسم (AR)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code (ex: RM-MIEL)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = cost, onValueChange = { cost = FormatUtils.filterDecimalInput(it) }, label = { Text("Coût DH") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = stock, onValueChange = { stock = FormatUtils.filterDecimalInput(it) }, label = { Text("Stock") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = minStock, onValueChange = { minStock = FormatUtils.filterDecimalInput(it) }, label = { Text("Min") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameFr.isNotBlank() || nameAr.isNotBlank()) {
                            onAddRawMaterial(
                                nameAr,
                                nameFr,
                                code,
                                "Kg",
                                FormatUtils.parseDecimal(cost) ?: 0.0,
                                FormatUtils.parseDecimal(stock) ?: 0.0,
                                FormatUtils.parseDecimal(minStock) ?: 10.0
                            )
                            showAddRawDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                ) { Text(tr("إضافة", "Ajouter")) }
            },
            dismissButton = { TextButton(onClick = { showAddRawDialog = false }) { Text(tr("إلغاء", "Annuler")) } }
        )
    }
}
