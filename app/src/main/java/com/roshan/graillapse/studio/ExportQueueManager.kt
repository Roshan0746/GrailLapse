package com.roshan.graillapse.studio

import android.content.Context
import com.roshan.graillapse.engine.ExportProgress
import com.roshan.graillapse.engine.ExportSettings
import com.roshan.graillapse.engine.SessionStore
import com.roshan.graillapse.engine.SessionSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class QueueItemStatus {
    QUEUED,
    RENDERING,
    DONE,
    FAILED,
    CANCELLED
}

data class ExportQueueItem(
    val id: String,
    val session: SessionSummary,
    val settings: ExportSettings,
    val status: QueueItemStatus = QueueItemStatus.QUEUED,
    val progress: Float = 0f,
    val statusText: String = "Queued",
    val isStarTrail: Boolean = false
)

data class ExportQueueState(
    val items: List<ExportQueueItem> = emptyList(),
    val isProcessing: Boolean = false
) {
    val activeItem: ExportQueueItem? get() = items.firstOrNull { it.status == QueueItemStatus.RENDERING }
    val pendingCount: Int get() = items.count { it.status == QueueItemStatus.QUEUED || it.status == QueueItemStatus.RENDERING }
    val completedCount: Int get() = items.count { it.status == QueueItemStatus.DONE }
}

/**
 * Lightweight sequential multi-session export queue.
 * Allows queuing multiple timelapses so they render back-to-back without manual babysitting.
 */
object ExportQueueManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(ExportQueueState())
    val state: StateFlow<ExportQueueState> = _state.asStateFlow()

    private var workerJob: Job? = null

    fun enqueue(
        context: Context,
        store: SessionStore,
        session: SessionSummary,
        settings: ExportSettings,
        isStarTrail: Boolean = false
    ) {
        val current = _state.value.items
        // Avoid duplicate queued item for the same session & mode
        val duplicate = current.any {
            it.session.sessionId == session.sessionId &&
                it.isStarTrail == isStarTrail &&
                (it.status == QueueItemStatus.QUEUED || it.status == QueueItemStatus.RENDERING)
        }
        if (duplicate) return

        val item = ExportQueueItem(
            id = "${session.sessionId}_${System.currentTimeMillis()}",
            session = session,
            settings = settings,
            status = QueueItemStatus.QUEUED,
            progress = 0f,
            statusText = "Waiting in queue…",
            isStarTrail = isStarTrail
        )
        _state.value = _state.value.copy(items = current + item)
        ensureWorkerRunning(context.applicationContext, store)
    }

    fun remove(id: String) {
        val current = _state.value.items
        val target = current.firstOrNull { it.id == id } ?: return
        if (target.status == QueueItemStatus.RENDERING) {
            workerJob?.cancel()
            workerJob = null
        }
        _state.value = _state.value.copy(
            items = current.filterNot { it.id == id },
            isProcessing = current.any { it.id != id && it.status == QueueItemStatus.RENDERING }
        )
    }

    fun clearFinished() {
        _state.value = _state.value.copy(
            items = _state.value.items.filter {
                it.status == QueueItemStatus.QUEUED || it.status == QueueItemStatus.RENDERING
            }
        )
    }

    fun cancelAll() {
        workerJob?.cancel()
        workerJob = null
        _state.value = _state.value.copy(
            items = _state.value.items.map { item ->
                if (item.status == QueueItemStatus.QUEUED || item.status == QueueItemStatus.RENDERING) {
                    item.copy(status = QueueItemStatus.CANCELLED, statusText = "Cancelled")
                } else item
            },
            isProcessing = false
        )
    }

    private fun ensureWorkerRunning(appContext: Context, store: SessionStore) {
        if (workerJob?.isActive == true) return
        workerJob = scope.launch {
            _state.value = _state.value.copy(isProcessing = true)
            try {
                while (true) {
                    val next = _state.value.items.firstOrNull { it.status == QueueItemStatus.QUEUED } ?: break
                    updateItem(next.id) {
                        it.copy(status = QueueItemStatus.RENDERING, progress = 0f, statusText = "Starting render…")
                    }
                    val onProgress: (ExportProgress) -> Unit = { p ->
                        updateItem(next.id) {
                            it.copy(
                                progress = p.fraction,
                                statusText = p.statusText.ifEmpty { "Rendering…" }
                            )
                        }
                    }
                    val result = if (next.isStarTrail) {
                        StarTrailProcessor.exportStarTrailVideo(appContext, store, next.session.sessionId, next.settings, onProgress)
                    } else {
                        VideoExporter60.exportSession(appContext, store, next.session.sessionId, next.settings, onProgress)
                    }
                    updateItem(next.id) {
                        when {
                            result.completed -> it.copy(
                                status = QueueItemStatus.DONE,
                                progress = 1f,
                                statusText = result.statusText.ifEmpty { "Saved to Gallery" }
                            )
                            result.cancelled -> it.copy(
                                status = QueueItemStatus.CANCELLED,
                                statusText = "Cancelled"
                            )
                            else -> it.copy(
                                status = QueueItemStatus.FAILED,
                                statusText = result.errorMessage ?: "Export failed"
                            )
                        }
                    }
                }
            } finally {
                _state.value = _state.value.copy(isProcessing = false)
                workerJob = null
            }
        }
    }

    private fun updateItem(id: String, transform: (ExportQueueItem) -> ExportQueueItem) {
        _state.value = _state.value.copy(
            items = _state.value.items.map { if (it.id == id) transform(it) else it }
        )
    }
}
