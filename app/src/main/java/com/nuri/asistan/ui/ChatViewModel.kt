package com.nuri.asistan.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nuri.asistan.AppGraph
import com.nuri.asistan.data.ConversationSummary
import com.nuri.asistan.data.Message
import com.nuri.asistan.llm.ChatMessage
import com.nuri.asistan.llm.GenParams
import com.nuri.asistan.llm.LlmEngine
import com.nuri.asistan.llm.ToolRouter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

sealed interface EngineStatus {
    data object NoModel : EngineStatus
    data object Idle : EngineStatus
    data class Loading(val name: String) : EngineStatus
    data class Ready(val name: String) : EngineStatus
    data class Error(val message: String) : EngineStatus
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = AppGraph.get(app)
    private val repo = graph.repository
    val settings = graph.settings

    val conversations: StateFlow<List<ConversationSummary>> =
        repo.observeConversations().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _currentId = MutableStateFlow<Long?>(null)
    val currentId = _currentId.asStateFlow()

    val messages: StateFlow<List<Message>> = _currentId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repo.observeMessages(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Üretilmekte olan asistan cevabı (null = üretim yok). */
    private val _streaming = MutableStateFlow<String?>(null)
    val streaming = _streaming.asStateFlow()

    /** "Aranıyor…", "Düşünüyor…" gibi kısa durum metni. */
    private val _activity = MutableStateFlow<String?>(null)
    val activity = _activity.asStateFlow()

    private val _engineStatus = MutableStateFlow<EngineStatus>(EngineStatus.Idle)
    val engineStatus = _engineStatus.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private val _forceWeb = MutableStateFlow(false)
    val forceWeb = _forceWeb.asStateFlow()

    private var job: Job? = null
    val isBusy get() = job?.isActive == true
    private val loadMutex = Mutex()
    private val engine: LlmEngine get() = graph.engine

    init {
        refreshEngineStatus()
        // Uygulama açılınca modeli arka planda yükle ki ilk mesaj hızlı olsun
        viewModelScope.launch { runCatching { ensureModelLoaded() } }
    }

    fun refreshEngineStatus() {
        val path = settings.value.activeModelPath
        _engineStatus.value = when {
            path == null || !File(path).exists() -> EngineStatus.NoModel
            graph.engine.loadedModelPath == path -> EngineStatus.Ready(File(path).nameWithoutExtension)
            else -> _engineStatus.value.takeIf { it is EngineStatus.Loading } ?: EngineStatus.Idle
        }
    }

    /** Model seçimi veya bağlam/çekirdek ayarı değişince çağrılır. */
    fun reloadModel(force: Boolean = false) {
        if (isBusy) stop()
        viewModelScope.launch {
            if (force) loadMutex.withLock { engine.unload() }
            refreshEngineStatus()
            runCatching { ensureModelLoaded() }
        }
    }

    private suspend fun ensureModelLoaded() = loadMutex.withLock {
        val s = settings.value
        val path = s.activeModelPath
        if (path == null || !File(path).exists()) {
            _engineStatus.value = EngineStatus.NoModel
            throw IllegalStateException("Önce Modeller ekranından bir model indir veya seç.")
        }
        if (engine.loadedModelPath == path) return@withLock
        val name = File(path).nameWithoutExtension
        _engineStatus.value = EngineStatus.Loading(name)
        try {
            engine.load(path, s.contextSize, if (s.threads > 0) s.threads else LlmEngine.defaultThreads())
            _engineStatus.value = EngineStatus.Ready(name)
        } catch (e: Throwable) {
            _engineStatus.value = EngineStatus.Error(e.message ?: "Model yüklenemedi")
            throw e
        }
    }

    fun toggleForceWeb() { _forceWeb.value = !_forceWeb.value }
    fun dismissError() { _error.value = null }

    fun newConversation() {
        if (isBusy) return
        _currentId.value = null
    }

    fun openConversation(id: Long) {
        if (isBusy) return
        _currentId.value = id
    }

    fun deleteConversation(id: Long) = viewModelScope.launch {
        if (_currentId.value == id) _currentId.value = null
        repo.deleteConversation(id)
    }

    fun stop() {
        engine.stop()
        job?.cancel()
    }

    fun send(text: String) {
        val input = text.trim()
        if (input.isEmpty() || isBusy) return
        job = viewModelScope.launch {
            val convId = _currentId.value ?: repo.newConversation().also { _currentId.value = it }
            repo.addMessage(convId, "user", input)
            ToolRouter.explicitMemory(input)?.let { repo.remember(it, source = "elle") }
            var partial = ""
            try {
                _activity.value = "Model hazırlanıyor…"
                ensureModelLoaded()
                val router = graph.toolRouter()

                // Güncel bilgi isteyen sorularda modelin karar vermesini beklemeden önce ara
                var searched = false
                if (router.enabled && (_forceWeb.value || ToolRouter.needsFreshInfo(input))) {
                    search(router, convId, ToolRouter.datedQuery(input), fresh = true)
                    searched = true
                }

                var rounds = 0
                while (true) {
                    _activity.value = "Düşünüyor…"
                    _streaming.value = ""
                    partial = ""
                    val prompt = buildPrompt(router, repo.history(convId), repo.memories().map { it.content })
                    val s = settings.value
                    // Arama sonucu varken uydurmayı azaltmak için sıcaklığı düşür
                    val temp = if (searched) minOf(s.temperature, 0.3f) else s.temperature
                    engine.chat(prompt, GenParams(s.maxTokens, temp)).collect { piece ->
                        partial += piece
                        _activity.value = null
                        _streaming.value = ToolRouter.cleanForDisplay(partial)
                        if (router.isToolCallComplete(partial)) engine.stop()
                    }
                    val query = router.findSearchQuery(partial)
                    if (query != null && rounds < 2) {
                        rounds++
                        repo.addMessage(convId, "assistant", "<tool>search: $query</tool>")
                        partial = ""
                        _streaming.value = null
                        search(router, convId, ToolRouter.datedQuery(query))
                        searched = true
                        continue
                    }
                    ToolRouter.findMemories(partial).forEach { repo.remember(it) }
                    saveAnswer(convId, partial)
                    partial = ""
                    break
                }
            } catch (e: CancellationException) {
                withContext(NonCancellable) { saveAnswer(convId, partial, stopped = true) }
                throw e
            } catch (e: Throwable) {
                saveAnswer(convId, partial)
                _error.value = e.message ?: e.toString()
            } finally {
                _streaming.value = null
                _activity.value = null
            }
        }
    }

    private suspend fun search(router: ToolRouter, convId: Long, query: String, fresh: Boolean = ToolRouter.needsFreshInfo(query)) {
        _activity.value = "🔎 Aranıyor: $query"
        var error: String? = null
        val results = try {
            router.runSearch(query, fresh)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
            emptyList()
        }
        repo.addMessage(convId, "tool", ToolRouter.formatResults(query, results, error))
    }

    private suspend fun saveAnswer(convId: Long, raw: String, stopped: Boolean = false) {
        val text = ToolRouter.cleanForDisplay(raw).replace(Regex("</?tool>"), "").trim()
        if (text.isNotEmpty()) repo.addMessage(convId, "assistant", if (stopped) "$text …" else text)
    }

    /** DB geçmişini modele gidecek mesajlara çevirir; ardışık aynı rolleri birleştirir (bazı şablonlar şart koşar). */
    private fun buildPrompt(router: ToolRouter, history: List<Message>, memories: List<String>): List<ChatMessage> {
        val out = mutableListOf(ChatMessage("system", router.systemPrompt(memories)))
        for (m in history) {
            val role = if (m.role == "assistant") "assistant" else "user"
            val last = out.last()
            if (last.role == role) out[out.lastIndex] = last.copy(content = last.content + "\n\n" + m.content)
            else out += ChatMessage(role, m.content)
        }
        return out
    }
}
