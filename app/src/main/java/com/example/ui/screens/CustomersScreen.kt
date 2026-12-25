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
import com.example.ui.components.CleanSegmentedTabs
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.ErpKpiMetricCard
import com.example.ui.components.ErpStatusBadge
import com.example.ui.theme.*
import com.example.ui.util.FormatUtils
import com.example.ui.util.InvoicePdfExporter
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
    var statementCustomerId by remember { mutableStateOf<Long?>(null) }
    var paymentTargetInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }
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
                            onClick = { statementCustomerId = cust.id },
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

    // Account Statement, Purchase History & Payment History Dialog (stays live after partial payments!)
    val statementCustomer = statementCustomerId?.let { id -> uiState.customersMap[id] }
    if (statementCustomer != null) {
        val cust = statementCustomer
        var statementTab by remember(cust.id) { mutableIntStateOf(0) }
        val custInvoices = uiState.invoices.filter { it.customerId == cust.id && it.status == "confirmed" }
        val custInvoiceIds = remember(custInvoices) { custInvoices.map { it.id }.toSet() }
        val custInvoiceMap = remember(custInvoices) { custInvoices.associateBy { it.id } }
        val custPayments = remember(uiState.payments, custInvoiceIds) {
            uiState.payments.filter { custInvoiceIds.contains(it.invoiceId) }
        }
        val totalBuy = custInvoices.sumOf { it.totalDh }
        val totalPaid = custInvoices.sumOf { it.paidDh }
        val due = (totalBuy - totalPaid).coerceAtLeast(0.0)
        val firstUnpaid = custInvoices.firstOrNull { (it.totalDh - it.paidDh) > 0.01 }
        val contactLine = listOfNotNull(cust.address, cust.city, cust.phone)
            .filter { it.isNotBlank() }
            .joinToString(" • ")

        AlertDialog(
            onDismissRequest = { statementCustomerId = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            cust.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        ErpStatusBadge(
                            text = if (cust.customerType == "detaillant") tr("تقسيط", "Détail") else tr("جملة", "Gros"),
                            containerColor = palette.soft,
                            contentColor = palette.primary
                        )
                    }
                    if (contactLine.isNotBlank()) {
                        Text(contactLine, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    if (!cust.notes.isNullOrBlank()) {
                        Text(cust.notes, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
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
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(FormatUtils.formatDh(totalBuy), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black), color = TextPrimary)
                                }
                            }
                            Column {
                                Text(tr("المدفوع", "Payé"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(FormatUtils.formatDh(totalPaid), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black), color = palette.primary)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(tr("الدين المتبقي", "Solde dû"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(FormatUtils.formatDh(due), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black), color = if (due > 0.01) AlertRed else palette.primary)
                                }
                            }
                        }
                    }

                    CleanSegmentedTabs(
                        tabs = listOf(
                            tr("الفواتير (${custInvoices.size})", "Factures (${custInvoices.size})"),
                            tr("الدفعات (${custPayments.size})", "Paiements (${custPayments.size})")
                        ),
                        selectedIndex = statementTab,
                        onSelect = { statementTab = it },
                        testTagPrefix = "customer_statement_tab"
                    )

                    if (statementTab == 0) {
                        if (custInvoices.isEmpty()) {
                            Text(tr("لا توجد مشتريات مسجلة لهذا الزبون.", "Aucune facture pour ce client."), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        } else {
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 220.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(custInvoices, key = { it.id }) { inv ->
                                    val rem = (inv.totalDh - inv.paidDh).coerceAtLeast(0.0)
                                    val isPaid = rem <= 0.01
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
                                            Column(modifier = Modifier.weight(1f)) {
                                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                    Text(inv.invoiceNumber, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                                                }
                                                Text(inv.invoiceDate, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                    Text(FormatUtils.formatDh(inv.totalDh), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black), color = palette.primary)
                                                }
                                                if (!isPaid) {
                                                    Text(
                                                        tr("باقي ${FormatUtils.formatDh(rem)}", "Reste ${FormatUtils.formatDh(rem)}"),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = AlertRed
                                                    )
                                                } else {
                                                    Text(
                                                        tr("مدفوعة", "Payée"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.primary
                                                    )
                                                }
                                            }
                                        }
                                        if (!isPaid) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            OutlinedButton(
                                                onClick = { paymentTargetInvoice = inv },
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, palette.primary),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.primary),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("customer_pay_invoice_${inv.id}")
                                            ) {
                                                Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    tr("تسجيل دفعة جزئية أو كلية", "Enregistrer un paiement"),
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (custPayments.isEmpty()) {
                            Text(tr("لا توجد دفعات مسجلة بعد.", "Aucun paiement enregistré."), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        } else {
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 220.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(custPayments, key = { it.id }) { pay ->
                                    val invNum = custInvoiceMap[pay.invoiceId]?.invoiceNumber ?: "#${pay.invoiceId}"
                                    ErpCard(backgroundColor = SurfaceMuted, contentPadding = 10.dp) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                    Text(invNum, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                                                }
                                                Text(
                                                    "${pay.paymentDate} • ${InvoicePdfExporter.paymentMethodLabel(pay.paymentMethod)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary
                                                )
                                                if (!pay.notes.isNullOrBlank()) {
                                                    Text(pay.notes, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                Text(
                                                    "+${FormatUtils.formatDh(pay.amountDh)}",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                                    color = palette.primary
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
                            onClick = { paymentTargetInvoice = firstUnpaid },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("customer_register_payment_button")
                        ) {
                            Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                tr(
                                    "دفعة جديدة • ${firstUnpaid.invoiceNumber} (${FormatUtils.formatDh(rem)})",
                                    "Nouveau paiement • ${firstUnpaid.invoiceNumber}"
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { statementCustomerId = null }) {
                    Text(tr("إغلاق", "Fermer"), color = palette.primary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Partial or Full Payment Registration Dialog
    paymentTargetInvoice?.let { inv ->
        val remaining = (inv.totalDh - inv.paidDh).coerceAtLeast(0.0)
        var amountText by remember(inv.id) { mutableStateOf(FormatUtils.formatQty(remaining)) }
        var method by remember(inv.id) { mutableStateOf("cash") }
        var refText by remember(inv.id) { mutableStateOf("") }
        var notesText by remember(inv.id) { mutableStateOf("") }
        val parsedAmount = FormatUtils.parseDecimal(amountText) ?: 0.0
        val isValidAmount = parsedAmount > 0.009 && parsedAmount <= remaining + 0.01

        AlertDialog(
            onDismissRequest = { paymentTargetInvoice = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = {
                Column {
                    Text(tr("تسجيل دفعة للزبون", "Enregistrer un paiement"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = palette.primary)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text("${inv.invoiceNumber} • ${tr("الباقي:", "Reste :")} ${FormatUtils.formatDh(remaining)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = FormatUtils.filterDecimalInput(it) },
                        label = { Text(tr("المبلغ المؤدى (DH)", "Montant payé (DH)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        isError = amountText.isNotBlank() && !isValidAmount,
                        supportingText = {
                            if (amountText.isNotBlank() && !isValidAmount) {
                                Text(tr("أدخل مبلغاً بين 0.01 و ${FormatUtils.formatDh(remaining)}", "Entrez un montant <= ${FormatUtils.formatDh(remaining)}"))
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("customer_payment_amount_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("25%" to 0.25, "50%" to 0.5, "100%" to 1.0).forEach { (label, frac) ->
                            OutlinedButton(
                                onClick = { amountText = String.format(java.util.Locale.US, "%.2f", remaining * frac) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = method == "cash",
                            onClick = { method = "cash" },
                            label = { Text(tr("نقداً", "Espèces")) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = method == "bank_transfer",
                            onClick = { method = "bank_transfer" },
                            label = { Text(tr("تحويل بنكي", "Virement")) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = refText,
                        onValueChange = { refText = it },
                        label = { Text(tr("مرجع (اختياري)", "Référence (optionnel)")) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text(tr("ملاحظة", "Note")) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val defaultPartialNote = tr("دفعة جزئية", "Paiement partiel")
                Button(
                    enabled = isValidAmount,
                    onClick = {
                        val applied = parsedAmount.coerceAtMost(remaining)
                        onRecordPayment(
                            inv.id,
                            applied,
                            method,
                            refText.trim().ifBlank { null },
                            notesText.trim().ifBlank { defaultPartialNote }
                        )
                        paymentTargetInvoice = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("customer_payment_confirm_button")
                ) { Text(tr("تأكيد الدفعة", "Valider")) }
            },
            dismissButton = {
                TextButton(onClick = { paymentTargetInvoice = null }) {
                    Text(tr("إلغاء", "Annuler"), color = TextSecondary)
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
