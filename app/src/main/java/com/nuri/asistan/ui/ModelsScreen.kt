package com.nuri.asistan.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nuri.asistan.AppGraph
import com.nuri.asistan.model.ModelCatalog
import com.nuri.asistan.model.ModelInfo
import com.nuri.asistan.model.ModelManager
import com.nuri.asistan.model.ModelState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(vm: ChatViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val graph = remember { AppGraph.get(context) }
    val mm = graph.models
    val settings by graph.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }

    // İndirme ilerlemesini yenile
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }

    val ram = remember { mm.totalRamGb() }
    val states = remember(tick) { ModelCatalog.models.associateWith { mm.state(it) } }
    val imported = remember(tick) { mm.importedModels() }

    fun select(path: String) {
        graph.settings.update { it.copy(activeModelPath = path) }
        vm.refreshEngineStatus()
        vm.reloadModel()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "model.gguf"
            importing = true
            scope.launch {
                try {
                    select(mm.import(uri, name).path)
                    message = "$name eklendi ve seçildi."
                } catch (e: Exception) {
                    message = "Dosya kopyalanamadı: ${e.message}"
                } finally {
                    importing = false
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Modeller") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            item {
                Text(
                    "Telefon RAM: %.1f GB · Boş alan: %s".format(ram, ModelManager.gb(mm.freeSpaceBytes())),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Modeller Hugging Face'ten anahtarsız indirilir (Wi-Fi önerilir). İndirme arka planda sürer.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            items(ModelCatalog.models, key = { it.id }) { m ->
                ModelCard(
                    m, states[m] ?: ModelState.NotDownloaded, ram,
                    active = settings.activeModelPath == mm.fileFor(m).path,
                    onDownload = { message = mm.download(m); tick++ },
                    onCancel = { mm.cancel(m); tick++ },
                    onSelect = { select(mm.fileFor(m).path) },
                    onDelete = {
                        if (settings.activeModelPath == mm.fileFor(m).path) graph.settings.update { it.copy(activeModelPath = null) }
                        mm.delete(mm.fileFor(m)); vm.refreshEngineStatus(); tick++
                    },
                )
            }
            item {
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text("Kendi GGUF dosyan", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Bilgisayardan telefona attığın bir .gguf modelini (Q4_K_M önerilir) ekleyebilirsin.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !importing) {
                    Text(if (importing) "Kopyalanıyor…" else "Dosyadan model ekle")
                }
            }
            items(imported, key = { it.path }) { f ->
                ImportedCard(
                    f, active = settings.activeModelPath == f.path,
                    onSelect = { select(f.path) },
                    onDelete = {
                        if (settings.activeModelPath == f.path) graph.settings.update { it.copy(activeModelPath = null) }
                        mm.delete(f); vm.refreshEngineStatus(); tick++
                    },
                )
            }
        }
    }

    message?.let {
        AlertDialog(
            onDismissRequest = { message = null },
            confirmButton = { TextButton(onClick = { message = null }) { Text("Tamam") } },
            text = { Text(it) },
        )
    }
}

@Composable
private fun ModelCard(
    m: ModelInfo, state: ModelState, ramGb: Double, active: Boolean,
    onDownload: () -> Unit, onCancel: () -> Unit, onSelect: () -> Unit, onDelete: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(m.name + if (active) "  ✓ kullanılıyor" else "", style = MaterialTheme.typography.titleMedium)
            Text("${m.description} · ${ModelManager.gb(m.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
            if (ramGb + 0.5 < m.minRamGb) {
                Text(
                    "⚠ Bu telefon için ağır olabilir (önerilen ${m.minRamGb} GB RAM)",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(8.dp))
            when (state) {
                ModelState.NotDownloaded -> Button(onClick = onDownload) { Text("İndir") }
                is ModelState.Failed -> {
                    Text(state.reason, color = MaterialTheme.colorScheme.error)
                    Button(onClick = onDownload) { Text("Tekrar dene") }
                }
                is ModelState.Downloading -> {
                    val p = if (state.total > 0) state.downloaded.toFloat() / state.total else 0f
                    LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                    Text(
                        "${ModelManager.gb(state.downloaded)} / ${ModelManager.gb(state.total)} (%${(p * 100).toInt()})",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = onCancel) { Text("İptal") }
                }
                ModelState.Ready -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onSelect, enabled = !active) { Text(if (active) "Seçili" else "Kullan") }
                    OutlinedButton(onClick = onDelete) { Text("Sil") }
                }
            }
        }
    }
}

@Composable
private fun ImportedCard(f: File, active: Boolean, onSelect: () -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(f.nameWithoutExtension + if (active) "  ✓ kullanılıyor" else "", style = MaterialTheme.typography.titleMedium)
            Text(ModelManager.gb(f.length()), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSelect, enabled = !active) { Text(if (active) "Seçili" else "Kullan") }
                OutlinedButton(onClick = onDelete) { Text("Sil") }
            }
        }
    }
}
