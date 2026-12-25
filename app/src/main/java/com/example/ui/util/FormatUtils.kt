package com.example.ui.util

import androidx.annotation.DrawableRes
import com.example.R
import java.util.Locale
import kotlin.math.roundToLong

object FormatUtils {
    fun formatWhole(value: Double): String {
        val rounded = value.roundToLong()
        val raw = rounded.toString()
        val sb = StringBuilder()
        val len = raw.length
        for (i in raw.indices) {
            sb.append(raw[i])
            val remaining = len - 1 - i
            if (remaining > 0 && remaining % 3 == 0 && raw[i] != '-') {
                sb.append(' ')
            }
        }
        return sb.toString()
    }

    fun formatDh(value: Double): String {
        return String.format(Locale.US, "%.2f DH", value)
    }

    fun formatQty(value: Double): String {
        return if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.1f", value)
    }

    /**
     * Parses decimal input safely on both French/Arabic (comma) and English (dot) keyboards.
     */
    fun parseDecimal(input: String): Double? {
        val normalized = input.trim()
            .replace(',', '.')
            .replace('٫', '.') // Arabic decimal separator
            .replace(" ", "")
        return normalized.toDoubleOrNull()
    }

    /**
     * Filters numeric TextField input while allowing both '.' and ',' decimal separators.
     */
    fun filterDecimalInput(input: String): String {
        var hasSep = false
        val sb = StringBuilder()
        for (c in input) {
            when {
                c.isDigit() -> sb.append(c)
                (c == '.' || c == ',' || c == '٫') && !hasSep -> {
                    sb.append('.')
                    hasSep = true
                }
            }
        }
        return sb.toString()
    }

    /**
     * Formats a Double for editable TextField values using Locale.US (dot separator).
     */
    fun formatInputDecimal(value: Double): String {
        return String.format(Locale.US, "%.2f", value)
    }

    /**
     * Sanitizes invoice numbers or report titles for safe local file names.
     */
    fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "document" }
    }

    @DrawableRes
    fun productImageRes(sku: String): Int {
        return when {
            sku.contains("ROUGE", ignoreCase = true) -> R.drawable.img_granola_berries_1797746553965
            sku.startsWith("OAT", ignoreCase = true) -> R.drawable.img_raw_oats_grains_1797746554619
            sku.startsWith("CORN", ignoreCase = true) -> R.drawable.img_raw_oats_grains_1797746554619
            else -> R.drawable.img_muesli_fruits_secs_1797746553270
        }
    }

    @DrawableRes
    fun rawMaterialImageRes(code: String): Int {
        return when (code.uppercase(Locale.US)) {
            "RM-OATS", "RM-CORN" -> R.drawable.img_raw_oats_grains_1797746554619
            "RM-ALMOND", "RM-RAISIN" -> R.drawable.img_muesli_fruits_secs_1797746553270
            else -> R.drawable.img_granola_berries_1797746553965
        }
    }
}
