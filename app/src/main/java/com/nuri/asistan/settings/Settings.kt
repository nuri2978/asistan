package com.nuri.asistan.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SearchMode(val label: String) {
    DUCKDUCKGO("DuckDuckGo + Wikipedia (telefondan)"),
    SEARXNG("SearXNG (kendi sunucum)"),
    WIKIPEDIA("Sadece Wikipedia"),
    OFF("Kapalı (tamamen çevrimdışı)"),
}

data class AppSettings(
    val activeModelPath: String? = null,
    val searchMode: SearchMode = SearchMode.DUCKDUCKGO,
    val searxngUrl: String = "http://100.64.0.1:8080",
    val temperature: Float = 0.6f,
    val contextSize: Int = 4096,
    val maxTokens: Int = 768,
    val threads: Int = 0, // 0 = otomatik
)

/** SharedPreferences tabanlı basit ayar deposu. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AppSettings> = _state.asStateFlow()
    val value get() = _state.value

    private fun read() = AppSettings(
        activeModelPath = prefs.getString("model", null),
        searchMode = runCatching { SearchMode.valueOf(prefs.getString("arama", "")!!) }.getOrDefault(SearchMode.DUCKDUCKGO),
        searxngUrl = prefs.getString("searxng", null) ?: AppSettings().searxngUrl,
        temperature = prefs.getFloat("sicaklik", 0.6f),
        contextSize = prefs.getInt("baglam", 4096),
        maxTokens = prefs.getInt("maxToken", 768),
        threads = prefs.getInt("thread", 0),
    )

    fun update(f: (AppSettings) -> AppSettings) {
        val s = f(_state.value)
        prefs.edit()
            .putString("model", s.activeModelPath)
            .putString("arama", s.searchMode.name)
            .putString("searxng", s.searxngUrl.trimEnd('/'))
            .putFloat("sicaklik", s.temperature)
            .putInt("baglam", s.contextSize)
            .putInt("maxToken", s.maxTokens)
            .putInt("thread", s.threads)
            .apply()
        _state.value = s
    }
}
