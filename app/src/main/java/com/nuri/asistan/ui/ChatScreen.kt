package com.nuri.asistan.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuri.asistan.data.Message
import com.nuri.asistan.report.ReportGenerator
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    vm: ChatViewModel,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenMemory: () -> Unit,
) {
    val messages by vm.messages.collectAsState()
    val streaming by vm.streaming.collectAsState()
    val activity by vm.activity.collectAsState()
    val status by vm.engineStatus.collectAsState()
    val error by vm.error.collectAsState()
    val forceWeb by vm.forceWeb.collectAsState()
    val conversations by vm.conversations.collectAsState()
    val currentId by vm.currentId.collectAsState()
    val settings by vm.settings.state.collectAsState()

    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val busy = streaming != null || activity != null

    val visible = messages
    LaunchedEffect(visible.size, streaming?.length) {
        val count = visible.size + (if (streaming != null || activity != null) 1 else 0)
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(Modifier.fillMaxWidth(0.82f)) {
                Text("Sohbetler", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(16.dp))
                NavigationDrawerItem(
                    label = { Text("Yeni sohbet") },
                    icon = { Icon(Icons.Default.Add, null) },
                    selected = false,
                    onClick = { vm.newConversation(); scope.launch { drawer.close() } },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                LazyColumn(Modifier.weight(1f)) {
                    items(conversations, key = { it.id }) { c ->
                        NavigationDrawerItem(
                            label = {
                                Column {
                                    Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        formatDate(c.lastMessageAt ?: c.createdAt) + " · ${c.messageCount} mesaj",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            },
                            selected = c.id == currentId,
                            onClick = { vm.openConversation(c.id); scope.launch { drawer.close() } },
                            badge = {
                                IconButton(onClick = { vm.deleteConversation(c.id) }) {
                                    Icon(Icons.Default.Delete, "Sil")
                                }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
                HorizontalDivider()
                NavigationDrawerItem(
                    label = { Text("Raporlar") }, icon = { Icon(Icons.Default.DateRange, null) }, selected = false,
                    onClick = { scope.launch { drawer.close() }; onOpenReports() },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                NavigationDrawerItem(
                    label = { Text("Hafıza") }, icon = { Icon(Icons.Default.Favorite, null) }, selected = false,
                    onClick = { scope.launch { drawer.close() }; onOpenMemory() },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                NavigationDrawerItem(
                    label = { Text("Modeller") }, icon = { Icon(Icons.Default.Star, null) }, selected = false,
                    onClick = { scope.launch { drawer.close() }; onOpenModels() },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                NavigationDrawerItem(
                    label = { Text("Ayarlar") }, icon = { Icon(Icons.Default.Settings, null) }, selected = false,
                    onClick = { scope.launch { drawer.close() }; onOpenSettings() },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Asistan")
                            Text(statusText(status), style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Menü") }
                    },
                    actions = {
                        if (visible.isNotEmpty()) {
                            IconButton(onClick = {
                                val title = conversations.firstOrNull { it.id == currentId }?.title ?: "Sohbet"
                                val md = ReportGenerator.toMarkdown(title, messages)
                                context.startActivity(
                                    Intent.createChooser(
                                        Intent(Intent.ACTION_SEND).setType("text/markdown")
                                            .putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, md),
                                        "Sohbeti paylaş",
                                    ),
                                )
                            }) { Icon(Icons.Default.Share, "Paylaş") }
                        }
                        IconButton(onClick = { vm.newConversation() }) { Icon(Icons.Default.Add, "Yeni sohbet") }
                    },
                )
            },
        ) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding()) {
                if (status is EngineStatus.NoModel || status is EngineStatus.Error) {
                    Card(
                        Modifier.fillMaxWidth().padding(12.dp).clickable { onOpenModels() },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    ) {
                        Text(
                            if (status is EngineStatus.Error) "Model yüklenemedi: ${(status as EngineStatus.Error).message}\nModeller ekranına git →"
                            else "Henüz model yok. Başlamak için dokun ve bir model indir →",
                            Modifier.padding(16.dp),
                        )
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                ) {
                    if (visible.isEmpty() && streaming == null && activity == null) {
                        item {
                            Text(
                                "Merhaba! Bana bir şey sor. Sohbetlerin sadece bu telefonda saklanır." +
                                    if (settings.searchMode.name != "OFF") "\n\n🌐 düğmesiyle cevaptan önce web araması yaptırabilirsin." else "",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(24.dp),
                            )
                        }
                    }
                    items(visible, key = { it.id }) { MessageBubble(it) }
                    if (streaming != null || activity != null) {
                        item(key = "streaming") {
                            Column {
                                activity?.let {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(it, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                if (!streaming.isNullOrEmpty()) Bubble(streaming!!, user = false)
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (settings.searchMode.name != "OFF") {
                        FilterChip(
                            selected = forceWeb, onClick = { vm.toggleForceWeb() },
                            label = { Text("🌐") }, modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                    OutlinedTextField(
                        value = input, onValueChange = { input = it },
                        modifier = Modifier.weight(1f), placeholder = { Text("Mesaj yaz…") }, maxLines = 5,
                    )
                    Spacer(Modifier.width(6.dp))
                    if (busy) {
                        FilledTonalIconButton(onClick = { vm.stop() }) { Icon(Icons.Default.Close, "Durdur") }
                    } else {
                        FilledIconButton(
                            onClick = { vm.send(input); input = "" },
                            enabled = input.isNotBlank(),
                        ) { Icon(Icons.AutoMirrored.Filled.Send, "Gönder") }
                    }
                }
            }
        }
    }

    error?.let {
        AlertDialog(
            onDismissRequest = { vm.dismissError() },
            confirmButton = { TextButton(onClick = { vm.dismissError() }) { Text("Tamam") } },
            title = { Text("Hata") },
            text = { Text(it) },
        )
    }
}

private val TOOL_CALL = Regex("<tool>\\s*search\\s*:\\s*(.+?)\\s*</tool>", RegexOption.DOT_MATCHES_ALL)

private data class Source(val n: String, val title: String, val url: String)

private val SOURCE = Regex("^\\[(\\d+)] (.+)\\n(https?://\\S+)", RegexOption.MULTILINE)

/** Web arama sonuçları: dokununca kaynak listesi açılır, linke dokununca tarayıcıda açılır. */
@Composable
private fun SourcesCard(content: String) {
    var open by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val sources = remember(content) { SOURCE.findAll(content).map { Source(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }.toList() }
    val query = remember(content) { Regex("Sorgu: (.+)").find(content)?.groupValues?.get(1) }
    val error = remember(content) { Regex("Arama hatası: (.+)").find(content)?.groupValues?.get(1) }
    OutlinedCard(Modifier.fillMaxWidth().clickable { open = !open }) {
        Column(Modifier.padding(10.dp)) {
            Text(
                when {
                    error != null && sources.isEmpty() -> "⚠ Arama başarısız: $error"
                    sources.isEmpty() -> "🔎 \"$query\" için sonuç bulunamadı"
                    else -> "🌐 ${sources.size} kaynak · \"$query\" ${if (open) "▲" else "▼"}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (error != null && sources.isEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (open) {
                sources.forEach { src ->
                    Column(Modifier.fillMaxWidth().clickable { runCatching { uriHandler.openUri(src.url) } }.padding(top = 6.dp)) {
                        Text("[${src.n}] ${src.title}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text(src.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(m: Message) {
    if (m.role == "tool") { SourcesCard(m.content); return }
    val call = if (m.role == "assistant") TOOL_CALL.find(m.content) else null
    if (call != null) {
        Text(
            "🔎 Web'de arandı: ${call.groupValues[1]}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )
    } else {
        Bubble(m.content, user = m.role == "user")
    }
}

@Composable
private fun Bubble(text: String, user: Boolean) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (user) Alignment.CenterEnd else Alignment.CenterStart) {
        SelectionContainer {
            Text(
                text,
                modifier = Modifier
                    .widthIn(max = 340.dp)
                    .background(
                        if (user) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(16.dp),
                    )
                    .padding(12.dp),
                fontWeight = if (user) FontWeight.Medium else FontWeight.Normal,
            )
        }
    }
}

private fun statusText(s: EngineStatus) = when (s) {
    EngineStatus.NoModel -> "Model seçilmedi"
    EngineStatus.Idle -> "Model bekliyor"
    is EngineStatus.Loading -> "Yükleniyor: ${s.name}…"
    is EngineStatus.Ready -> "Hazır · ${s.name}"
    is EngineStatus.Error -> "Hata"
}

private val dateFmt = SimpleDateFormat("d MMM HH:mm", Locale("tr"))
private fun formatDate(t: Long) = dateFmt.format(Date(t))
