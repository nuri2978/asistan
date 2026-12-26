package com.nuri.asistan.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.nuri.asistan.data.Period
import com.nuri.asistan.ui.plan.PeriodSummary

/** Dönem bütçe kartı: bütçe, harcanan, alınacak ve kalan. Dokununca bütçe düzenlenir. */
@Composable
fun BudgetCard(s: PeriodSummary, onEditBudget: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val over = s.overBudget
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (over) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (s.period == Period.LONG_TERM) "Uzun vadeli hedef bütçe" else "${s.period.short} bütçesi",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        if (s.budget > 0) s.budget.tl() else "Bütçe girilmedi",
                        style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.clickable(onClick = onEditBudget),
                    )
                }
                FilledTonalIconButton(onClick = onEditBudget) { Icon(Icons.Outlined.Edit, "Bütçeyi düzenle") }
            }
            if (s.budget > 0) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { s.usage.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("Harcanan", s.spent.tl())
                Stat("Alınacak", s.toBuy.tl())
                if (s.budget > 0) {
                    Stat(if (s.remaining >= 0) "Kalan" else "Aşım", (if (s.remaining >= 0) s.remaining else -s.remaining).tl(), alignEnd = true)
                } else {
                    Stat("Toplam", s.projected.tl(), alignEnd = true)
                }
            }
            if (!compact && s.itemCount > 0) {
                Spacer(Modifier.height(6.dp))
                Text("${s.boughtCount}/${s.itemCount} kalem alındı", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, alignEnd: Boolean = false) {
    Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}
