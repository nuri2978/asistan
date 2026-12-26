package com.nuri.asistan.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuri.asistan.data.Period
import com.nuri.asistan.data.PlanItem
import com.nuri.asistan.data.Priority
import com.nuri.asistan.ui.components.AmountDialog
import com.nuri.asistan.ui.components.BudgetCard
import com.nuri.asistan.ui.components.BudgetDialog
import com.nuri.asistan.ui.components.icon
import com.nuri.asistan.ui.components.tl

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(
    state: PlanUiState,
    period: Period,
    onPeriodChange: (Period) -> Unit,
    vm: PlanViewModel,
) {
    var editing by remember { mutableStateOf<PlanItem?>(null) }
    var buying by remember { mutableStateOf<PlanItem?>(null) }
    var editBudget by remember { mutableStateOf(false) }
    val items = state.itemsFor(period)
    val summary = state.summary(period)

    Scaffold(
        topBar = { TopAppBar(title = { Text("Alınacaklar") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = PlanItem(name = "", period = period) },
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text("Ekle") },
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            PrimaryTabRow(selectedTabIndex = period.ordinal) {
                Period.entries.forEach { p ->
                    val count = state.itemsFor(p).count { !it.isBought() }
                    Tab(
                        selected = p == period, onClick = { onPeriodChange(p) },
                        text = { Text(if (count > 0) "${p.label} ($count)" else p.label) },
                    )
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { BudgetCard(summary, onEditBudget = { editBudget = true }) }
                item { Spacer(Modifier.height(4.dp)) }
                if (items.isEmpty() && state.loaded) {
                    item { EmptyState(period) }
                }
                items(items, key = { it.id }) { item ->
                    ItemRow(
                        item,
                        onClick = { editing = item },
                        onToggle = { if (item.isBought()) vm.unmarkBought(item) else buying = item },
                    )
                }
            }
        }
    }

    editing?.let { item ->
        ItemEditorSheet(
            initial = item,
            onDismiss = { editing = null },
            onSave = { vm.save(it); editing = null; if (it.period != period) onPeriodChange(it.period) },
            onDelete = if (item.id != 0L) ({ vm.delete(item); editing = null }) else null,
        )
    }
    buying?.let { item ->
        AmountDialog(
            title = "\"${item.name}\" alındı",
            initial = item.estimatedTotal,
            label = "Ödenen tutar",
            supporting = if (item.estimatedTotal > 0) "Tahmini: ${item.estimatedTotal.tl()}" else null,
            confirmText = "Alındı",
            onDismiss = { buying = null },
            onConfirm = { vm.markBought(item, it); buying = null },
        )
    }
    if (editBudget) {
        BudgetDialog(period, summary.budget, onDismiss = { editBudget = false }) {
            vm.setBudget(period, it); editBudget = false
        }
    }
}

@Composable
private fun EmptyState(period: Period) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.ShoppingBag, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(12.dp))
        Text(
            when (period) {
                Period.WEEKLY -> "Bu hafta alınacak bir şey yok"
                Period.MONTHLY -> "Bu ay için plan yok"
                Period.LONG_TERM -> "Uzun vadeli istek listen boş"
            },
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            when (period) {
                Period.LONG_TERM -> "Telefon, mobilya, tatil gibi ileride almak istediklerini ekle"
                else -> "\"Ekle\" ile bir kalem ve tahmini fiyatını gir"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ItemRow(item: PlanItem, onClick: () -> Unit, onToggle: () -> Unit) {
    val bought = item.isBought()
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().alpha(if (bought) 0.6f else 1f),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onToggle) {
                Icon(
                    if (bought) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    if (bought) "Alınmadı yap" else "Alındı işaretle",
                    tint = if (bought) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
            }
            Box(
                Modifier.size(36.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(item.category.icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.name + if (item.quantity > 1) " ×${item.quantity}" else "",
                        style = MaterialTheme.typography.bodyLarge,
                        textDecoration = if (bought) TextDecoration.LineThrough else null,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.recurring) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Outlined.Repeat, "Tekrarlayan", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.tertiary)
                    }
                }
                val sub = listOfNotNull(item.category.label, item.note.takeIf { it.isNotBlank() }).joinToString(" · ")
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(if (item.estimatedTotal > 0) item.estimatedTotal.tl() else "—", style = MaterialTheme.typography.titleSmall)
                if (item.priority == Priority.HIGH && !bought) {
                    Text("Öncelikli", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
    }
}

