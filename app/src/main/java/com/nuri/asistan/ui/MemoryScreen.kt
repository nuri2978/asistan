package com.nuri.asistan.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nuri.asistan.data.Memory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(vm: ReportsViewModel, onBack: () -> Unit) {
    val memories by vm.memories.collectAsState()
    var editing by remember { mutableStateOf<Memory?>(null) }
    var adding by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Hafıza") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }) { Icon(Icons.Default.Add, "Ekle") }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        ) {
            item {
                Text(
                    "Asistanın senin hakkında öğrendikleri. Her sohbette bunları bilir. " +
                        "Sohbette \"Hatırla: …\" diye yazarak da bilgi ekleyebilirsin.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (memories.isEmpty()) {
                item { Text("Henüz kayıtlı bilgi yok.", modifier = Modifier.padding(vertical = 16.dp)) }
            }
            items(memories, key = { it.id }) { m ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.content, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                (if (m.source == "elle") "Elle eklendi" else "Sohbetten öğrenildi") + " · " + fmt.format(Date(m.createdAt)),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        IconButton(onClick = { editing = m }) { Icon(Icons.Default.Edit, "Düzenle") }
                        IconButton(onClick = { vm.deleteMemory(m.id) }) { Icon(Icons.Default.Delete, "Sil") }
                    }
                }
            }
        }
    }

    if (adding || editing != null) {
        var text by remember(editing) { mutableStateOf(editing?.content ?: "") }
        AlertDialog(
            onDismissRequest = { adding = false; editing = null },
            title = { Text(if (editing != null) "Bilgiyi düzenle" else "Yeni bilgi") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it }, placeholder = { Text("ör. Kahveyi şekersiz içerim") })
            },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = {
                    editing?.let { vm.updateMemory(it.id, text) } ?: vm.addMemory(text)
                    adding = false; editing = null
                }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { adding = false; editing = null }) { Text("Vazgeç") } },
        )
    }
}

private val fmt = SimpleDateFormat("d MMM yyyy", Locale("tr"))
