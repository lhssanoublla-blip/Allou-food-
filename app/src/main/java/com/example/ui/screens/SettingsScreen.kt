package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.UserEntity
import com.example.ui.AllouUiState
import com.example.ui.components.AllouBrandLogo
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpStatusBadge
import com.example.ui.theme.*
import com.example.ui.util.*
import java.io.File

@Composable
fun SettingsScreen(
    uiState: AllouUiState,
    onUpdateSetting: (key: String, value: String, toast: String?) -> Unit,
    onSelectLanguage: (AppLang) -> Unit,
    onSelectThemePalette: (AppThemePalette) -> Unit,
    onAddCategory: (nameAr: String, nameFr: String) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onAddUser: (fullName: String, username: String, password: String, roleId: Long, phone: String) -> Unit,
    onUpdateUser: (UserEntity, String?) -> Unit,
    onDeleteUser: (Long) -> Unit,
    onCreateBackup: (onReady: (File) -> Unit) -> Unit,
    onVerifyBackupUri: (Uri, (com.example.data.BackupVerificationReport, String) -> Unit) -> Unit,
    onRestoreBackupUri: (Uri) -> Unit,
    onRestoreBackupJson: (String) -> Unit,
    onCleanDemoData: () -> Unit,
    onResetTransactions: () -> Unit,
    onSyncNow: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current

    var expandedSection by remember { mutableStateOf<String?>("company") }

    // Dialog states
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showAddUserDialog by remember { mutableStateOf(false) }
    var editingUser by remember { mutableStateOf<UserEntity?>(null) }
    var userToDelete by remember { mutableStateOf<UserEntity?>(null) }
    var showLogsDialog by remember { mutableStateOf(false) }
    var showCleanDemoConfirm by remember { mutableStateOf(false) }
    var showResetTxConfirm by remember { mutableStateOf(false) }
    var verificationResult by remember { mutableStateOf<Pair<com.example.data.BackupVerificationReport, String>?>(null) }

    val verifyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onVerifyBackupUri(uri) { report, rawJson ->
                verificationResult = report to rawJson
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) onRestoreBackupUri(uri)
    }

    val btGrantedMsg = tr("تم تفعيل صلاحية Bluetooth", "Permission Bluetooth accordée")
    val btDeniedMsg = tr("صلاحية Bluetooth مرفوضة", "Permission Bluetooth refusée")
    val btPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onShowMessage(if (granted) btGrantedMsg else btDeniedMsg)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .testTag("settings_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Company Settings
        item {
            SettingsAccordion(
                id = "company",
                expanded = expandedSection == "company",
                onToggle = { expandedSection = if (expandedSection == "company") null else "company" },
                icon = Icons.Outlined.Business,
                title = tr("1. إعدادات الشركة", "1. Paramètres de l'entreprise"),
                subtitle = uiState.companyInfo.name
            ) {
                var name by remember(uiState.settings["company_name"]) { mutableStateOf(uiState.companyInfo.name) }
                var address by remember(uiState.settings["company_address"]) { mutableStateOf(uiState.companyInfo.address) }
                var phone by remember(uiState.settings["company_phone"]) { mutableStateOf(uiState.companyInfo.phone) }
                var email by remember(uiState.settings["company_email"]) { mutableStateOf(uiState.companyInfo.email) }
                var ice by remember(uiState.settings["company_ice"]) { mutableStateOf(uiState.companyInfo.ice) }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr("اسم الشركة", "Nom de l'entreprise")) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(tr("العنوان", "Adresse")) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(tr("الهاتف", "Téléphone")) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
                        OutlinedTextField(value = ice, onValueChange = { ice = it }, label = { Text("ICE") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(tr("البريد الإلكتروني", "Email")) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
                    val companySavedMsg = tr("تم حفظ بيانات الشركة", "Infos entreprise enregistrées")
                    Button(
                        onClick = {
                            onUpdateSetting("company_name", name.trim(), null)
                            onUpdateSetting("company_address", address.trim(), null)
                            onUpdateSetting("company_phone", phone.trim(), null)
                            onUpdateSetting("company_email", email.trim(), null)
                            onUpdateSetting("company_ice", ice.trim(), companySavedMsg)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text(tr("حفظ بيانات الشركة", "Enregistrer")) }
                }
            }
        }

        // 2. Product Settings (Categories)
        item {
            SettingsAccordion(
                id = "product",
                expanded = expandedSection == "product",
                onToggle = { expandedSection = if (expandedSection == "product") null else "product" },
                icon = Icons.Outlined.Category,
                title = tr("2. إعدادات المنتجات والفئات", "2. Produits & Catégories"),
                subtitle = tr("${uiState.categories.size} فئات • ${uiState.products.size} منتجات", "${uiState.categories.size} catégories • ${uiState.products.size} produits")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.categories.forEach { cat ->
                        Row(
                            modifier = Modifier.fillMaxWidth().background(SurfaceMuted, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(if (lang == AppLang.FR) (cat.nameFr ?: cat.nameAr) else cat.nameAr, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                if (!cat.nameFr.isNullOrBlank()) Text(if (lang == AppLang.FR) cat.nameAr else cat.nameFr, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            IconButton(onClick = { onDeleteCategory(cat.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = tr("حذف", "Supprimer"), tint = AlertRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { showAddCategoryDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("إضافة فئة جديدة", "Ajouter une catégorie"))
                    }
                }
            }
        }

        // 3. Inventory Settings
        item {
            SettingsAccordion(
                id = "inventory",
                expanded = expandedSection == "inventory",
                onToggle = { expandedSection = if (expandedSection == "inventory") null else "inventory" },
                icon = Icons.Outlined.Inventory2,
                title = tr("3. إعدادات المخزون", "3. Paramètres du stock"),
                subtitle = if (uiState.allowNegativeStock) tr("البيع بالسالب مسموح", "Stock négatif autorisé") else tr("حماية ضد البيع فوق المخزون", "Protection anti-survente active")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(tr("السماح بالمخزون السالب", "Autoriser le stock négatif"), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                        Text(tr("منع البيع إذا كان المخزون غير كافٍ عند التعطيل", "Empêche de vendre plus que le stock dispo"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    val negEnabledMsg = tr("تم تفعيل المخزون السالب", "Stock négatif activé")
                    val negDisabledMsg = tr("تم تفعيل الحماية", "Protection activée")
                    Switch(
                        checked = uiState.allowNegativeStock,
                        onCheckedChange = { checked ->
                            onUpdateSetting(
                                "allow_negative_stock",
                                checked.toString(),
                                if (checked) negEnabledMsg else negDisabledMsg
                            )
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = palette.primary)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = tr(
                        "التنبيهات النشطة حالياً: ${uiState.lowStockProducts.size} منتج • ${uiState.lowStockMaterials.size} مادة أولية",
                        "Alertes actives : ${uiState.lowStockProducts.size} produits • ${uiState.lowStockMaterials.size} matières"
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (uiState.totalAlertsCount > 0) AmberTextDark else palette.primary
                )
            }
        }

        // 4. Invoice Settings
        item {
            SettingsAccordion(
                id = "invoice",
                expanded = expandedSection == "invoice",
                onToggle = { expandedSection = if (expandedSection == "invoice") null else "invoice" },
                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                title = tr("4. إعدادات الفواتير", "4. Paramètres des factures"),
                subtitle = "${uiState.invoicePrefix}0001 • DH"
            ) {
                var prefix by remember(uiState.settings["invoice_prefix"]) { mutableStateOf(uiState.invoicePrefix) }
                var footer by remember(uiState.settings["invoice_footer"]) { mutableStateOf(uiState.companyInfo.footer) }
                var vatText by remember(uiState.settings["tax_rate_percent"]) {
                    mutableStateOf(
                        if (uiState.companyInfo.taxRatePercent > 0.0) FormatUtils.formatQty(uiState.companyInfo.taxRatePercent) else "0"
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text(tr("بادئة رقم الفاتورة", "Préfixe de numérotation")) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = vatText,
                        onValueChange = { vatText = FormatUtils.filterDecimalInput(it) },
                        label = { Text(tr("نسبة الضريبة على القيمة المضافة TVA % (0 = غير مفعلة)", "TVA incluse % (0 = non applicable)")) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text(tr("رسالة أسفل الفاتورة", "Pied de page facture")) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
                    val invoiceSavedMsg = tr("تم حفظ إعدادات الفاتورة", "Paramètres facture enregistrés")
                    Button(
                        onClick = {
                            val cleanVat = (FormatUtils.parseDecimal(vatText) ?: 0.0).coerceIn(0.0, 100.0)
                            onUpdateSetting("invoice_prefix", prefix.trim().ifBlank { "INV-2026-" }, null)
                            onUpdateSetting("tax_rate_percent", if (cleanVat > 0.0) FormatUtils.formatQty(cleanVat) else "0", null)
                            onUpdateSetting("invoice_footer", footer.trim(), invoiceSavedMsg)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text(tr("حفظ", "Enregistrer")) }
                }
            }
        }

        // 5. Printer Settings (80mm Thermal + A4)
        item {
            SettingsAccordion(
                id = "printer",
                expanded = expandedSection == "printer",
                onToggle = { expandedSection = if (expandedSection == "printer") null else "printer" },
                icon = Icons.Outlined.Print,
                title = tr("5. إعدادات الطابعة", "5. Imprimantes (80mm & A4)"),
                subtitle = "${uiState.printerPaperWidthMm}mm • ${uiState.printerDeviceName}"
            ) {
                val devices = remember { BluetoothPrinterHelper.getPairedDevices(context) }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("عرض الورق الحراري:", "Largeur papier thermique :"), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(80, 58).forEach { w ->
                            FilterChip(
                                selected = uiState.printerPaperWidthMm == w,
                                onClick = { onUpdateSetting("printer_paper_width_mm", w.toString(), "${w}mm") },
                                label = { Text("${w} mm") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !BluetoothPrinterHelper.hasBluetoothPermission(context)) {
                        OutlinedButton(
                            onClick = { btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text(tr("تفعيل صلاحية Bluetooth", "Autoriser Bluetooth")) }
                    }
                    Text(
                        tr(
                            "الطابعات المقترنة: ${devices.size} • الطباعة قياس A4 متاحة مباشرة عبر Android PrintManager و PDF.",
                            "Imprimantes BT appairées : ${devices.size} • Format A4 disponible via PDF / PrintManager."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // 6. User Management
        item {
            SettingsAccordion(
                id = "users",
                expanded = expandedSection == "users",
                onToggle = { expandedSection = if (expandedSection == "users") null else "users" },
                icon = Icons.Outlined.ManageAccounts,
                title = tr("6. إدارة المستخدمين والصلاحيات", "6. Utilisateurs & Rôles"),
                subtitle = tr("${uiState.users.size} مستخدم • ${uiState.roles.size} أدوار", "${uiState.users.size} utilisateur(s) • ${uiState.roles.size} rôles")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val adminCount = remember(uiState.users) {
                        uiState.users.count { it.roleId == 1L && it.isActive == 1 }
                    }
                    uiState.users.forEach { user ->
                        val role = uiState.rolesMap[user.roleId]
                        val isLastAdmin = user.roleId == 1L && user.isActive == 1 && adminCount <= 1
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceMuted, RoundedCornerShape(10.dp))
                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        user.fullName,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary
                                    )
                                    if (user.roleId == 1L) {
                                        ErpStatusBadge(tr("مدير", "Admin"), palette.soft, palette.primary)
                                    }
                                }
                                Text(
                                    "@${user.username} • ${role?.nameAr ?: ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { editingUser = user },
                                    modifier = Modifier.testTag("edit_user_${user.username}")
                                ) {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = tr("تعديل المستخدم", "Modifier l'utilisateur"),
                                        tint = palette.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (!isLastAdmin) {
                                    IconButton(
                                        onClick = { userToDelete = user },
                                        modifier = Modifier.testTag("delete_user_${user.username}")
                                    ) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = tr("حذف", "Supprimer"),
                                            tint = AlertRed,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { showAddUserDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("إضافة مستخدم", "Ajouter un utilisateur"))
                    }
                }
            }
        }

        // 7. Language & Appearance
        item {
            SettingsAccordion(
                id = "language",
                expanded = expandedSection == "language",
                onToggle = { expandedSection = if (expandedSection == "language") null else "language" },
                icon = Icons.Outlined.Language,
                title = tr("7. اللغة والمظهر", "7. Langue & Apparence"),
                subtitle = "${lang.label} • ${tr(palette.labelAr, palette.labelFr)}"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLang.entries.forEach { option ->
                            val selected = lang == option
                            Button(
                                onClick = { onSelectLanguage(option) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selected) palette.primary else SurfaceMuted,
                                    contentColor = if (selected) Color.White else TextPrimary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_lang_${option.code}")
                            ) { Text(option.label) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemePalette.entries.forEach { option ->
                            val selected = palette == option
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(if (selected) 2.dp else 1.dp, if (selected) option.primary else BorderHairline, RoundedCornerShape(10.dp))
                                    .clickable { onSelectThemePalette(option) }
                                    .padding(vertical = 8.dp)
                            ) {
                                Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(option.primary))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    if (lang == AppLang.FR) option.labelFr.split(" ").first() else option.labelAr.split(" ").first(),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // 8. Backup & Recovery
        item {
            SettingsAccordion(
                id = "backup",
                expanded = expandedSection == "backup",
                onToggle = { expandedSection = if (expandedSection == "backup") null else "backup" },
                icon = Icons.Outlined.Backup,
                title = tr("8. النسخ الاحتياطي والاستعادة", "8. Sauvegarde & Restauration"),
                subtitle = tr("تصدير / استيراد JSON • العمل بدون إنترنت", "Export / Import JSON • Hors-ligne")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onCreateBackup { file ->
                                InvoicePdfExporter.shareFile(context, file, "application/json", "ALLOU FOOD Backup")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_export_backup")
                    ) {
                        Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("إنشاء ومشاركة نسخة احتياطية JSON", "Créer & partager sauvegarde JSON"))
                    }
                    OutlinedButton(
                        onClick = { verifyLauncher.launch(arrayOf("application/json", "*/*")) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_verify_backup")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("فحص والتحقق من ملف JSON", "Vérifier une sauvegarde JSON"))
                    }
                    OutlinedButton(
                        onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_restore_backup")
                    ) {
                        Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("استعادة كاملة من ملف JSON", "Restaurer intégralement (JSON)"))
                    }
                    OutlinedButton(
                        onClick = onSyncNow,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("مزامنة قائمة الانتظار (${uiState.pendingSyncItems.size})", "Synchroniser la file (${uiState.pendingSyncItems.size})"))
                    }
                }
            }
        }

        // 9. Security & Activity Logs
        item {
            SettingsAccordion(
                id = "security",
                expanded = expandedSection == "security",
                onToggle = { expandedSection = if (expandedSection == "security") null else "security" },
                icon = Icons.Outlined.Security,
                title = tr("9. الأمان وسجل النشاط", "9. Sécurité & Journal d'activité"),
                subtitle = tr("${uiState.activityLogs.size} عملية مسجلة", "${uiState.activityLogs.size} opération(s) tracée(s)")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(tr("تأكيد العمليات الحساسة (الحذف / التصفير)", "Confirmer les opérations sensibles"), style = MaterialTheme.typography.labelMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                        Switch(
                            checked = uiState.confirmSensitiveOps,
                            onCheckedChange = { onUpdateSetting("confirm_sensitive_ops", it.toString(), null) },
                            colors = SwitchDefaults.colors(checkedTrackColor = palette.primary)
                        )
                    }
                    OutlinedButton(
                        onClick = { showLogsDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("عرض سجل النشاط الكامل", "Voir le journal d'activité"))
                    }
                }
            }
        }

        // 10. App Info & Safe Database Cleanup
        item {
            SettingsAccordion(
                id = "cleanup",
                expanded = expandedSection == "cleanup",
                onToggle = { expandedSection = if (expandedSection == "cleanup") null else "cleanup" },
                icon = Icons.Outlined.DeleteSweep,
                title = tr("10. معلومات التطبيق وتنظيف البيانات", "10. À propos & Nettoyage sûr"),
                subtitle = "ALLOU FOOD ERP/POS v3.0"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AllouBrandLogo(height = 36.dp)
                        Column {
                            Text("ALLOU FOOD ERP & POS", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black), color = TextPrimary)
                            Text(tr("الإصدار 3.0 • قاعدة بيانات SQLite محلية آمنة", "Version 3.0 • SQLite local hors-ligne"), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    HorizontalDivider(color = BorderHairline)
                    Text(
                        tr(
                            "أدوات التنظيف الآمن تأخذ نسخة احتياطية JSON تلقائياً قبل أي حذف، ولا تمس المنتجات أو الإعدادات.",
                            "Le nettoyage crée automatiquement une sauvegarde JSON avant toute suppression et conserve vos produits et paramètres."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = { showCleanDemoConfirm = true },
                        enabled = uiState.demoInvoicesCount > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = AmberTextDark),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_clean_demo_button")
                    ) {
                        Text(
                            tr(
                                "حذف البيانات التجريبية فقط (${uiState.demoInvoicesCount})",
                                "Supprimer les données démo uniquement (${uiState.demoInvoicesCount})"
                            )
                        )
                    }
                    OutlinedButton(
                        onClick = { showResetTxConfirm = true },
                        border = BorderStroke(1.dp, AlertRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertRed),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_reset_tx_button")
                    ) {
                        Text(tr("تصفير جميع الفواتير والحركات (الاحتفاظ بالمنتجات)", "Réinitialiser les transactions (garder le catalogue)"))
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    // Add Category Dialog
    if (showAddCategoryDialog) {
        var ar by remember { mutableStateOf("") }
        var fr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCategoryDialog = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = { Text(tr("فئة جديدة", "Nouvelle catégorie"), color = palette.primary, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ar, onValueChange = { ar = it }, label = { Text(tr("الاسم بالعربية *", "Nom arabe *")) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = fr, onValueChange = { fr = it }, label = { Text(tr("الاسم بالفرنسية", "Nom français")) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (ar.isNotBlank()) {
                            onAddCategory(ar.trim(), fr.trim().ifBlank { ar.trim() })
                            showAddCategoryDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    shape = RoundedCornerShape(10.dp)
                ) { Text(tr("إضافة", "Ajouter")) }
            },
            dismissButton = { TextButton(onClick = { showAddCategoryDialog = false }) { Text(tr("إلغاء", "Annuler")) } }
        )
    }

    // Add User Dialog
    if (showAddUserDialog) {
        var fullName by remember { mutableStateOf("") }
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var selectedRoleId by remember { mutableStateOf(uiState.roles.firstOrNull()?.id ?: 1L) }

        AlertDialog(
            onDismissRequest = { showAddUserDialog = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = { Text(tr("إضافة مستخدم جديد", "Nouvel utilisateur"), color = palette.primary, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text(tr("الاسم الكامل *", "Nom complet *")) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text(tr("اسم المستخدم *", "Identifiant *")) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text(tr("كلمة المرور *", "Mot de passe *")) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(tr("الهاتف", "Téléphone")) }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.roles.forEach { role ->
                            FilterChip(
                                selected = selectedRoleId == role.id,
                                onClick = { selectedRoleId = role.id },
                                label = { Text(if (lang == AppLang.FR) role.code else role.nameAr, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (fullName.isNotBlank() && username.isNotBlank() && password.isNotBlank()) {
                            onAddUser(fullName.trim(), username.trim(), password, selectedRoleId, phone.trim())
                            showAddUserDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    shape = RoundedCornerShape(10.dp)
                ) { Text(tr("حفظ", "Enregistrer")) }
            },
            dismissButton = { TextButton(onClick = { showAddUserDialog = false }) { Text(tr("إلغاء", "Annuler")) } }
        )
    }

    // Edit User Dialog
    editingUser?.let { target ->
        var fullName by remember(target.id) { mutableStateOf(target.fullName) }
        var phone by remember(target.id) { mutableStateOf(target.phone.orEmpty()) }
        var newPassword by remember(target.id) { mutableStateOf("") }
        var selectedRoleId by remember(target.id) { mutableStateOf(target.roleId) }

        AlertDialog(
            onDismissRequest = { editingUser = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = {
                Text(
                    tr("تعديل المستخدم", "Modifier l'utilisateur"),
                    color = palette.primary,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "@${target.username}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text(tr("الاسم الكامل *", "Nom complet *")) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("edit_user_fullname_input")
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text(tr("الهاتف", "Téléphone")) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text(tr("كلمة مرور جديدة (اختياري)", "Nouveau mot de passe (optionnel)")) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.roles.forEach { role ->
                            FilterChip(
                                selected = selectedRoleId == role.id,
                                onClick = { selectedRoleId = role.id },
                                label = { Text(if (lang == AppLang.FR) role.code else role.nameAr, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (fullName.isNotBlank()) {
                            onUpdateUser(
                                target.copy(
                                    fullName = fullName.trim(),
                                    phone = phone.trim().ifBlank { null },
                                    roleId = selectedRoleId
                                ),
                                newPassword.ifBlank { null }
                            )
                            editingUser = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("edit_user_save_button")
                ) { Text(tr("حفظ التعديلات", "Enregistrer")) }
            },
            dismissButton = {
                TextButton(onClick = { editingUser = null }) { Text(tr("إلغاء", "Annuler")) }
            }
        )
    }

    // Delete User Confirmation Dialog
    userToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { userToDelete = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = {
                Text(
                    tr("حذف المستخدم؟", "Supprimer l'utilisateur ?"),
                    color = AlertRed,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    tr(
                        "هل أنت متأكد من حذف الحساب «${target.fullName}» (@${target.username})؟ لن تتأثر الفواتير أو بيانات العملاء.",
                        "Supprimer le compte « ${target.fullName} » (@${target.username}) ? Les factures et clients restent intacts."
                    ),
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteUser(target.id)
                        userToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("confirm_delete_user_button")
                ) { Text(tr("حذف", "Supprimer")) }
            },
            dismissButton = {
                TextButton(onClick = { userToDelete = null }) { Text(tr("إلغاء", "Annuler")) }
            }
        )
    }

    // Activity Logs Dialog
    if (showLogsDialog) {
        AlertDialog(
            onDismissRequest = { showLogsDialog = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = { Text(tr("سجل النشاط", "Journal d'activité"), color = palette.primary, fontWeight = FontWeight.ExtraBold) },
            text = {
                if (uiState.activityLogs.isEmpty()) {
                    Text(tr("لا توجد عمليات مسجلة بعد.", "Aucune activité enregistrée."), color = TextSecondary)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(uiState.activityLogs.size) { idx ->
                            val log = uiState.activityLogs[idx]
                            Surface(shape = RoundedCornerShape(10.dp), color = SurfaceMuted, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(log.action, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = palette.primary)
                                    Text(log.details, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                                    Text("${log.userName} • ${log.createdAt}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLogsDialog = false }) { Text(tr("إغلاق", "Fermer"), color = palette.primary, fontWeight = FontWeight.Bold) }
            }
        )
    }

    // Clean Demo Data Confirmation
    if (showCleanDemoConfirm) {
        AlertDialog(
            onDismissRequest = { showCleanDemoConfirm = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = { Text(tr("تنظيف الفواتير التجريبية؟", "Nettoyer les données démo ?"), color = AmberTextDark, fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    tr(
                        "سيتم إنشاء نسخة احتياطية JSON تلقائياً ثم حذف ${uiState.demoInvoicesCount} فاتورة تجريبية فقط دون المساس بسجلاتك الحقيقية.",
                        "Une sauvegarde JSON automatique sera créée, puis les ${uiState.demoInvoicesCount} facture(s) démo seront supprimées."
                    ),
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = { showCleanDemoConfirm = false; onCleanDemoData() },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberTextDark),
                    shape = RoundedCornerShape(10.dp)
                ) { Text(tr("تأكيد التنظيف", "Confirmer")) }
            },
            dismissButton = { TextButton(onClick = { showCleanDemoConfirm = false }) { Text(tr("إلغاء", "Annuler")) } }
        )
    }

    // Reset All Transactions Confirmation
    if (showResetTxConfirm) {
        AlertDialog(
            onDismissRequest = { showResetTxConfirm = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = { Text(tr("تصفير جميع الحركات؟", "Réinitialiser les transactions ?"), color = AlertRed, fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    tr(
                        "سيتم أخذ نسخة احتياطية JSON تلقائياً ثم حذف جميع الفواتير والمصاريف والدفعات. تبقى المنتجات والمواد والإعدادات محفوظة بالكامل.",
                        "Une sauvegarde JSON sera créée, puis les factures/dépenses/mouvements seront effacés. Vos produits et paramètres restent intacts."
                    ),
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = { showResetTxConfirm = false; onResetTransactions() },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                    shape = RoundedCornerShape(10.dp)
                ) { Text(tr("تأكيد التصفير", "Confirmer")) }
            },
            dismissButton = { TextButton(onClick = { showResetTxConfirm = false }) { Text(tr("إلغاء", "Annuler")) } }
        )
    }

    // Backup Verification Report Dialog
    verificationResult?.let { (report, rawJson) ->
        AlertDialog(
            onDismissRequest = { verificationResult = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = SurfaceWhite,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (report.isValid) Icons.Filled.Verified else Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = if (report.isValid) palette.primary else AlertRed
                    )
                    Text(
                        text = if (report.isValid) {
                            tr("ملف النسخة الاحتياطية سليم", "Sauvegarde JSON valide")
                        } else {
                            tr("ملف النسخة الاحتياطية غير صالح", "Sauvegarde JSON invalide")
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (report.isValid) palette.primary else AlertRed
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "v${report.backupVersion} • ${report.createdAt.ifBlank { "-" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    Surface(shape = RoundedCornerShape(10.dp), color = SurfaceMuted, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(report.summaryLine(), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                            Text(
                                tr(
                                    "المبيعات: ${FormatUtils.formatDh(report.totalSalesDh)} • المدفوع: ${FormatUtils.formatDh(report.totalPaidDh)} • المصاريف: ${FormatUtils.formatDh(report.totalExpensesDh)}",
                                    "Ventes : ${FormatUtils.formatDh(report.totalSalesDh)} • Payé : ${FormatUtils.formatDh(report.totalPaidDh)} • Charges : ${FormatUtils.formatDh(report.totalExpensesDh)}"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    if (report.warnings.isNotEmpty()) {
                        Text(
                            text = report.warnings.joinToString("\n• ", prefix = "• "),
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberTextDark
                        )
                    }
                    if (report.errors.isNotEmpty()) {
                        Text(
                            text = report.errors.joinToString("\n• ", prefix = "• "),
                            style = MaterialTheme.typography.labelSmall,
                            color = AlertRed
                        )
                    }
                }
            },
            confirmButton = {
                if (report.isValid) {
                    Button(
                        onClick = {
                            verificationResult = null
                            onRestoreBackupJson(rawJson)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text(tr("استعادة الآن", "Restaurer maintenant")) }
                } else {
                    TextButton(onClick = { verificationResult = null }) { Text(tr("إغلاق", "Fermer")) }
                }
            },
            dismissButton = {
                if (report.isValid) {
                    TextButton(onClick = { verificationResult = null }) { Text(tr("إغلاق", "Fermer")) }
                }
            }
        )
    }
}

@Composable
private fun SettingsAccordion(
    id: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    icon: ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    val palette = LocalBrandPalette.current
    ErpCard(contentPadding = 0.dp, modifier = Modifier.fillMaxWidth().testTag("settings_section_$id")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(palette.soft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = palette.primary, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = TextPrimary)
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = TextSecondary
            )
        }
        if (expanded) {
            HorizontalDivider(color = BorderHairline, thickness = 0.8.dp)
            Box(modifier = Modifier.padding(14.dp)) {
                content()
            }
        }
    }
}
