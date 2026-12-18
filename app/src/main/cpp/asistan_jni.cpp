// Asistan <-> llama.cpp JNI köprüsü.
// Tek seferde tek model yüklü tutulur. Tüm çağrılar Kotlin tarafında tek bir thread'den yapılır
// (stop() hariç; o sadece atomik bayrağı değiştirir).

#include <android/log.h>
#include <jni.h>

#include <algorithm>
#include <atomic>
#include <string>
#include <vector>

#include "chat.h"
#include "common.h"
#include "ggml-backend.h"
#include "llama.h"

#define TAG "asistan-llm"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {

constexpr int BATCH_SIZE = 512;

llama_model *g_model = nullptr;
llama_context *g_ctx = nullptr;
common_chat_templates_ptr g_templates;
common_batch g_batch;
std::vector<llama_token> g_cached;  // KV önbelleğinde şu an bulunan token'lar (seq 0)
std::atomic<bool> g_stop{false};
std::string g_last_error;

void log_cb(ggml_log_level level, const char *text, void *) {
    int prio = level == GGML_LOG_LEVEL_ERROR ? ANDROID_LOG_ERROR
             : level == GGML_LOG_LEVEL_WARN  ? ANDROID_LOG_WARN
                                             : ANDROID_LOG_DEBUG;
    __android_log_write(prio, "llama.cpp", text);
}

std::string jstr(JNIEnv *env, jstring s) {
    if (!s) return {};
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

// Java'nın "modified UTF-8"i 4 baytlık karakterlerde (emoji) bozulduğu için
// metni byte[] olarak taşıyıp Kotlin'de String(bytes, UTF_8) ile çözüyoruz.
std::string jbytes_to_str(JNIEnv *env, jbyteArray a) {
    if (!a) return {};
    jsize n = env->GetArrayLength(a);
    std::string out(n, '\0');
    env->GetByteArrayRegion(a, 0, n, reinterpret_cast<jbyte *>(out.data()));
    return out;
}

jbyteArray str_to_jbytes(JNIEnv *env, const std::string &s) {
    jbyteArray a = env->NewByteArray((jsize) s.size());
    env->SetByteArrayRegion(a, 0, (jsize) s.size(), reinterpret_cast<const jbyte *>(s.data()));
    return a;
}

// Sonu yarım kalmış çok baytlı UTF-8 karakteri hariç, tamamlanmış kısmın uzunluğu.
size_t complete_utf8_len(const std::string &s) {
    size_t n = s.size();
    // sondan en fazla 3 bayt geri bak
    for (size_t back = 1; back <= 4 && back <= n; ++back) {
        unsigned char c = (unsigned char) s[n - back];
        if ((c & 0xC0) == 0x80) continue;  // devam baytı
        size_t need = (c & 0x80) == 0 ? 1 : (c & 0xE0) == 0xC0 ? 2 : (c & 0xF0) == 0xE0 ? 3
                    : (c & 0xF8) == 0xF0 ? 4 : 1;
        return back >= need ? n : n - back;
    }
    return n;
}

bool decode_tokens(const std::vector<llama_token> &toks, size_t from, bool last_logits) {
    for (size_t i = from; i < toks.size(); i += BATCH_SIZE) {
        size_t end = std::min(toks.size(), i + BATCH_SIZE);
        g_batch.clear();
        for (size_t j = i; j < end; ++j) {
            g_batch.add(toks[j], (llama_pos) j, 0, last_logits && j == toks.size() - 1);
        }
        if (llama_process(g_ctx, LLAMA_PROCESS_TYPE_DECODE, g_batch.get()) != 0) {
            LOGE("llama_process başarısız (konum %zu)", i);
            return false;
        }
    }
    return true;
}

void free_all() {
    g_batch = common_batch();
    g_templates.reset();
    g_cached.clear();
    if (g_ctx) { llama_free(g_ctx); g_ctx = nullptr; }
    if (g_model) { llama_model_free(g_model); g_model = nullptr; }
}

std::string chatml_fallback(const std::vector<common_chat_msg> &msgs) {
    std::string out;
    for (auto &m : msgs) out += "<|im_start|>" + m.role + "\n" + m.content + "<|im_end|>\n";
    out += "<|im_start|>assistant\n";
    return out;
}

}  // namespace

#define JNI(ret, name) extern "C" JNIEXPORT ret JNICALL Java_com_nuri_asistan_llm_LlamaNative_##name

JNI(void, init)(JNIEnv *env, jobject, jstring native_lib_dir) {
    llama_log_set(log_cb, nullptr);
    std::string dir = jstr(env, native_lib_dir);
    LOGI("Backend'ler yükleniyor: %s", dir.c_str());
    ggml_backend_load_all_from_path(dir.c_str());
    llama_backend_init();
}

JNI(jboolean, load)(JNIEnv *env, jobject, jstring jpath, jint n_ctx, jint n_threads) {
    free_all();
    std::string path = jstr(env, jpath);

    llama_model_params mp = llama_model_default_params();
    g_model = llama_model_load_from_file(path.c_str(), mp);
    if (!g_model) {
        g_last_error = "Model dosyası açılamadı (bozuk ya da desteklenmeyen GGUF)";
        LOGE("%s: %s", g_last_error.c_str(), path.c_str());
        return JNI_FALSE;
    }

    llama_context_params cp = llama_context_default_params();
    int train_ctx = llama_model_n_ctx_train(g_model);
    cp.n_ctx = (uint32_t) (train_ctx > 0 ? std::min<int>(n_ctx, train_ctx) : n_ctx);
    cp.n_batch = BATCH_SIZE;
    cp.n_ubatch = BATCH_SIZE;
    cp.n_threads = n_threads;
    cp.n_threads_batch = n_threads;
    g_ctx = llama_init_from_model(g_model, cp);
    if (!g_ctx) {
        g_last_error = "Bağlam oluşturulamadı (bellek yetersiz olabilir)";
        LOGE("%s", g_last_error.c_str());
        free_all();
        return JNI_FALSE;
    }

    g_batch = common_batch(g_ctx);
    try {
        g_templates = common_chat_templates_init(g_model, "");
    } catch (const std::exception &e) {
        LOGW("Sohbet şablonu yüklenemedi: %s", e.what());
    }
    LOGI("Model yüklendi. n_ctx=%u, threads=%d", llama_n_ctx(g_ctx), n_threads);
    LOGI("%s", llama_print_system_info());
    return JNI_TRUE;
}

JNI(jstring, lastError)(JNIEnv *env, jobject) {
    return env->NewStringUTF(g_last_error.c_str());
}

JNI(jint, contextSize)(JNIEnv *, jobject) {
    return g_ctx ? (jint) llama_n_ctx(g_ctx) : 0;
}

// roles: "system" | "user" | "assistant"; contents: UTF-8 baytları.
JNI(jbyteArray, formatChat)(JNIEnv *env, jobject, jobjectArray roles, jobjectArray contents,
                            jboolean enable_thinking) {
    std::vector<common_chat_msg> msgs;
    jsize n = env->GetArrayLength(roles);
    for (jsize i = 0; i < n; ++i) {
        common_chat_msg m;
        auto r = (jstring) env->GetObjectArrayElement(roles, i);
        auto c = (jbyteArray) env->GetObjectArrayElement(contents, i);
        m.role = jstr(env, r);
        m.content = jbytes_to_str(env, c);
        env->DeleteLocalRef(r);
        env->DeleteLocalRef(c);
        msgs.push_back(std::move(m));
    }

    std::string prompt;
    if (g_templates) {
        common_chat_templates_inputs in;
        in.messages = msgs;
        in.add_generation_prompt = true;
        in.enable_thinking = enable_thinking;
        for (bool jinja : {true, false}) {
            try {
                in.use_jinja = jinja;
                prompt = common_chat_templates_apply(g_templates.get(), in).prompt.str();
                if (!prompt.empty()) break;
            } catch (const std::exception &e) {
                LOGW("Şablon uygulanamadı (jinja=%d): %s", jinja, e.what());
            }
        }
    }
    if (prompt.empty()) prompt = chatml_fallback(msgs);
    return str_to_jbytes(env, prompt);
}

JNI(jint, countTokens)(JNIEnv *env, jobject, jbyteArray text) {
    if (!g_model) return 0;
    auto toks = common_tokenize(llama_model_get_vocab(g_model), jbytes_to_str(env, text), false, true);
    return (jint) toks.size();
}

JNI(void, stop)(JNIEnv *, jobject) { g_stop = true; }

// Biçimlendirilmiş prompt'u işler ve token üretir. Her parça callback.onToken(byte[]) ile gönderilir;
// callback false dönerse üretim durur. Dönüş: üretilen token sayısı, hata ise negatif.
JNI(jint, generate)(JNIEnv *env, jobject, jbyteArray jprompt, jint max_tokens, jfloat temp,
                    jfloat top_p, jobject callback) {
    if (!g_ctx) { g_last_error = "Model yüklü değil"; return -1; }
    g_stop = false;

    jclass cb_cls = env->GetObjectClass(callback);
    jmethodID on_token = env->GetMethodID(cb_cls, "onToken", "([B)Z");

    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    std::vector<llama_token> toks = common_tokenize(vocab, jbytes_to_str(env, jprompt), true, true);

    const int n_ctx = (int) llama_n_ctx(g_ctx);
    if ((int) toks.size() + 16 >= n_ctx) {
        g_last_error = "Konuşma bağlam penceresine sığmıyor (" + std::to_string(toks.size()) + " token)";
        LOGE("%s", g_last_error.c_str());
        return -2;
    }
    max_tokens = std::min<int>(max_tokens, n_ctx - (int) toks.size() - 1);

    // Önbellekteki ortak öneki yeniden kullan; en az son token'ı yeniden işle (logit lazım).
    size_t common = 0;
    while (common < g_cached.size() && common < toks.size() && g_cached[common] == toks[common]) ++common;
    if (common == toks.size()) --common;
    llama_memory_t mem = llama_get_memory(g_ctx);
    if (!llama_memory_seq_rm(mem, 0, (llama_pos) common, -1)) {
        llama_memory_clear(mem, false);
        common = 0;
    }
    g_cached.assign(toks.begin(), toks.begin() + (long) common);
    LOGI("Prompt: %zu token, önbellekten %zu", toks.size(), common);

    if (!decode_tokens(toks, common, true)) {
        llama_memory_clear(mem, false);
        g_cached.clear();
        g_last_error = "Prompt işlenemedi";
        return -3;
    }
    g_cached = toks;

    llama_sampler *smpl = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(smpl, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.1f, 0.0f, 0.0f));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(top_p, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_min_p(0.05f, 1));
    if (temp <= 0.0f) {
        llama_sampler_chain_add(smpl, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(smpl, llama_sampler_init_temp(temp));
        llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    }

    std::string pending;
    int produced = 0;
    int rc = 0;
    while (produced < max_tokens && !g_stop) {
        llama_token tok = llama_sampler_sample(smpl, g_ctx, -1);
        llama_sampler_accept(smpl, tok);
        if (llama_vocab_is_eog(vocab, tok)) break;

        // Token'ı KV'ye ekle (bir sonraki adım için)
        g_batch.clear();
        g_batch.add(tok, (llama_pos) g_cached.size(), 0, true);
        if (llama_process(g_ctx, LLAMA_PROCESS_TYPE_DECODE, g_batch.get()) != 0) {
            g_last_error = "Token üretimi sırasında hata";
            rc = -4;
            break;
        }
        g_cached.push_back(tok);
        ++produced;

        pending += common_token_to_piece(vocab, tok, false);
        size_t ok = complete_utf8_len(pending);
        if (ok > 0) {
            jbyteArray arr = str_to_jbytes(env, pending.substr(0, ok));
            jboolean cont = env->CallBooleanMethod(callback, on_token, arr);
            env->DeleteLocalRef(arr);
            pending.erase(0, ok);
            if (env->ExceptionCheck() || !cont) break;
        }
    }
    if (!pending.empty() && !env->ExceptionCheck()) {
        jbyteArray arr = str_to_jbytes(env, pending);
        env->CallBooleanMethod(callback, on_token, arr);
        env->DeleteLocalRef(arr);
    }
    llama_sampler_free(smpl);
    env->DeleteLocalRef(cb_cls);
    return rc != 0 ? rc : produced;
}

JNI(void, unload)(JNIEnv *, jobject) { free_all(); }
