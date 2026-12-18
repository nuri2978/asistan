package com.nuri.asistan.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nuri.asistan.data.Report
import com.nuri.asistan.report.PdfExporter
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(vm: ReportsViewModel, modelReady: Boolean, onBack: () -> Unit) {
    val reports by vm.reports.collectAsState()
    val progress by vm.progress.collectAsState()
    val lastCreated by vm.lastCreated.collectAsState()
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var range by rememberSaveable { mutableStateOf(ReportRange.WEEK) }
    var useModel by rememberSaveable { mutableStateOf(true) }
    var transcript by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(lastCreated) { lastCreated?.let { openId = it; vm.consumeLastCreated() } }

    val open = reports.firstOrNull { it.id == openId }
    if (open != null) {
        BackHandler { openId = null }
        ReportDetail(open, onBack = { openId = null }, onDelete = { vm.delete(open.id); openId = null })
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Raporlar") },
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
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Yeni rapor oluştur", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReportRange.entries.forEach { r ->
                                FilterChip(selected = range == r, onClick = { range = r }, label = { Text(r.label) })
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = useModel && modelReady, onCheckedChange = { useModel = it }, enabled = modelReady)
                            Text(if (modelReady) "Model ile özetle (daha yavaş)" else "Model ile özet için önce model yüklenmeli")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = transcript, onCheckedChange = { transcript = it })
                            Text("Tam sohbet dökümünü ekle")
                        }
                        if (progress != null) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(progress!!, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { vm.cancel() }) { Text("İptal") }
                        } else {
                            Button(onClick = { vm.create(range, useModel && modelReady, transcript) }) { Text("Rapor oluştur") }
                        }
                    }
                }
            }
            if (reports.isEmpty()) {
                item { Text("Henüz rapor yok.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp)) }
            } else {
                item { Text("Kayıtlı raporlar", style = MaterialTheme.typography.titleMedium) }
            }
            items(reports, key = { it.id }) { r ->
                Card(Modifier.fillMaxWidth().clickable { openId = r.id }) {
                    Column(Modifier.padding(14.dp)) {
                        Text(r.title, style = MaterialTheme.typography.titleSmall)
                        Text("Oluşturuldu: ${fmt.format(Date(r.createdAt))}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportDetail(r: Report, onBack: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<String?>(null) }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            info = runCatching { PdfExporter.write(context, uri, r.markdown); "PDF kaydedildi." }
                .getOrElse { "PDF yazılamadı: ${it.message}" }
        }
    }
    val mdLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        if (uri != null) scope.launch {
            info = runCatching {
                context.contentResolver.openOutputStream(uri)!!.use { it.write(r.markdown.toByteArray()) }
                "Markdown kaydedildi."
            }.getOrElse { "Kaydedilemedi: ${it.message}" }
        }
    }
    val fileBase = "rapor-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date(r.createdAt))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rapor") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
                actions = {
                    IconButton(onClick = {
                        context.startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_SUBJECT, r.title).putExtra(Intent.EXTRA_TEXT, r.markdown),
                                "Raporu paylaş",
                            ),
                        )
                    }) { Icon(Icons.Default.Share, "Paylaş") }
                    IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Sil") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pdfLauncher.launch("$fileBase.pdf") }) { Text("PDF kaydet") }
                OutlinedButton(onClick = { mdLauncher.launch("$fileBase.md") }) { Text("Markdown kaydet") }
            }
            MarkdownText(r.markdown, Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp))
        }
    }
    info?.let {
        AlertDialog(onDismissRequest = { info = null }, confirmButton = { TextButton(onClick = { info = null }) { Text("Tamam") } }, text = { Text(it) })
    }
}

private val fmt = SimpleDateFormat("d MMMM yyyy HH:mm", Locale("tr"))
