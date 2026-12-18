package com.nuri.asistan.llm

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ChatMessage(val role: String, val content: String) // system | user | assistant

data class GenParams(val maxTokens: Int = 768, val temperature: Float = 0.6f, val topP: Float = 0.9f)

/** Cihaz üzerinde çalışan dil modeli soyutlaması. */
interface LlmEngine {
    val loadedModelPath: String?
    suspend fun load(modelPath: String, contextSize: Int = 4096, threads: Int = defaultThreads())
    /** Mesaj listesini modelin sohbet şablonuyla biçimlendirip parça parça üretir. */
    fun chat(messages: List<ChatMessage>, params: GenParams = GenParams()): Flow<String>
    fun stop()
    suspend fun unload()

    companion object {
        fun defaultThreads(): Int = Runtime.getRuntime().availableProcessors().let { (it - 2).coerceIn(2, 4) }
    }
}

class LlmException(message: String) : Exception(message)

/** llama.cpp tabanlı motor. llama.cpp context'i thread-safe olmadığı için tüm işler tek thread'de. */
@OptIn(ExperimentalCoroutinesApi::class)
class LlamaCppEngine(context: Context) : LlmEngine {
    private val llm = Dispatchers.IO.limitedParallelism(1)
    @Volatile override var loadedModelPath: String? = null
        private set
    private var ctxSize = 0

    init {
        LlamaNative.init(context.applicationInfo.nativeLibraryDir)
    }

    override suspend fun load(modelPath: String, contextSize: Int, threads: Int) = withContext(llm) {
        loadedModelPath = null
        require(File(modelPath).exists()) { "Model dosyası bulunamadı: $modelPath" }
        if (!LlamaNative.load(modelPath, contextSize, threads)) throw LlmException(LlamaNative.lastError())
        ctxSize = LlamaNative.contextSize()
        loadedModelPath = modelPath
    }

    private fun format(messages: List<ChatMessage>): ByteArray = LlamaNative.formatChat(
        messages.map { it.role }.toTypedArray(),
        messages.map { it.content.toByteArray() }.toTypedArray(),
        false,
    )

    /** Bağlama sığmayan eski mesajları (sistem mesajı hariç) baştan atar. */
    private fun fit(messages: List<ChatMessage>, reserve: Int): ByteArray {
        var msgs = messages
        while (true) {
            val prompt = format(msgs)
            val n = LlamaNative.countTokens(prompt)
            val dropIndex = msgs.indexOfFirst { it.role != "system" }
            if (n + reserve < ctxSize || dropIndex < 0 || msgs.size - dropIndex <= 1) return prompt
            msgs = msgs.toMutableList().apply { removeAt(dropIndex) }
        }
    }

    override fun chat(messages: List<ChatMessage>, params: GenParams): Flow<String> = callbackFlow {
        if (loadedModelPath == null) throw LlmException("Model yüklü değil")
        val job = launch(llm) {
            val prompt = fit(messages, reserve = params.maxTokens.coerceAtMost(ctxSize / 3))
            val rc = LlamaNative.generate(prompt, params.maxTokens, params.temperature, params.topP) { bytes ->
                trySend(String(bytes, Charsets.UTF_8)).isSuccess
            }
            if (rc < 0) close(LlmException(LlamaNative.lastError())) else close()
        }
        awaitClose {
            if (job.isActive) LlamaNative.stop()
        }
    }.buffer(Channel.UNLIMITED)

    override fun stop() = LlamaNative.stop()

    override suspend fun unload() = withContext(llm) {
        LlamaNative.unload()
        loadedModelPath = null
    }
}
