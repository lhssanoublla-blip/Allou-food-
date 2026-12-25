package com.example.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLang(val code: String, val label: String) {
    AR("ar", "العربية"),
    FR("fr", "Français");

    companion object {
        fun fromCode(code: String?): AppLang {
            return if (code == "fr") FR else AR
        }
    }
}

val LocalAppLang = staticCompositionLocalOf { AppLang.AR }

@Composable
@ReadOnlyComposable
fun tr(ar: String, fr: String): String {
    return if (LocalAppLang.current == AppLang.FR) fr else ar
}

fun trStatic(lang: AppLang, ar: String, fr: String): String {
    return if (lang == AppLang.FR) fr else ar
}
