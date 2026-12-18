package com.nexo.tts.core.data

import com.nexo.tts.core.model.SynthesisJob
import com.nexo.tts.core.model.SynthesisJobStatus
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class QueueJobExecutionResult(
  val libraryItemId: String,
  val durationMs: Long,
)

fun interface SynthesisJobRunner {
  suspend fun runJob(
    job: SynthesisJob,
    onProgress: (completed: Int, total: Int) -> Unit,
  ): QueueJobExecutionResult
}

data class QueueSummaryEvent(
  val completedCount: Int,
  val failedCount: Int,
  val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Persistent sequential background synthesis queue manager (T1):
 * - Persists job snapshots to disk (`synthesis_queue.json`).
 * - Recovers cleanly if the OS killed the app mid-job: any previously `RUNNING` job is marked
 *   `PAUSED` with a plain-language reason so everyday users can tap Resume with 1 click.
 * - Executes queued jobs sequentially under a single execution lock; a failed job never blocks
 *   the next queued job.
 */
class SynthesisQueueManager(
  private val storeFile: File,
  private val runner: SynthesisJobRunner,
  private val isChargingCheck: () -> Boolean = { true },
  private val shouldRequireCharging: () -> Boolean = { false },
  private val onCancelCurrentInference: () -> Unit = {},
  private val onQueueActiveChanged: (Boolean) -> Unit = {},
  dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
    encodeDefaults = true
  }
  private val scope = CoroutineScope(SupervisorJob() + dispatcher)
  private val stateMutex = Mutex()
  private val executionMutex = Mutex()

  private val _jobs = MutableStateFlow<List<SynthesisJob>>(loadAndRecoverInitial())
  val jobs: StateFlow<List<SynthesisJob>> = _jobs.asStateFlow()

  private val _lastBatchSummary = MutableStateFlow<QueueSummaryEvent?>(null)
  val lastBatchSummary: StateFlow<QueueSummaryEvent?> = _lastBatchSummary.asStateFlow()

  @Volatile
  private var workerJob: Job? = null
  @Volatile
  private var activeRunningJobId: String? = null

  private fun loadAndRecoverInitial(): List<SynthesisJob> {
    if (!storeFile.isFile) return emptyList()
    val parsed = runCatching {
      json.decodeFromString<List<SynthesisJob>>(storeFile.readText())
    }.getOrDefault(emptyList())

    var changed = false
    val recovered = parsed.map { job ->
      if (job.status == SynthesisJobStatus.RUNNING) {
        changed = true
        job.copy(
          status = SynthesisJobStatus.PAUSED,
          errorMessage = "Tạm dừng do ứng dụng đã đóng — chạm để tiếp tục",
          updatedAtEpochMs = System.currentTimeMillis(),
        )
      } else {
        job
      }
    }
    if (changed) {
      runCatching { writeStore(recovered) }
    }
    return recovered
  }

  suspend fun enqueue(job: SynthesisJob): SynthesisJob {
    val normalized = job.copy(
      id = job.id.ifBlank { UUID.randomUUID().toString().take(8) },
      status = SynthesisJobStatus.QUEUED,
      createdAtEpochMs = if (job.createdAtEpochMs > 0L) job.createdAtEpochMs else System.currentTimeMillis(),
      updatedAtEpochMs = System.currentTimeMillis(),
    )
    stateMutex.withLock {
      val updated = _jobs.value + normalized
      persistLocked(updated)
    }
    ensureWorkerRunning()
    return normalized
  }

  suspend fun enqueueAll(newJobs: List<SynthesisJob>) {
    if (newJobs.isEmpty()) return
    val now = System.currentTimeMillis()
    val normalized = newJobs.mapIndexed { i, job ->
      job.copy(
        id = job.id.ifBlank { UUID.randomUUID().toString().take(8) },
        status = SynthesisJobStatus.QUEUED,
        createdAtEpochMs = now + i,
        updatedAtEpochMs = now + i,
      )
    }
    stateMutex.withLock {
      persistLocked(_jobs.value + normalized)
    }
    ensureWorkerRunning()
  }

  suspend fun cancelJob(jobId: String) {
    var cancelRunning = false
    stateMutex.withLock {
      val updated = _jobs.value.map { job ->
        if (job.id == jobId && !job.isTerminal) {
          if (job.status == SynthesisJobStatus.RUNNING) cancelRunning = true
          job.copy(
            status = SynthesisJobStatus.CANCELED,
            errorMessage = null,
            updatedAtEpochMs = System.currentTimeMillis(),
          )
        } else {
          job
        }
      }
      persistLocked(updated)
    }
    if (cancelRunning && activeRunningJobId == jobId) {
      onCancelCurrentInference()
    }
  }

  suspend fun retryOrResumeJob(jobId: String) {
    stateMutex.withLock {
      val updated = _jobs.value.map { job ->
        if (job.id == jobId && (job.status == SynthesisJobStatus.FAILED || job.status == SynthesisJobStatus.PAUSED || job.status == SynthesisJobStatus.CANCELED)) {
          job.copy(
            status = SynthesisJobStatus.QUEUED,
            progressCompleted = 0,
            errorMessage = null,
            updatedAtEpochMs = System.currentTimeMillis(),
          )
        } else {
          job
        }
      }
      persistLocked(updated)
    }
    ensureWorkerRunning()
  }

  suspend fun resumeAllPaused() {
    var anyResumed = false
    stateMutex.withLock {
      val updated = _jobs.value.map { job ->
        if (job.status == SynthesisJobStatus.PAUSED) {
          anyResumed = true
          job.copy(
            status = SynthesisJobStatus.QUEUED,
            errorMessage = null,
            updatedAtEpochMs = System.currentTimeMillis(),
          )
        } else {
          job
        }
      }
      if (anyResumed) persistLocked(updated)
    }
    if (anyResumed) ensureWorkerRunning()
  }

  suspend fun pauseActiveForTimeout(reason: String = "Tạm dừng do hết giới hạn chạy nền của hệ thống") {
    stateMutex.withLock {
      val updated = _jobs.value.map { job ->
        if (job.status == SynthesisJobStatus.RUNNING || job.status == SynthesisJobStatus.QUEUED) {
          job.copy(
            status = SynthesisJobStatus.PAUSED,
            errorMessage = reason,
            updatedAtEpochMs = System.currentTimeMillis(),
          )
        } else {
          job
        }
      }
      persistLocked(updated)
    }
    onCancelCurrentInference()
    workerJob?.cancel()
    workerJob = null
    onQueueActiveChanged(false)
  }

  suspend fun cancelAllActive() {
    stateMutex.withLock {
      val updated = _jobs.value.map { job ->
        if (!job.isTerminal) {
          job.copy(
            status = SynthesisJobStatus.CANCELED,
            errorMessage = null,
            updatedAtEpochMs = System.currentTimeMillis(),
          )
        } else {
          job
        }
      }
      persistLocked(updated)
    }
    onCancelCurrentInference()
    workerJob?.cancel()
    workerJob = null
    onQueueActiveChanged(false)
  }

  suspend fun clearCompleted() {
    stateMutex.withLock {
      val remaining = _jobs.value.filterNot { it.isTerminal }
      persistLocked(remaining)
    }
  }

  suspend fun removeJob(jobId: String) {
    cancelJob(jobId)
    stateMutex.withLock {
      persistLocked(_jobs.value.filterNot { it.id == jobId })
    }
  }

  fun ensureWorkerRunning() {
    val existing = workerJob
    if (existing != null && existing.isActive) return
    val hasQueued = _jobs.value.any { it.status == SynthesisJobStatus.QUEUED }
    if (!hasQueued) return

    workerJob = scope.launch {
      executionMutex.withLock {
        onQueueActiveChanged(true)
        var batchDone = 0
        var batchFailed = 0
        try {
          while (isActive) {
            if (shouldRequireCharging() && !isChargingCheck()) {
              pauseActiveForTimeout("Đang chờ cắm sạc để tiếp tục tạo giọng")
              break
            }

            val nextJob = stateMutex.withLock {
              val candidate = _jobs.value.firstOrNull { it.status == SynthesisJobStatus.QUEUED }
              if (candidate != null) {
                val running = candidate.copy(
                  status = SynthesisJobStatus.RUNNING,
                  errorMessage = null,
                  updatedAtEpochMs = System.currentTimeMillis(),
                )
                persistLocked(_jobs.value.map { if (it.id == running.id) running else it })
                running
              } else {
                null
              }
            } ?: break

            activeRunningJobId = nextJob.id
            try {
              val result = runner.runJob(nextJob) { done, total ->
                scope.launch {
                  updateProgress(nextJob.id, done, total)
                }
              }
              val stillNotCanceled = stateMutex.withLock {
                val cur = _jobs.value.firstOrNull { it.id == nextJob.id }
                if (cur != null && cur.status == SynthesisJobStatus.RUNNING) {
                  val finished = cur.copy(
                    status = SynthesisJobStatus.DONE,
                    progressCompleted = cur.progressTotal.coerceAtLeast(1),
                    progressTotal = cur.progressTotal.coerceAtLeast(1),
                    outputLibraryItemId = result.libraryItemId,
                    errorMessage = null,
                    updatedAtEpochMs = System.currentTimeMillis(),
                  )
                  persistLocked(_jobs.value.map { if (it.id == finished.id) finished else it })
                  true
                } else {
                  false
                }
              }
              if (stillNotCanceled) batchDone++
            } catch (ce: CancellationException) {
              throw ce
            } catch (ie: InterruptedException) {
              // User canceled or service paused; status already updated by cancel/pause.
              stateMutex.withLock {
                val cur = _jobs.value.firstOrNull { it.id == nextJob.id }
                if (cur != null && cur.status == SynthesisJobStatus.RUNNING) {
                  val canceled = cur.copy(
                    status = SynthesisJobStatus.CANCELED,
                    updatedAtEpochMs = System.currentTimeMillis(),
                  )
                  persistLocked(_jobs.value.map { if (it.id == canceled.id) canceled else it })
                }
              }
            } catch (t: Throwable) {
              batchFailed++
              stateMutex.withLock {
                val cur = _jobs.value.firstOrNull { it.id == nextJob.id }
                if (cur != null && cur.status == SynthesisJobStatus.RUNNING) {
                  val failed = cur.copy(
                    status = SynthesisJobStatus.FAILED,
                    errorMessage = t.message ?: "Tạo giọng thất bại",
                    updatedAtEpochMs = System.currentTimeMillis(),
                  )
                  persistLocked(_jobs.value.map { if (it.id == failed.id) failed else it })
                }
              }
            } finally {
              activeRunningJobId = null
            }
          }
        } finally {
          if (batchDone > 0 || batchFailed > 0) {
            _lastBatchSummary.value = QueueSummaryEvent(completedCount = batchDone, failedCount = batchFailed)
          }
          onQueueActiveChanged(false)
        }
      }
    }
  }

  private suspend fun updateProgress(jobId: String, done: Int, total: Int) {
    stateMutex.withLock {
      val updated = _jobs.value.map { job ->
        if (job.id == jobId && job.status == SynthesisJobStatus.RUNNING) {
          job.copy(
            progressCompleted = done,
            progressTotal = total,
            updatedAtEpochMs = System.currentTimeMillis(),
          )
        } else {
          job
        }
      }
      persistLocked(updated)
    }
  }

  private fun persistLocked(list: List<SynthesisJob>) {
    _jobs.value = list
    runCatching { writeStore(list) }
  }

  private fun writeStore(list: List<SynthesisJob>) {
    storeFile.parentFile?.mkdirs()
    val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
    tmp.writeText(json.encodeToString(list))
    if (!tmp.renameTo(storeFile)) {
      storeFile.writeText(tmp.readText())
      tmp.delete()
    }
  }
}
