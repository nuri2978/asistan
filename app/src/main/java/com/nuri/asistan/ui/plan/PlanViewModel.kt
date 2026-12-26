package com.nuri.asistan.ui.plan

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nuri.asistan.AppGraph
import com.nuri.asistan.data.Period
import com.nuri.asistan.data.PlanItem
import com.nuri.asistan.data.Purchase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Bir dönemin (bu hafta / bu ay / uzun vade) bütçe özeti. */
data class PeriodSummary(
    val period: Period,
    val budget: Double,
    /** Listedeki tüm kalemlerin tahmini toplamı. */
    val planned: Double,
    /** Bu dönem gerçekten ödenen. */
    val spent: Double,
    /** Henüz alınmamış kalemlerin tahmini toplamı. */
    val toBuy: Double,
    val itemCount: Int,
    val boughtCount: Int,
) {
    /** Dönem sonunda beklenen toplam harcama. */
    val projected get() = spent + toBuy
    val remaining get() = budget - projected
    val overBudget get() = budget > 0 && projected > budget
    val usage get() = if (budget > 0) (projected / budget).toFloat() else 0f
}

data class PlanUiState(
    val items: List<PlanItem> = emptyList(),
    val purchases: List<Purchase> = emptyList(),
    val summaries: Map<Period, PeriodSummary> = emptyMap(),
    val loaded: Boolean = false,
) {
    /** Dönem listesinde görünecek kalemler: alınmamışlar önce, sonra önceliğe göre. */
    fun itemsFor(period: Period, today: LocalDate = LocalDate.now()): List<PlanItem> =
        items.filter { it.period == period && it.isVisible(today) }
            .sortedWith(compareBy<PlanItem> { it.isBought(today) }.thenByDescending { it.priority.ordinal }.thenByDescending { it.createdAt })

    fun summary(period: Period) = summaries[period] ?: PeriodSummary(period, 0.0, 0.0, 0.0, 0.0, 0, 0)
}

/**
 * Tek seferlik bir kalem önceki bir dönemde alındıysa listeden kalkar (harcama geçmişinde durur).
 * Tekrarlayanlar her zaman listededir; yeni dönemde otomatik "alınmadı"ya döner.
 */
fun PlanItem.isVisible(today: LocalDate = LocalDate.now()): Boolean =
    recurring || boughtPeriodKey == null || boughtPeriodKey == period.currentKey(today)

class PlanViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = AppGraph.get(app)
    private val repo = graph.plan
    private val budgetStore = graph.budgets

    val state: StateFlow<PlanUiState> = combine(repo.items, repo.purchases, budgetStore.budgets) { items, purchases, budgets ->
        val today = LocalDate.now()
        val summaries = Period.entries.associateWith { p ->
            val visible = items.filter { it.period == p && it.isVisible(today) }
            val key = p.currentKey(today)
            PeriodSummary(
                period = p,
                budget = budgets[p] ?: 0.0,
                planned = visible.sumOf { it.estimatedTotal },
                spent = purchases.filter { it.period == p && it.periodKey == key }.sumOf { it.amount },
                toBuy = visible.filterNot { it.isBought(today) }.sumOf { it.estimatedTotal },
                itemCount = visible.size,
                boughtCount = visible.count { it.isBought(today) },
            )
        }
        PlanUiState(items, purchases, summaries, loaded = true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlanUiState())

    fun save(item: PlanItem) = viewModelScope.launch { repo.save(item) }
    fun delete(item: PlanItem) = viewModelScope.launch { repo.delete(item) }
    fun markBought(item: PlanItem, paid: Double) = viewModelScope.launch { repo.markBought(item, paid) }
    fun unmarkBought(item: PlanItem) = viewModelScope.launch { repo.unmarkBought(item) }
    fun setBudget(period: Period, amount: Double) = budgetStore.set(period, amount)
    fun deletePurchase(id: Long) = viewModelScope.launch { repo.deletePurchase(id) }
}
