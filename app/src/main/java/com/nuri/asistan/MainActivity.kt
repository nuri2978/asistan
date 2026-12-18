package com.nuri.asistan

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nuri.asistan.ui.ChatScreen
import com.nuri.asistan.ui.ChatViewModel
import com.nuri.asistan.ui.EngineStatus
import com.nuri.asistan.ui.MemoryScreen
import com.nuri.asistan.ui.ReportsScreen
import com.nuri.asistan.ui.ReportsViewModel
import com.nuri.asistan.ui.ModelsScreen
import com.nuri.asistan.ui.SettingsScreen

private enum class Screen { CHAT, MODELS, SETTINGS, REPORTS, MEMORY }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val ctx = LocalContext.current
            val dark = isSystemInDarkTheme()
            val colors = when {
                Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = colors) {
                val vm: ChatViewModel = viewModel()
                val reportsVm: ReportsViewModel = viewModel()
                var screen by rememberSaveable { mutableStateOf(Screen.CHAT) }
                BackHandler(enabled = screen != Screen.CHAT) { screen = Screen.CHAT }
                when (screen) {
                    Screen.CHAT -> ChatScreen(
                        vm,
                        onOpenModels = { screen = Screen.MODELS },
                        onOpenSettings = { screen = Screen.SETTINGS },
                        onOpenReports = { screen = Screen.REPORTS },
                        onOpenMemory = { screen = Screen.MEMORY },
                    )
                    Screen.REPORTS -> ReportsScreen(
                        reportsVm,
                        modelReady = vm.engineStatus.collectAsState().value is EngineStatus.Ready,
                        onBack = { screen = Screen.CHAT },
                    )
                    Screen.MEMORY -> MemoryScreen(reportsVm, onBack = { screen = Screen.CHAT })
                    Screen.MODELS -> ModelsScreen(vm, onBack = { screen = Screen.CHAT })
                    Screen.SETTINGS -> SettingsScreen(
                        AppGraph.get(ctx).settings,
                        onBack = { screen = Screen.CHAT },
                        onModelParamsChanged = { vm.reloadModel(force = true) },
                    )
                }
            }
        }
    }
}
