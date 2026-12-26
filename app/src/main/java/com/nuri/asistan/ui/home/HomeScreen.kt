package com.nuri.asistan.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuri.asistan.data.Period
import com.nuri.asistan.data.Priority
import com.nuri.asistan.ui.components.BudgetDialog
import com.nuri.asistan.ui.components.icon
import com.nuri.asistan.ui.components.tl
import com.nuri.asistan.ui.plan.PeriodSummary
import com.nuri.asistan.ui.plan.PlanUiState
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val tr = Locale("tr", "TR")

@Composable
fun HomeScreen(state: PlanUiState, onOpenPeriod: (Period) -> Unit, onSetBudget: (Period, Double) -> Unit) {
    var budgetFor by remember { mutableStateOf<Period?>(null) }
    val today = LocalDate.now()
    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> "Günaydın"
        in 12..17 -> "İyi günler"
        in 18..22 -> "İyi akşamlar"
        else -> "İyi geceler"
    }
    val important = state.items.filter { it.priority == Priority.HIGH && !it.isBought() }
        .sortedBy { it.period.ordinal }.take(5)

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.padding(top = 8.dp, bottom = 8.dp)) {
                Text(greeting, style = MaterialTheme.typography.headlineMedium)
                Text(
                    today.format(DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", tr)),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item { SectionTitle("Alınacaklar") }
        items(Period.entries) { p ->
            PeriodTile(state.summary(p), onClick = { onOpenPeriod(p) }, onBudget = { budgetFor = p })
        }

        if (important.isNotEmpty()) {
            item { SectionTitle("Öncelikli") }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        important.forEach { item ->
                            ListItem(
                                headlineContent = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text(item.period.short) },
                                leadingContent = { Icon(item.category.icon, null) },
                                trailingContent = { if (item.estimatedTotal > 0) Text(item.estimatedTotal.tl()) },
                                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        val recent = state.purchases.take(3)
        if (recent.isNotEmpty()) {
            item { SectionTitle("Son harcamalar") }
            items(recent, key = { "p${it.id}" }) { p ->
                ListItem(
                    headlineContent = { Text(p.name) },
                    supportingContent = { Text(LocalDate.ofEpochDay(p.date).format(DateTimeFormatter.ofPattern("d MMMM", tr))) },
                    leadingContent = { Icon(p.category.icon, null) },
                    trailingContent = { Text(p.amount.tl(), style = MaterialTheme.typography.titleSmall) },
                )
            }
        }
    }

    budgetFor?.let { p ->
        BudgetDialog(p, state.summary(p).budget, onDismiss = { budgetFor = null }) { onSetBudget(p, it); budgetFor = null }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun PeriodTile(s: PeriodSummary, onClick: () -> Unit, onBudget: () -> Unit) {
    val over = s.overBudget
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.ShoppingBag, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.period.short, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (s.itemCount == 0) "Liste boş" else "${s.itemCount - s.boughtCount} kalem alınacak · ${s.toBuy.tl()}",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.Outlined.ChevronRight, null)
            }
            Spacer(Modifier.height(10.dp))
            if (s.budget > 0) {
                LinearProgressIndicator(
                    progress = { s.usage.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (over) "Bütçe ${(-s.remaining).tl()} aşılıyor (bütçe ${s.budget.tl()})"
                    else "Bütçe ${s.budget.tl()} · kalan ${s.remaining.tl()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                TextButton(onClick = onBudget, contentPadding = PaddingValues(0.dp)) { Text("+ Tahmini bütçe gir") }
            }
        }
    }
}
