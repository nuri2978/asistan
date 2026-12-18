package com.nuri.asistan.model

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class ModelInfo(
    val id: String,
    val name: String,
    val description: String,
    val url: String,
    val fileName: String,
    val sizeBytes: Long,
    val minRamGb: Int,
)

/** Hugging Face'ten anahtarsız indirilebilen GGUF modeller (Q4_K_M). */
object ModelCatalog {
    private const val GB = 1_000_000_000L
    private fun hf(repo: String, file: String) = "https://huggingface.co/$repo/resolve/main/$file?download=true"

    val models = listOf(
        ModelInfo(
            "qwen3-0.6b", "Qwen3 0.6B", "En hafif. Eski/zayıf telefonlar için, cevap kalitesi düşük.",
            hf("unsloth/Qwen3-0.6B-GGUF", "Qwen3-0.6B-Q4_K_M.gguf"), "Qwen3-0.6B-Q4_K_M.gguf",
            (0.40 * GB).toLong(), 3,
        ),
        ModelInfo(
            "qwen3-1.7b", "Qwen3 1.7B", "Hızlı ve dengeli. 4 GB+ RAM.",
            hf("unsloth/Qwen3-1.7B-GGUF", "Qwen3-1.7B-Q4_K_M.gguf"), "Qwen3-1.7B-Q4_K_M.gguf",
            (1.11 * GB).toLong(), 4,
        ),
        ModelInfo(
            "qwen3-4b-2507", "Qwen3 4B Instruct (önerilen)", "Kaliteli cevaplar. 8 GB+ RAM.",
            hf("unsloth/Qwen3-4B-Instruct-2507-GGUF", "Qwen3-4B-Instruct-2507-Q4_K_M.gguf"),
            "Qwen3-4B-Instruct-2507-Q4_K_M.gguf", (2.50 * GB).toLong(), 8,
        ),
        ModelInfo(
            "gemma-3n-e4b", "Gemma 3n E4B", "Türkçesi iyi, daha yavaş. 8 GB+ RAM.",
            hf("unsloth/gemma-3n-E4B-it-GGUF", "gemma-3n-E4B-it-Q4_K_M.gguf"),
            "gemma-3n-E4B-it-Q4_K_M.gguf", (4.54 * GB).toLong(), 8,
        ),
    )
}

sealed interface ModelState {
    data object NotDownloaded : ModelState
    data class Downloading(val downloaded: Long, val total: Long) : ModelState
    data object Ready : ModelState
    data class Failed(val reason: String) : ModelState
}

/** İndirme (Android DownloadManager — arka planda devam eder), içe aktarma ve silme. */
class ModelManager(private val context: Context) {
    private val dm = context.getSystemService(DownloadManager::class.java)
    private val prefs = context.getSharedPreferences("modeller", Context.MODE_PRIVATE)

    val modelsDir: File get() = File(context.getExternalFilesDir(null), "models").apply { mkdirs() }

    fun fileFor(m: ModelInfo) = File(modelsDir, m.fileName)

    /** Katalog dışında, kullanıcının dosyadan eklediği GGUF'lar. */
    fun importedModels(): List<File> {
        val known = ModelCatalog.models.map { it.fileName }.toSet()
        return modelsDir.listFiles { f -> f.name.endsWith(".gguf") && f.name !in known }?.toList().orEmpty()
    }

    fun totalRamGb(): Double {
        val mi = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(mi)
        return mi.totalMem / 1_073_741_824.0
    }

    fun freeSpaceBytes(): Long = StatFs(modelsDir.path).availableBytes

    fun state(m: ModelInfo): ModelState {
        val id = prefs.getLong(m.id, -1L)
        if (id != -1L) {
            dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                if (c.moveToFirst()) {
                    val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> prefs.edit().remove(m.id).apply()
                        DownloadManager.STATUS_FAILED -> {
                            val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                            prefs.edit().remove(m.id).apply()
                            fileFor(m).delete()
                            return ModelState.Failed("İndirme başarısız (kod $reason)")
                        }
                        else -> return ModelState.Downloading(done, if (total > 0) total else m.sizeBytes)
                    }
                } else {
                    prefs.edit().remove(m.id).apply()
                }
            }
        }
        return if (fileFor(m).length() > 0) ModelState.Ready else ModelState.NotDownloaded
    }

    /** null dönerse indirme başladı; aksi halde hata mesajı. */
    fun download(m: ModelInfo): String? {
        if (freeSpaceBytes() < m.sizeBytes + 200_000_000L) {
            return "Yeterli boş alan yok. Gerekli: ${gb(m.sizeBytes)}, boş: ${gb(freeSpaceBytes())}"
        }
        fileFor(m).delete()
        val req = DownloadManager.Request(Uri.parse(m.url))
            .setTitle("${m.name} modeli indiriliyor")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, null, "models/${m.fileName}")
            .setAllowedOverMetered(true)
        prefs.edit().putLong(m.id, dm.enqueue(req)).apply()
        return null
    }

    fun cancel(m: ModelInfo) {
        val id = prefs.getLong(m.id, -1L)
        if (id != -1L) dm.remove(id)
        prefs.edit().remove(m.id).apply()
        fileFor(m).delete()
    }

    fun delete(file: File) = file.delete()

    /** Telefondaki bir .gguf dosyasını uygulama klasörüne kopyalar. */
    suspend fun import(uri: Uri, name: String): File = withContext(Dispatchers.IO) {
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").let { if (it.endsWith(".gguf")) it else "$it.gguf" }
        val out = File(modelsDir, safe)
        context.contentResolver.openInputStream(uri)!!.use { input ->
            out.outputStream().use { input.copyTo(it, 1 shl 20) }
        }
        out
    }

    companion object {
        fun gb(bytes: Long) = "%.1f GB".format(bytes / 1_000_000_000.0)
    }
}
