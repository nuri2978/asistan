package com.nuri.asistan.llm

/** llama.cpp JNI fonksiyonları (app/src/main/cpp/asistan_jni.cpp). Metinler UTF-8 byte[] olarak taşınır. */
object LlamaNative {
    init {
        System.loadLibrary("asistan")
    }

    fun interface TokenCallback {
        /** false dönerse üretim durur. */
        fun onToken(bytes: ByteArray): Boolean
    }

    external fun init(nativeLibDir: String)
    external fun load(path: String, nCtx: Int, nThreads: Int): Boolean
    external fun lastError(): String
    external fun contextSize(): Int
    external fun formatChat(roles: Array<String>, contents: Array<ByteArray>, enableThinking: Boolean): ByteArray
    external fun countTokens(text: ByteArray): Int
    external fun generate(prompt: ByteArray, maxTokens: Int, temp: Float, topP: Float, callback: TokenCallback): Int
    external fun stop()
    external fun unload()
}
