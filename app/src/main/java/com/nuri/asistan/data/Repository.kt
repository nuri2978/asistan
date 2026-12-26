package com.nuri.asistan.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Dönem başına tahmini bütçe (TL). SharedPreferences'ta tutulur. */
class BudgetStore(context: Context) {
    private val prefs = context.getSharedPreferences("butce", Context.MODE_PRIVATE)
    private val _budgets = MutableStateFlow(Period.entries.associateWith { prefs.getFloat(it.name, 0f).toDouble() })
    val budgets: StateFlow<Map<Period, Double>> = _budgets.asStateFlow()

    fun set(period: Period, amount: Double) {
        prefs.edit().putFloat(period.name, amount.toFloat()).apply()
        _budgets.value = _budgets.value + (period to amount)
    }
}

class PlanRepository(private val db: AppDatabase) {
    private val dao = db.plan()

    val items = dao.observeItems()
    val purchases = dao.observePurchases()

    suspend fun save(item: PlanItem) {
        if (item.id == 0L) dao.insert(item) else dao.update(item)
    }

    suspend fun delete(item: PlanItem) = dao.delete(item)

    /** Kalemi bu dönem için alındı işaretler ve harcama kaydı oluşturur. */
    suspend fun markBought(item: PlanItem, paid: Double) = db.withTransaction {
        val key = item.period.currentKey()
        dao.update(item.copy(boughtPeriodKey = key))
        dao.deletePurchases(item.id, key)
        dao.insertPurchase(
            Purchase(
                itemId = item.id, name = item.name, amount = paid, period = item.period,
                category = item.category, periodKey = key,
            ),
        )
    }

    /** "Alındı" işaretini geri alır; bu döneme ait harcama kaydını siler. */
    suspend fun unmarkBought(item: PlanItem) = db.withTransaction {
        item.boughtPeriodKey?.let { dao.deletePurchases(item.id, it) }
        dao.update(item.copy(boughtPeriodKey = null))
    }

    suspend fun deletePurchase(id: Long) = dao.deletePurchase(id)
}
