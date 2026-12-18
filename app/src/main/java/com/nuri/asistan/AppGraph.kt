package com.nuri.asistan

import android.content.Context
import com.nuri.asistan.data.AppDatabase
import com.nuri.asistan.data.ChatRepository
import com.nuri.asistan.llm.LlamaCppEngine
import com.nuri.asistan.llm.LlmEngine
import com.nuri.asistan.model.ModelManager
import com.nuri.asistan.search.DuckDuckGoSearch
import com.nuri.asistan.search.FallbackSearch
import com.nuri.asistan.search.SearchProvider
import com.nuri.asistan.search.SearxngSearch
import com.nuri.asistan.search.WikipediaSearch
import com.nuri.asistan.settings.SearchMode
import com.nuri.asistan.settings.SettingsStore

/** Uygulama genelindeki tekil nesneler (basit servis bulucu). */
class AppGraph(context: Context) {
    val settings = SettingsStore(context)
    val repository = ChatRepository(AppDatabase.get(context))
    val models = ModelManager(context)
    val engine: LlmEngine by lazy { LlamaCppEngine(context) }

    fun searchProvider(): SearchProvider? {
        val s = settings.value
        return when (s.searchMode) {
            SearchMode.OFF -> null
            SearchMode.WIKIPEDIA -> WikipediaSearch()
            SearchMode.DUCKDUCKGO -> FallbackSearch(DuckDuckGoSearch(), WikipediaSearch())
            SearchMode.SEARXNG -> FallbackSearch(SearxngSearch(s.searxngUrl), DuckDuckGoSearch(), WikipediaSearch())
        }
    }

    companion object {
        @Volatile private var instance: AppGraph? = null
        fun get(context: Context): AppGraph =
            instance ?: synchronized(this) { instance ?: AppGraph(context.applicationContext).also { instance = it } }
    }
}
