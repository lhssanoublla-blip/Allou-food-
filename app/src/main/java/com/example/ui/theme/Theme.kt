package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.util.AppLang
import com.example.ui.util.LocalAppLang

val LocalBrandPalette = staticCompositionLocalOf { AppThemePalette.ALLOU_LIGHT }

val AllouShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun AllouFoodTheme(
    palette: AppThemePalette = AppThemePalette.ALLOU_LIGHT,
    language: AppLang = AppLang.AR,
    content: @Composable () -> Unit
) {
    val colorScheme = lightColorScheme(
        primary = palette.primary,
        onPrimary = Color.White,
        primaryContainer = palette.soft,
        onPrimaryContainer = palette.primary,
        secondary = palette.mid,
        onSecondary = Color.White,
        secondaryContainer = SurfaceMuted,
        onSecondaryContainer = TextPrimary,
        tertiary = InfoBlue,
        onTertiary = Color.White,
        tertiaryContainer = InfoBlueSoft,
        onTertiaryContainer = InfoBlue,
        background = palette.bg,
        onBackground = TextPrimary,
        surface = SurfaceWhite,
        onSurface = TextPrimary,
        surfaceVariant = SurfaceMuted,
        onSurfaceVariant = TextSecondary,
        outline = BorderHairline,
        outlineVariant = BorderStrong,
        error = AlertRed,
        onError = Color.White,
        errorContainer = AlertRedSoft,
        onErrorContainer = AlertRed
    )

    val direction = if (language == AppLang.AR) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalLayoutDirection provides direction,
        LocalBrandPalette provides palette,
        LocalAppLang provides language
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AllouShapes,
            content = content
        )
    }
}
