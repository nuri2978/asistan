package com.nuri.asistan.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Basit sohbet ekranı iskeleti — ViewModel ve LLM bağlantısı sonraki adımda. */
@Composable
fun ChatScreen() {
    val messages = remember { mutableStateListOf<Pair<String, String>>() }
    var input by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        LazyColumn(Modifier.weight(1f)) {
            items(messages) { (role, text) ->
                Text(
                    text = if (role == "user") "Sen: $text" else "Asistan: $text",
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedTextField(
                value = input, onValueChange = { input = it },
                modifier = Modifier.weight(1f), placeholder = { Text("Mesaj yaz…") },
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                if (input.isNotBlank()) {
                    messages += "user" to input
                    messages += "assistant" to "(model henüz bağlı değil)"
                    input = ""
                }
            }) { Text("Gönder") }
        }
    }
}
