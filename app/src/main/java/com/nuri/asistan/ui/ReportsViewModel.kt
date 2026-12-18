package com.nuri.asistan.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nuri.asistan.AppGraph
import com.nuri.asistan.data.Report
import com.nuri.asistan.report.ReportGenerator
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

enum class ReportRange(val label: String) { TODAY("Bugün"), WEEK("Son 7 gün"), MONTH("Son 30 gün"), ALL("Tüm zamanlar") }

class ReportsViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = AppGraph.get(app)
    private val repo = graph.repository

    val reports: StateFlow<List<Report>> = repo.observeReports().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val memories = repo.observeMemories().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _progress = MutableStateFlow<String?>(null)
    val progress = _progress.asStateFlow()
    private val _lastCreated = MutableStateFlow<Long?>(null)
    val lastCreated = _lastCreated.asStateFlow()
    private var job: Job? = null

    fun create(range: ReportRange, useModel: Boolean, includeTranscript: Boolean) {
        if (job?.isActive == true) return
        val to = System.currentTimeMillis()
        val from = when (range) {
            ReportRange.TODAY -> Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            ReportRange.WEEK -> to - 7L * 86_400_000
            ReportRange.MONTH -> to - 30L * 86_400_000
            ReportRange.ALL -> 0L
        }
        job = viewModelScope.launch {
            try {
                _progress.value = "Hazırlanıyor…"
                val engine = if (useModel) graph.engine.takeIf { it.loadedModelPath != null } else null
                val r = ReportGenerator.build(repo, engine, from, to, range.label, includeTranscript) { _progress.value = it }
                _lastCreated.value = repo.saveReport(r)
            } finally {
                _progress.value = null
            }
        }
    }

    fun cancel() { graph.engine.stop(); job?.cancel() }
    fun consumeLastCreated() { _lastCreated.value = null }
    fun delete(id: Long) = viewModelScope.launch { repo.deleteReport(id) }

    fun addMemory(text: String) = viewModelScope.launch { repo.remember(text, source = "elle") }
    fun updateMemory(id: Long, text: String) = viewModelScope.launch { repo.updateMemory(id, text.trim()) }
    fun deleteMemory(id: Long) = viewModelScope.launch { repo.deleteMemory(id) }
}
