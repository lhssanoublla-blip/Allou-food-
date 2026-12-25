package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Minimalist White & ALLOU FOOD Green ERP Design Tokens
val BrandDark = Color(0xFF0E6B29)
val BrandDeep = Color(0xFF0B5821)
val BrandMid = Color(0xFF177E34)
val BrandBright = Color(0xFF22A047)
val BrandSoft = Color(0xFFEDF7F0)
val BrandSoftBorder = Color(0xFFD0E7D6)
val BrandBg = Color(0xFFF6F8F7)

// Semantic neutral surfaces
val SurfaceWhite = Color(0xFFFFFFFF)
val SurfaceMuted = Color(0xFFF4F6F5)
val SurfaceHover = Color(0xFFECEFED)
val BorderHairline = Color(0xFFE3E8E5)
val BorderStrong = Color(0xFFC9D4CD)

// Readable Typography Inks
val TextPrimary = Color(0xFF0E1F15)
val TextSecondary = Color(0xFF56665C)
val TextMuted = Color(0xFF7D8C82)

// Subtle semantic status colors (only for badges/alerts/status chips, never big loud cards)
val AmberSoftBg = Color(0xFFFEF8E7)
val AmberBorder = Color(0xFFF3D58D)
val AmberTextDark = Color(0xFF8A5A00)

val AlertRed = Color(0xFFC62828)
val AlertRedSoft = Color(0xFFFDEEEE)
val AlertRedBorder = Color(0xFFF5C6C6)

val InfoBlueSoft = Color(0xFFEEF4FB)
val InfoBlue = Color(0xFF1E5AA8)

// Receipt ink tokens
val ReceiptPaper = Color(0xFFFFFFFF)
val ReceiptInk = Color(0xFF111613)
val ReceiptMuted = Color(0xFF5C665F)

enum class AppThemePalette(
    val key: String,
    val labelAr: String,
    val labelFr: String,
    val primary: Color,
    val deep: Color,
    val mid: Color,
    val bright: Color,
    val soft: Color,
    val border: Color,
    val bg: Color
) {
    ALLOU_LIGHT(
        key = "allou_light",
        labelAr = "أخضر ALLOU الرسمي",
        labelFr = "Vert ALLOU Officiel",
        primary = Color(0xFF147A31),
        deep = Color(0xFF0D5E24),
        mid = Color(0xFF1E9440),
        bright = Color(0xFF28A745),
        soft = Color(0xFFEDF7F0),
        border = Color(0xFFD0E7D6),
        bg = Color(0xFFF6F8F7)
    ),
    EMERALD_SOFT(
        key = "emerald_soft",
        labelAr = "زمردي هادئ",
        labelFr = "Émeraude Sobre",
        primary = Color(0xFF0F766E),
        deep = Color(0xFF0B5C56),
        mid = Color(0xFF149187),
        bright = Color(0xFF1FA69B),
        soft = Color(0xFFECF8F7),
        border = Color(0xFFC6E5E2),
        bg = Color(0xFFF5F8F8)
    ),
    FOREST_SLATE(
        key = "forest_slate",
        labelAr = "أخضر داكن كلاسيكي",
        labelFr = "Forêt Classique",
        primary = Color(0xFF1B5E20),
        deep = Color(0xFF144718),
        mid = Color(0xFF2E7D32),
        bright = Color(0xFF388E3C),
        soft = Color(0xFFEEF5EE),
        border = Color(0xFFCDE0CE),
        bg = Color(0xFFF6F7F6)
    ),
    SLATE_PRO(
        key = "slate_pro",
        labelAr = "رمادي تنفيذي",
        labelFr = "Ardoise Pro",
        primary = Color(0xFF1E293B),
        deep = Color(0xFF0F172A),
        mid = Color(0xFF334155),
        bright = Color(0xFF147A31),
        soft = Color(0xFFF1F5F9),
        border = Color(0xFFD8E0E8),
        bg = Color(0xFFF7F8FA)
    );

    companion object {
        fun fromKey(key: String?): AppThemePalette {
            return entries.firstOrNull { it.key == key } ?: ALLOU_LIGHT
        }
    }
}
