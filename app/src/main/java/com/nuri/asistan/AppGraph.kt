package com.nuri.asistan

import android.content.Context
import com.nuri.asistan.data.AppDatabase
import com.nuri.asistan.data.BudgetStore
import com.nuri.asistan.data.PlanRepository

/** Uygulama genelindeki tekil nesneler. Yeni modüller eklendikçe buraya eklenecek. */
class AppGraph(context: Context) {
    val plan = PlanRepository(AppDatabase.get(context))
    val budgets = BudgetStore(context)

    companion object {
        @Volatile private var instance: AppGraph? = null
        fun get(context: Context): AppGraph =
            instance ?: synchronized(this) { instance ?: AppGraph(context.applicationContext).also { instance = it } }
    }
}
