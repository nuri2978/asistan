package com.nuri.asistan.llm

import kotlinx.coroutines.flow.Flow

/** Cihaz üzerinde çalışan dil modeli soyutlaması. */
interface LlmEngine {
    suspend fun load(modelPath: String, contextSize: Int = 4096)
    fun generate(prompt: String, maxTokens: Int = 512): Flow<String>
    fun unload()
}

/** TODO: llama.cpp JNI köprüsü (examples/llama.android temel alınacak). */
class LlamaCppEngine : LlmEngine {
    override suspend fun load(modelPath: String, contextSize: Int) {
        TODO("llama.cpp JNI entegrasyonu")
    }
    override fun generate(prompt: String, maxTokens: Int): Flow<String> =
        TODO("token streaming")
    override fun unload() {}
}
