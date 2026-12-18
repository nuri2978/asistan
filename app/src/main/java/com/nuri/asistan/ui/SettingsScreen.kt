package com.nuri.asistan.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nuri.asistan.settings.SearchMode
import com.nuri.asistan.settings.SettingsStore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(store: SettingsStore, onBack: () -> Unit, onModelParamsChanged: () -> Unit) {
    val s by store.state.collectAsState()
    var url by remember { mutableStateOf(s.searxngUrl) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ayarlar") },
                navigationIcon = {
                    IconButton(onClick = { store.update { it.copy(searxngUrl = url.trim()) }; onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri")
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Web arama", style = MaterialTheme.typography.titleMedium)
            SearchMode.entries.forEach { mode ->
                Row(
                    Modifier.fillMaxWidth().selectable(s.searchMode == mode) { store.update { it.copy(searchMode = mode) } },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = s.searchMode == mode, onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text(mode.label)
                }
            }
            if (s.searchMode == SearchMode.SEARXNG) {
                OutlinedTextField(
                    value = url, onValueChange = { url = it },
                    label = { Text("SearXNG adresi (ör. Tailscale IP)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "SearXNG ayarlarında 'formats' listesine json eklenmiş olmalı.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Model", style = MaterialTheme.typography.titleMedium)

            Text("Sıcaklık: %.2f (düşük = tutarlı, yüksek = yaratıcı)".format(s.temperature))
            Slider(
                value = s.temperature, onValueChange = { v -> store.update { it.copy(temperature = v) } },
                valueRange = 0f..1.2f,
            )

            Text("En uzun cevap: ${s.maxTokens} token")
            Slider(
                value = s.maxTokens.toFloat(),
                onValueChange = { v -> store.update { it.copy(maxTokens = v.toInt()) } },
                valueRange = 128f..2048f, steps = 14,
            )

            Text("Bağlam penceresi (hafıza): ${s.contextSize} token")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2048, 4096, 8192).forEach { n ->
                    FilterChip(
                        selected = s.contextSize == n,
                        onClick = { store.update { it.copy(contextSize = n) }; onModelParamsChanged() },
                        label = { Text("$n") },
                    )
                }
            }
            Text(
                "Büyük bağlam daha uzun sohbet hatırlar ama daha çok RAM kullanır. Değişiklik modeli yeniden yükler.",
                style = MaterialTheme.typography.bodySmall,
            )

            Text("İşlemci çekirdeği: ${if (s.threads == 0) "otomatik" else s.threads}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 2, 4, 6).forEach { n ->
                    FilterChip(
                        selected = s.threads == n,
                        onClick = { store.update { it.copy(threads = n) }; onModelParamsChanged() },
                        label = { Text(if (n == 0) "Oto" else "$n") },
                    )
                }
            }
        }
    }
}
