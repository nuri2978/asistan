package com.nuri.asistan.ui.components

import com.nuri.asistan.data.Category
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import java.text.NumberFormat
import java.util.Locale

private val tr = Locale("tr", "TR")
private val money = NumberFormat.getCurrencyInstance(tr).apply { maximumFractionDigits = 2; minimumFractionDigits = 0 }

/** 1250.5 -> "₺1.250,5" */
fun Double.tl(): String = money.format(this)

/** Kullanıcının yazdığı "1.250,50" / "1250.5" / "1250" metnini sayıya çevirir. */
fun parseAmount(text: String): Double? {
    val t = text.trim().replace("₺", "").replace(" ", "")
    if (t.isEmpty()) return 0.0
    val normalized = when {
        t.contains(',') -> t.replace(".", "").replace(',', '.')
        t.count { it == '.' } > 1 -> t.replace(".", "")
        // "1.250" Türkçede bin ayıracıdır
        Regex("^\\d{1,3}\\.\\d{3}$").matches(t) -> t.replace(".", "")
        else -> t
    }
    return normalized.toDoubleOrNull()?.takeIf { it >= 0 }
}

/** Düzenleme alanına yazılacak hali: 1250.0 -> "1250", 12.5 -> "12,5" */
fun Double.editText(): String =
    if (this == 0.0) "" else if (this % 1.0 == 0.0) toLong().toString() else toString().replace('.', ',')

val Category.icon: ImageVector
    get() = when (this) {
        Category.HOME -> Icons.Outlined.Chair
        Category.KITCHEN -> Icons.Outlined.Kitchen
        Category.CLOTHING -> Icons.Outlined.Checkroom
        Category.ELECTRONICS -> Icons.Outlined.Devices
        Category.HEALTH -> Icons.Outlined.Spa
        Category.EDUCATION -> Icons.Outlined.MenuBook
        Category.HOBBY -> Icons.Outlined.Palette
        Category.GIFT -> Icons.Outlined.Redeem
        Category.VEHICLE -> Icons.Outlined.DirectionsCar
        Category.BILLS -> Icons.Outlined.ReceiptLong
        Category.OTHER -> Icons.Outlined.Category
    }
