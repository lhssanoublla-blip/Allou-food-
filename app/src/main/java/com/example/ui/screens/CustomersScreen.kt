package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.CustomerEntity
import com.example.data.local.InvoiceEntity
import com.example.ui.AllouUiState
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.ErpKpiMetricCard
import com.example.ui.components.ErpStatusBadge
import com.example.ui.theme.*
import com.example.ui.util.FormatUtils
import com.example.ui.util.tr

@Composable
fun CustomersScreen(
    uiState: AllouUiState,
    onAddCustomer: (name: String, city: String, phone: String, address: String, type: String, notes: String) -> Unit,
    onUpdateCustomer: (CustomerEntity) -> Unit,
    onDeleteCustomer: (Long) -> Unit,
    onOpenReceipt: (InvoiceEntity) -> Unit,
    onRecordPayment: (invoiceId: Long, amountDh: Double, method: String, reference: String?, notes: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    var searchQuery by remember { mutableStateOf("") }
    var editingCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var statementCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<CustomerEntity?>(null) }

    val filtered = remember(uiState.customers, searchQuery) {
        uiState.customers.filter { c ->
            searchQuery.isBlank() ||
                c.name.contains(searchQuery, ignoreCase = true) ||
                (c.city?.contains(searchQuery, ignoreCase = true) == true) ||
                (c.phone?.contains(searchQuery, ignoreCase = true) == true)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .testTag("customers_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = SurfaceWhite, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ErpKpiMetricCard(
                            label = tr("إجمالي الزبناء", "Total clients"),
                            value = "${uiState.customers.size}",
                            isLtrValue = false,
                            modifier = Modifier.weight(1f)
                        )
                        ErpKpiMetricCard(
                            label = tr("الديون المستحقة", "Créances clients"),
                            value = FormatUtils.formatDh(uiState.totalReceivablesDh),
                            accentColor = if (uiState.totalReceivablesDh > 0.01) AlertRed else palette.primary,
                            highlighted = uiState.totalReceivablesDh <= 0.01,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                tr("ابحث باسم الزبون، المدينة أو الهاتف...", "Rechercher nom, ville ou tél..."),
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = TextSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceMuted,
                            unfocusedContainerColor = SurfaceMuted,
                            focusedBorderColor = palette.primary,
                            unfocusedBorderColor = BorderHairline
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("customers_search_input")
                    )
                }
            }
            HorizontalDivider(color = BorderHairline, thickness = 1.dp)

            if (filtered.isEmpty()) {
                ErpEmptyState(
                    icon = Icons.Outlined.Groups,
                    title = tr("لا يوجد زبناء مسجلون", "Aucun client enregistré"),
                    subtitle = tr("أضف أول زبون لتتبع المشتريات والديون والدفعات.", "Ajoutez un client pour suivre ses achats et créances."),
                    actionLabel = tr("إضافة زبون", "Ajouter un client"),
                    onAction = { showAddDialog = true }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { cust ->
                        val totalBuy = uiState.customerTotalPurchases(cust.id)
                        val balance = uiState.customerBalanceDue(cust.id)
                        val invCount = uiState.confirmedInvoices.count { it.customerId == cust.id }

                        ErpCard(
                            onClick = { statementCustomer = cust },
                            modifier = Modifier.fillMaxWidth().testTag("customer_card_${cust.id}")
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
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(palette.soft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = cust.name.take(1).uppercase(),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                            color = palette.primary
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = cust.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = listOfNotNull(cust.city, cust.phone).filter { it.isNotBlank() }.joinToString(" • ").ifBlank {
                                                if (cust.customerType == "detaillant") tr("تاجر تقسيط", "Détaillant") else tr("تاجر جملة", "Grossiste")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                ErpStatusBadge(
                                    text = if (cust.customerType == "detaillant") tr("تقسيط", "Détail") else tr("جملة", "Gros"),
                                    containerColor = SurfaceMuted,
                                    contentColor = TextSecondary
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = BorderHairline, thickness = 0.8.dp)
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(tr("إجمالي المشتريات ($invCount)", "Achats ($invCount)"), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            FormatUtils.formatDh(totalBuy),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                            color = TextPrimary
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(tr("الدين المتبقي", "Solde dû"), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            FormatUtils.formatDh(balance),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                            color = if (balance > 0.01) AlertRed else palette.primary
                                        )
                                    }
                                }
                                Row {
                                    IconButton(onClick = { editingCustomer = cust }) {
                                        Icon(Icons.Outlined.Edit, contentDescription = tr("تعديل", "Modifier"), tint = TextSecondary, modifier = Modifier.size(19.dp))
                                    }
                                    IconButton(onClick = { deleteTarget = cust }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = tr("حذف", "Supprimer"), tint = AlertRed, modifier = Modifier.size(19.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = palette.primary,
            contentColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_customer_fab")
        ) {
            Icon(Icons.Filled.PersonAdd, contentDescription = tr("إضافة زبون", "Ajouter client"))
        }
    }

    // Add / Edit Customer Dialog
    if (showAddDialog || editingCustomer != null) {
        val current = editingCustomer
        var name by remember(current) { mutableStateOf(current?.name.orEmpty()) }
        var phone by remember(current) { mutableStateOf(current?.phone.orEmpty()) }
        var city by remember(current) { mutableStateOf(current?.city.orEmpty()) }
        var address by remember(current) { mutableStateOf(current?.address.orEmpty()) }
        var type by remember(current) { mutableStateOf(current?.customerType ?: "grossiste") }
        var notes by remember(current) { mutableStateOf(current?.notes.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false; editingCustomer = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = {
                Text(
                    if (current == null) tr("إضافة زبون جديد", "Nouveau client") else tr("تعديل الزبون", "Modifier le client"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = palette.primary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(tr("اسم الزبون / المتجر *", "Nom / Magasin *")) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text(tr("رقم الهاتف", "Téléphone")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it },
                            label = { Text(tr("المدينة", "Ville")) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text(tr("العنوان", "Adresse")) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = type == "grossiste",
                            onClick = { type = "grossiste" },
                            label = { Text(tr("جملة", "Grossiste")) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = type == "detaillant",
                            onClick = { type = "detaillant" },
                            label = { Text(tr("تقسيط", "Détaillant")) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(tr("ملاحظات", "Notes")) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            if (current == null) {
                                onAddCustomer(name.trim(), city.trim(), phone.trim(), address.trim(), type, notes.trim())
                            } else {
                                onUpdateCustomer(
                                    current.copy(
                                        name = name.trim(),
                                        city = city.trim().ifBlank { null },
                                        phone = phone.trim().ifBlank { null },
                                        address = address.trim().ifBlank { null },
                                        customerType = type,
                                        notes = notes.trim().ifBlank { null }
                                    )
                                )
                            }
                            showAddDialog = false
                            editingCustomer = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    shape = RoundedCornerShape(12.dp)
                ) { Text(tr("حفظ", "Enregistrer")) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false; editingCustomer = null }) {
                    Text(tr("إلغاء", "Annuler"), color = TextSecondary)
                }
            }
        )
    }

    // Account Statement & Payment History Dialog
    statementCustomer?.let { cust ->
        val custInvoices = uiState.invoices.filter { it.customerId == cust.id && it.status == "confirmed" }
        val totalBuy = custInvoices.sumOf { it.totalDh }
        val totalPaid = custInvoices.sumOf { it.paidDh }
        val due = (totalBuy - totalPaid).coerceAtLeast(0.0)
        val firstUnpaid = custInvoices.firstOrNull { (it.totalDh - it.paidDh) > 0.01 }

        AlertDialog(
            onDismissRequest = { statementCustomer = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = {
                Column {
                    Text(cust.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = TextPrimary)
                    Text(tr("كشف حساب الزبون", "Relevé de compte client"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.soft,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(tr("المشتريات", "Achats"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(FormatUtils.formatDh(totalBuy), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black), color = TextPrimary)
                            }
                            Column {
                                Text(tr("المدفوع", "Payé"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(FormatUtils.formatDh(totalPaid), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black), color = palette.primary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(tr("الباقي", "Dû"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(FormatUtils.formatDh(due), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black), color = if (due > 0.01) AlertRed else palette.primary)
                            }
                        }
                    }

                    if (custInvoices.isEmpty()) {
                        Text(tr("لا توجد مشتريات مسجلة لهذا الزبون.", "Aucune facture pour ce client."), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 220.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(custInvoices, key = { it.id }) { inv ->
                                val rem = (inv.totalDh - inv.paidDh).coerceAtLeast(0.0)
                                ErpCard(
                                    backgroundColor = SurfaceMuted,
                                    contentPadding = 10.dp,
                                    onClick = { onOpenReceipt(inv) }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                Text(inv.invoiceNumber, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                                            }
                                            Text(inv.invoiceDate, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                Text(FormatUtils.formatDh(inv.totalDh), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black), color = palette.primary)
                                            }
                                            if (rem > 0.01) {
                                                Text(
                                                    tr("باقي ${FormatUtils.formatDh(rem)}", "Reste ${FormatUtils.formatDh(rem)}"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = AlertRed
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (firstUnpaid != null) {
                        val rem = (firstUnpaid.totalDh - firstUnpaid.paidDh).coerceAtLeast(0.0)
                        Button(
                            onClick = {
                                onRecordPayment(firstUnpaid.id, rem, "cash", null, "Règlement solde")
                                statementCustomer = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("تسديد الفاتورة ${firstUnpaid.invoiceNumber} (${FormatUtils.formatDh(rem)})", "Régler ${firstUnpaid.invoiceNumber}"))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { statementCustomer = null }) {
                    Text(tr("إغلاق", "Fermer"), color = palette.primary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Delete Customer Confirm
    deleteTarget?.let { cust ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = { Text(tr("حذف الزبون؟", "Supprimer le client ?"), color = AlertRed, fontWeight = FontWeight.ExtraBold) },
            text = { Text(tr("سيتم حذف ${cust.name} مع بقاء فواتيره السابقة محفوظة.", "${cust.name} sera supprimé (ses factures restent conservées)."), color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCustomer(cust.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                    shape = RoundedCornerShape(12.dp)
                ) { Text(tr("حذف", "Supprimer")) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(tr("إلغاء", "Annuler"), color = TextSecondary) }
            }
        )
    }
}
