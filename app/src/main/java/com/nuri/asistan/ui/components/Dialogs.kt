package com.nuri.asistan.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.KeyboardType
import com.nuri.asistan.data.Period

/** Tutar sorma penceresi (bütçe veya ödenen tutar). */
@Composable
fun AmountDialog(
    title: String,
    initial: Double,
    label: String,
    supporting: String? = null,
    confirmText: String = "Kaydet",
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    var text by remember { mutableStateOf(initial.editText()) }
    val value = parseAmount(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text(label) }, prefix = { Text("₺ ") }, singleLine = true,
                isError = value == null,
                supportingText = { Text(if (value == null) "Geçerli bir tutar yaz" else supporting ?: "") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = { TextButton(enabled = value != null, onClick = { onConfirm(value ?: 0.0) }) { Text(confirmText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
fun BudgetDialog(period: Period, current: Double, onDismiss: () -> Unit, onSave: (Double) -> Unit) = AmountDialog(
    title = when (period) {
        Period.WEEKLY -> "Haftalık tahmini bütçe"
        Period.MONTHLY -> "Aylık tahmini bütçe"
        Period.LONG_TERM -> "Uzun vadeli hedef bütçe"
    },
    initial = current,
    label = "Bütçe",
    supporting = if (period == Period.LONG_TERM) "Uzun vadeli alımlar için ayırmayı düşündüğün toplam tutar" else "0 yazarsan bütçe takibi kapanır",
    onDismiss = onDismiss,
    onConfirm = onSave,
)
