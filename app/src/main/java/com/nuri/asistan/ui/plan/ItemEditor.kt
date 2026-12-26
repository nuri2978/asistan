package com.nuri.asistan.ui.plan

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nuri.asistan.data.Category
import com.nuri.asistan.data.Period
import com.nuri.asistan.data.PlanItem
import com.nuri.asistan.data.Priority
import com.nuri.asistan.ui.components.editText
import com.nuri.asistan.ui.components.icon
import com.nuri.asistan.ui.components.parseAmount
import com.nuri.asistan.ui.components.tl

/** Kalem ekleme/düzenleme alt sayfası. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemEditorSheet(
    initial: PlanItem,
    onDismiss: () -> Unit,
    onSave: (PlanItem) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initial.name) }
    var price by remember { mutableStateOf(initial.estimatedPrice.editText()) }
    var quantity by remember { mutableIntStateOf(initial.quantity) }
    var period by remember { mutableStateOf(initial.period) }
    var category by remember { mutableStateOf(initial.category) }
    var priority by remember { mutableStateOf(initial.priority) }
    var recurring by remember { mutableStateOf(initial.recurring) }
    var note by remember { mutableStateOf(initial.note) }
    var confirmDelete by remember { mutableStateOf(false) }

    val priceValue = parseAmount(price)
    val valid = name.isNotBlank() && priceValue != null

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (initial.id == 0L) "Yeni kalem" else "Kalemi düzenle", style = MaterialTheme.typography.titleLarge)

            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Ne alınacak?") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = price, onValueChange = { price = it },
                    label = { Text("Tahmini fiyat") }, prefix = { Text("₺ ") }, singleLine = true,
                    isError = priceValue == null, modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Adet", style = MaterialTheme.typography.labelMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (quantity > 1) quantity-- }) { Icon(Icons.Outlined.Remove, "Azalt") }
                        Text("$quantity", style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { quantity++ }) { Icon(Icons.Outlined.Add, "Artır") }
                    }
                }
            }
            if (quantity > 1 && (priceValue ?: 0.0) > 0) {
                Text("Toplam: ${((priceValue ?: 0.0) * quantity).tl()}", style = MaterialTheme.typography.bodySmall)
            }

            Text("Ne zaman?", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Period.entries.forEachIndexed { i, p ->
                    SegmentedButton(
                        selected = period == p,
                        onClick = { period = p; if (p == Period.LONG_TERM) recurring = false },
                        shape = SegmentedButtonDefaults.itemShape(i, Period.entries.size),
                    ) { Text(p.label) }
                }
            }
            if (period != Period.LONG_TERM) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (period == Period.WEEKLY) "Her hafta tekrarla" else "Her ay tekrarla")
                        Text(
                            "Alındı işaretlesen de yeni dönemde listeye geri gelir (ör. aidat, abonelik, düzenli ihtiyaç)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(checked = recurring, onCheckedChange = { recurring = it })
                }
            }

            Text("Kategori", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Category.entries.forEach { c ->
                    FilterChip(
                        selected = category == c, onClick = { category = c },
                        label = { Text(c.label) },
                        leadingIcon = { Icon(c.icon, null, Modifier.size(18.dp)) },
                    )
                }
            }

            Text("Öncelik", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Priority.entries.forEachIndexed { i, p ->
                    SegmentedButton(
                        selected = priority == p, onClick = { priority = p },
                        shape = SegmentedButtonDefaults.itemShape(i, Priority.entries.size),
                    ) { Text(p.label) }
                }
            }

            OutlinedTextField(
                value = note, onValueChange = { note = it },
                label = { Text("Not (marka, model, nereden…)") }, modifier = Modifier.fillMaxWidth(), maxLines = 4,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                        Text("Sil")
                    }
                }
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = onDismiss) { Text("Vazgeç") }
                Button(enabled = valid, onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(), estimatedPrice = priceValue ?: 0.0, quantity = quantity,
                            period = period, category = category, priority = priority,
                            recurring = recurring && period != Period.LONG_TERM, note = note.trim(),
                            // Dönem değiştiyse "alındı" bilgisi geçersiz olur
                            boughtPeriodKey = if (period != initial.period) null else initial.boughtPeriodKey,
                        ),
                    )
                }) { Text("Kaydet") }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Silinsin mi?") },
            text = { Text("\"${initial.name}\" listeden silinecek. Geçmiş harcama kayıtları korunur.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete?.invoke() }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } },
        )
    }
}
