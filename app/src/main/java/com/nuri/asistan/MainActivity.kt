package com.nuri.asistan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nuri.asistan.data.Period
import com.nuri.asistan.ui.history.HistoryScreen
import com.nuri.asistan.ui.home.HomeScreen
import com.nuri.asistan.ui.plan.PlanScreen
import com.nuri.asistan.ui.plan.PlanViewModel
import com.nuri.asistan.ui.theme.AsistanTheme

/** Alt menü sekmeleri. Yeni modüller (notlar, hatırlatıcılar…) buraya eklenecek. */
private enum class Tab(val label: String, val selected: ImageVector, val unselected: ImageVector) {
    HOME("Ana Sayfa", Icons.Filled.Home, Icons.Outlined.Home),
    PLAN("Alınacaklar", Icons.Filled.ShoppingBag, Icons.Outlined.ShoppingBag),
    HISTORY("Harcamalar", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AsistanTheme {
                val vm: PlanViewModel = viewModel()
                val state by vm.state.collectAsStateWithLifecycle()
                var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
                var period by rememberSaveable { mutableStateOf(Period.WEEKLY) }

                BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME }

                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            Tab.entries.forEach { t ->
                                NavigationBarItem(
                                    selected = tab == t,
                                    onClick = { tab = t },
                                    icon = { Icon(if (tab == t) t.selected else t.unselected, null) },
                                    label = { Text(t.label) },
                                )
                            }
                        }
                    },
                ) { pad ->
                    Surface(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad)) {
                        when (tab) {
                            Tab.HOME -> HomeScreen(
                                state,
                                onOpenPeriod = { period = it; tab = Tab.PLAN },
                                onSetBudget = vm::setBudget,
                            )
                            Tab.PLAN -> PlanScreen(state, period, onPeriodChange = { period = it }, vm = vm)
                            Tab.HISTORY -> HistoryScreen(state, onDelete = vm::deletePurchase)
                        }
                    }
                }
            }
        }
    }
}
