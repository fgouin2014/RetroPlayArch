package com.retroplayarch.browser.retroplay.scan

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * ScanStatusProvider - Singleton to track background scanning progress across the app.
 * Allows ScanService to post updates and ViewModels to observe them.
 */
object ScanStatusProvider {

    data class ScanProgress(
        val isRunning: Boolean = false,
        val taskName: String = "",
        val current: Int = 0,
        val total: Int = 0,
        val currentItem: String = "",
        val lastLog: String? = null,
        val result: ConsoleMetadataScraper.EnrichmentResult? = null,
        val summary: String? = null
    )

    data class TaskEvent(
        val taskName: String,
        val summary: String
    )

    private val _progress = MutableStateFlow(ScanProgress())
    val progress: StateFlow<ScanProgress> = _progress.asStateFlow()

    private val _taskEvents = MutableSharedFlow<TaskEvent>()
    val taskEvents: SharedFlow<TaskEvent> = _taskEvents.asSharedFlow()

    fun updateProgress(
        isRunning: Boolean = _progress.value.isRunning,
        taskName: String = _progress.value.taskName,
        current: Int = _progress.value.current,
        total: Int = _progress.value.total,
        currentItem: String = _progress.value.currentItem,
        lastLog: String? = _progress.value.lastLog,
        result: ConsoleMetadataScraper.EnrichmentResult? = _progress.value.result,
        summary: String? = _progress.value.summary
    ) {
        _progress.update { 
            it.copy(
                isRunning = isRunning,
                taskName = taskName,
                current = current,
                total = total,
                currentItem = currentItem,
                lastLog = lastLog,
                result = result,
                summary = summary
            )
        }
    }

    fun startTask(name: String) {
        _progress.update { 
            ScanProgress(isRunning = true, taskName = name)
        }
    }

    fun finishTask(result: ConsoleMetadataScraper.EnrichmentResult? = null, summary: String? = null) {
        val currentTask = _progress.value.taskName
        _progress.update { 
            it.copy(isRunning = false, result = result, summary = summary, currentItem = "Terminé")
        }
        
        // Emit one-time completion event for UI (e.g. Snackbar)
        if (summary != null) {
            MainScope().launch {
                _taskEvents.emit(TaskEvent(currentTask, summary))
            }
        }
    }
}
