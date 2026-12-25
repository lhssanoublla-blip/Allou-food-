package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.AllouUiState
import com.example.ui.MoreSubScreen
import com.example.ui.components.AllouBrandLogo
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpSectionHeader
import com.example.ui.components.ErpStatusBadge
import com.example.ui.theme.*
import com.example.ui.util.AppLang
import com.example.ui.util.FormatUtils
import com.example.ui.util.LocalAppLang
import com.example.ui.util.tr

@Composable
fun MoreScreen(
    uiState: AllouUiState,
    onOpenSubScreen: (MoreSubScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .testTag("more_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Minimal white company header card with untouched official ALLOU FOOD logo
        item {
            ErpCard(contentPadding = 16.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        AllouBrandLogo(height = 42.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = uiState.companyInfo.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                color = TextPrimary
                            )
                            Text(
                                text = tr("التوزيع والمبيعات • الإصدار 3.0", "Distribution & Ventes • v3.0"),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    ErpStatusBadge(
                        text = if (uiState.pendingSyncItems.isEmpty()) tr("محلي آمن", "Hors-ligne") else "${uiState.pendingSyncItems.size}",
                        containerColor = palette.soft,
                        contentColor = palette.primary
                    )
                }
            }
        }

        // Distribution & Sales Modules
        item { ErpSectionHeader(title = tr("التوزيع والمبيعات", "Distribution & Ventes")) }

        item {
            MoreHubRow(
                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                title = tr("الفواتير ووصل التسليم", "Factures & Bons de livraison"),
                subtitle = tr("${uiState.invoices.size} مستند • طباعة 80mm و A4", "${uiState.invoices.size} document(s) • 80mm & A4"),
                badgeText = if (uiState.demoInvoicesCount > 0) tr("${uiState.demoInvoicesCount} تجريبية", "${uiState.demoInvoicesCount} démo") else null,
                badgeColor = AmberSoftBg,
                badgeTextColor = AmberTextDark,
                onClick = { onOpenSubScreen(MoreSubScreen.INVOICES) },
                testTag = "more_invoices_button"
            )
        }

        item {
            MoreHubRow(
                icon = Icons.Outlined.Groups,
                title = tr("الزبناء والديون والدفعات", "Clients, Créances & Paiements"),
                subtitle = tr(
                    "${uiState.customers.size} زبون • المستحق: ${FormatUtils.formatDh(uiState.totalReceivablesDh)}",
                    "${uiState.customers.size} client(s) • Dû : ${FormatUtils.formatDh(uiState.totalReceivablesDh)}"
                ),
                onClick = { onOpenSubScreen(MoreSubScreen.CUSTOMERS) },
                testTag = "more_customers_button"
            )
        }

        item {
            MoreHubRow(
                icon = Icons.Outlined.AccountBalanceWallet,
                title = tr("المصاريف والأرباح (P&L)", "Dépenses & Bénéfices"),
                subtitle = tr(
                    if (uiState.confirmedInvoices.isEmpty() || uiState.hasCompleteCostData)
                        "صافي الربح: ${FormatUtils.formatDh(uiState.netProfitDh)}"
                    else "بيانات التكلفة غير مكتملة",
                    if (uiState.confirmedInvoices.isEmpty() || uiState.hasCompleteCostData)
                        "Bénéfice net : ${FormatUtils.formatDh(uiState.netProfitDh)}"
                    else "Coûts d'achat incomplets"
                ),
                onClick = { onOpenSubScreen(MoreSubScreen.EXPENSES) },
                testTag = "more_expenses_button"
            )
        }

        item {
            MoreHubRow(
                icon = Icons.Outlined.Assessment,
                title = tr("التقارير والتصدير (PDF / Excel)", "Rapports & Exports"),
                subtitle = tr("يومي، أسبوعي، شهري، سنوي • CSV & PDF", "Jour, semaine, mois, an • CSV & PDF"),
                onClick = { onOpenSubScreen(MoreSubScreen.REPORTS) },
                testTag = "more_reports_button"
            )
        }

        // Analytics & AI Assistant
        item { ErpSectionHeader(title = tr("التحليلات والمساعد الذكي", "Analyses & IA")) }

        item {
            MoreHubRow(
                icon = Icons.Outlined.Analytics,
                title = tr("تحليلات المخزون المباشرة", "Analyses de stock"),
                subtitle = tr(
                    "تنبيهات نقص المنتجات: ${uiState.lowStockProducts.size}",
                    "Alertes stock produits : ${uiState.lowStockProducts.size}"
                ),
                badgeText = if (uiState.lowStockProducts.isNotEmpty()) "${uiState.lowStockProducts.size}" else null,
                badgeColor = AlertRedSoft,
                badgeTextColor = AlertRed,
                onClick = { onOpenSubScreen(MoreSubScreen.ANALYTICS) },
                testTag = "more_analytics_button"
            )
        }

        item {
            MoreHubRow(
                icon = Icons.Outlined.AutoAwesome,
                title = tr("المساعد الذكي (Gemini AI)", "Assistant IA (Gemini)"),
                subtitle = tr(
                    "تحليل الأرباح الحقيقية، أولويات المخزون ومتابعة الديون",
                    "Diagnostic des marges, stock bas & relances clients"
                ),
                badgeText = "AI",
                badgeColor = palette.soft,
                badgeTextColor = palette.primary,
                onClick = { onOpenSubScreen(MoreSubScreen.AI_ASSISTANT) },
                testTag = "more_ai_assistant_button"
            )
        }

        // System Settings
        item { ErpSectionHeader(title = tr("النظام", "Système")) }

        item {
            MoreHubRow(
                icon = Icons.Outlined.Settings,
                title = tr("الإعدادات المتقدمة والنسخ الاحتياطي", "Paramètres & Sauvegarde"),
                subtitle = tr(
                    "الشركة، الفئات، الطابعة، المستخدمين، اللغة، التنظيف الآمن",
                    "Entreprise, catégories, imprimante, utilisateurs, backup"
                ),
                onClick = { onOpenSubScreen(MoreSubScreen.SETTINGS) },
                testTag = "more_settings_button"
            )
        }

        item { Spacer(modifier = Modifier.height(10.dp)) }
    }
}

@Composable
private fun MoreHubRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    badgeText: String? = null,
    badgeColor: Color = SurfaceMuted,
    badgeTextColor: Color = TextSecondary
) {
    val palette = LocalBrandPalette.current
    val lang = LocalAppLang.current

    ErpCard(
        onClick = onClick,
        contentPadding = 14.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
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
                        .size(42.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(palette.soft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = palette.primary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = TextPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (badgeText != null) {
                    ErpStatusBadge(
                        text = badgeText,
                        containerColor = badgeColor,
                        contentColor = badgeTextColor
                    )
                }
                Icon(
                    imageVector = if (lang == AppLang.AR) Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
