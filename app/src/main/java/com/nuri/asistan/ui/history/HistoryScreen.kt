package com.nuri.asistan.ui.history

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nuri.asistan.data.Purchase
import com.nuri.asistan.ui.components.icon
import com.nuri.asistan.ui.components.tl
import com.nuri.asistan.ui.plan.PlanUiState
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val tr = Locale("tr", "TR")
private val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", tr)
private val dayFmt = DateTimeFormatter.ofPattern("d MMMM, EEEE", tr)

/** Gerçekleşen harcamalar: aylara göre gruplu, kategori dağılımıyla. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(state: PlanUiState, onDelete: (Long) -> Unit) {
    var toDelete by remember { mutableStateOf<Purchase?>(null) }
    val byMonth = remember(state.purchases) {
        state.purchases.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.date)) }.toSortedMap(compareByDescending { it })
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Harcamalar") }) }, contentWindowInsets = WindowInsets(0)) { pad ->
        if (state.purchases.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(pad).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Outlined.ReceiptLong, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(12.dp))
                Text("Henüz harcama yok", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Alınacaklar listesinde bir kalemi \"alındı\" işaretleyince ödediğin tutar burada görünür.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            byMonth.forEach { (month, list) ->
                item(key = "h$month") {
                    val total = list.sumOf { it.amount }
                    val byCat = list.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
                        .entries.sortedByDescending { it.value }
                    ElevatedCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(month.format(monthFmt).replaceFirstChar { it.titlecase(tr) }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Text(total.tl(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                byCat.forEach { (c, v) ->
                                    AssistChip(
                                        onClick = {}, label = { Text("${c.label} ${v.tl()}") },
                                        leadingIcon = { Icon(c.icon, null, Modifier.size(16.dp)) },
                                    )
                                }
                            }
                        }
                    }
                }
                items(list, key = { it.id }) { p ->
                    ListItem(
                        headlineContent = { Text(p.name) },
                        supportingContent = { Text("${LocalDate.ofEpochDay(p.date).format(dayFmt)} · ${p.period.label}") },
                        leadingContent = { Icon(p.category.icon, null) },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(p.amount.tl(), style = MaterialTheme.typography.titleSmall)
                                IconButton(onClick = { toDelete = p }) { Icon(Icons.Outlined.Delete, "Sil") }
                            }
                        },
                    )
                }
            }
        }
    }

    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Harcama silinsin mi?") },
            text = { Text("${p.name} · ${p.amount.tl()}") },
            confirmButton = { TextButton(onClick = { onDelete(p.id); toDelete = null }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Vazgeç") } },
        )
    }
}
