package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.AllouUiState
import com.example.ui.theme.*
import com.example.ui.util.AppLang
import com.example.ui.util.FormatUtils
import com.example.ui.util.LocalAppLang
import com.example.ui.util.ProductThumbImage
import com.example.ui.util.tr

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductionScreen(
    uiState: AllouUiState,
    onSaveBatch: (productId: Long, qty: Double, unit: String, materialIds: List<Long>, notes: String) -> Unit,
    onShowError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current

    var selectedProductId by remember(uiState.products) {
        mutableStateOf(uiState.products.firstOrNull()?.id ?: 1L)
    }
    var productMenuExpanded by remember { mutableStateOf(false) }
    var quantityText by remember { mutableStateOf("500") }
    var selectedUnit by remember { mutableStateOf("Kg") }
    var unitMenuExpanded by remember { mutableStateOf(false) }
    var notesText by remember { mutableStateOf("") }
    var selectedMaterialIds by remember(uiState.rawMaterials) {
        mutableStateOf(uiState.rawMaterials.take(2).map { it.id }.toSet())
    }

    val selectedProduct = uiState.productsMap[selectedProductId] ?: uiState.products.firstOrNull()
    val units = listOf("Kg", tr("علبة", "Boîte"), tr("كيس", "Sachet"))
    val invalidQtyError = tr("المرجو إدخال كمية صحيحة أكبر من صفر.", "Veuillez saisir une quantité valide > 0.")

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Production Form Card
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
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header pill
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.soft)
                            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.AddCircle,
                                contentDescription = null,
                                tint = palette.mid,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tr("إضافة عملية إنتاج", "Nouveau lot de production"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = palette.primary
                            )
                        }
                    }

                    // Product Dropdown
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr("المنتج", "Produit"),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Box {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.bg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 58.dp)
                                    .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                                    .clickable { productMenuExpanded = true }
                                    .testTag("production_product_selector")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (selectedProduct != null) {
                                            ProductThumbImage(
                                                sku = selectedProduct.sku,
                                                customImagePath = uiState.productImagePath(selectedProduct.id),
                                                contentDescription = selectedProduct.nameAr,
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .border(1.dp, palette.border, RoundedCornerShape(11.dp))
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = if (lang == AppLang.FR) selectedProduct.nameFr else selectedProduct.nameAr,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = palette.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (lang == AppLang.FR) selectedProduct.nameAr else selectedProduct.nameFr,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = palette.primary
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = productMenuExpanded,
                                onDismissRequest = { productMenuExpanded = false }
                            ) {
                                uiState.products.forEach { prod ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                ProductThumbImage(
                                                    sku = prod.sku,
                                                    customImagePath = uiState.productImagePath(prod.id),
                                                    contentDescription = prod.nameAr,
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column {
                                                    Text(
                                                        if (lang == AppLang.FR) prod.nameFr else prod.nameAr,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        if (lang == AppLang.FR) prod.nameAr else prod.nameFr,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = TextSecondary
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            selectedProductId = prod.id
                                            productMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Quantity & Unit Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(2f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = tr("الكمية المنتجة", "Quantité produite"),
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                            OutlinedTextField(
                                value = quantityText,
                                onValueChange = { value ->
                                    quantityText = FormatUtils.filterDecimalInput(value)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = palette.bg,
                                    unfocusedContainerColor = palette.bg,
                                    focusedBorderColor = palette.bright,
                                    unfocusedBorderColor = palette.border
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("production_quantity_input")
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = tr("الوحدة", "Unité"),
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = palette.bg,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp)
                                        .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                                        .clickable { unitMenuExpanded = true }
                                        .testTag("production_unit_selector")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = selectedUnit,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = palette.primary
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = palette.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = unitMenuExpanded,
                                    onDismissRequest = { unitMenuExpanded = false }
                                ) {
                                    units.forEach { u ->
                                        DropdownMenuItem(
                                            text = { Text(u, fontWeight = FontWeight.Bold) },
                                            onClick = {
                                                selectedUnit = u
                                                unitMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Raw Materials Chips
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr("المواد المستعملة", "Matières utilisées"),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            uiState.rawMaterials.forEach { mat ->
                                val selected = selectedMaterialIds.contains(mat.id)
                                val label = if (lang == AppLang.FR) (mat.nameFr ?: mat.nameAr) else mat.nameAr
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        selectedMaterialIds = if (selected) {
                                            selectedMaterialIds - mat.id
                                        } else {
                                            selectedMaterialIds + mat.id
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    leadingIcon = if (selected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = palette.primary,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = Color.White,
                                        containerColor = palette.bg,
                                        labelColor = palette.primary
                                    ),
                                    modifier = Modifier.testTag("material_chip_${mat.code}")
                                )
                            }
                        }
                    }

                    // Notes Input
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr("ملاحظات (اختياري)", "Notes (optionnel)"),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        OutlinedTextField(
                            value = notesText,
                            onValueChange = { notesText = it },
                            placeholder = {
                                Text(
                                    tr("أضف ملاحظة حول الجودة أو الدفعة...", "Ajouter une remarque qualité..."),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = palette.bg,
                                unfocusedContainerColor = palette.bg,
                                focusedBorderColor = palette.bright,
                                unfocusedBorderColor = palette.border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("production_notes_input")
                        )
                    }

                    // Save Batch Button
                    Button(
                        onClick = {
                            val qty = FormatUtils.parseDecimal(quantityText) ?: 0.0
                            if (qty <= 0.0 || selectedProduct == null) {
                                onShowError(invalidQtyError)
                            } else {
                                onSaveBatch(
                                    selectedProduct.id,
                                    qty,
                                    selectedUnit,
                                    selectedMaterialIds.toList(),
                                    notesText
                                )
                                notesText = ""
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Brush.horizontalGradient(listOf(palette.mid, palette.primary)))
                            .testTag("save_production_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr("حفظ العملية", "Enregistrer le lot"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Section Header: Recent Batches
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tr("آخر دفعات الإنتاج", "Derniers lots produits"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = palette.primary
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = palette.soft,
                    modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(50))
                ) {
                    Text(
                        text = "${uiState.productionBatches.size}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }

        items(uiState.productionBatches, key = { it.id }) { batch ->
            val prod = uiState.productsMap[batch.productId]
            val matNames = uiState.productionConsumptions
                .filter { it.batchId == batch.id }
                .mapNotNull { cons ->
                    val mat = uiState.rawMaterialsMap[cons.rawMaterialId]
                    if (lang == AppLang.FR) (mat?.nameFr ?: mat?.nameAr) else mat?.nameAr
                }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceWhite,
                shadowElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, palette.border.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = AmberSoftBg
                            ) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = batch.batchCode,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = AmberTextDark,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = batch.productionDate,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        Text(
                            text = if (lang == AppLang.FR) (prod?.nameFr ?: "Lot Muesli") else (prod?.nameAr ?: "دفعة مويسلي"),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = palette.primary
                        )

                        if (matNames.isNotEmpty()) {
                            Text(
                                text = matNames.joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.soft,
                        modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(14.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "+${FormatUtils.formatQty(batch.producedQuantity)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                                    color = palette.primary
                                )
                            }
                            Text(
                                text = batch.unit,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.mid
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(6.dp)) }
    }
}
