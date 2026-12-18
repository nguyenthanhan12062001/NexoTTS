package com.nexo.tts.core.data

import com.nexo.tts.core.model.EngineType
import com.nexo.tts.core.model.SynthesisJob
import com.nexo.tts.core.model.SynthesisJobStatus
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SynthesisQueueManagerTest {
  @get:Rule
  val tempFolder = TemporaryFolder()

  private fun sampleJob(id: String, title: String, status: SynthesisJobStatus = SynthesisJobStatus.QUEUED) =
    SynthesisJob(
      id = id,
      title = title,
      text = "Hello $title",
      voiceId = "piper_vi_female",
      voiceName = "Vais1000",
      modelId = "piper-vi-vais1000-medium",
      engine = EngineType.PIPER,
      languageLabel = "Tiếng Việt",
      status = status,
    )

  @Test
  fun crashRecovery_convertsStaleRunningJobToPaused() {
    val store = File(tempFolder.root, "queue_recover.json")
    val json = Json { encodeDefaults = true }
    store.writeText(json.encodeToString(listOf(sampleJob("j1", "Part 1", SynthesisJobStatus.RUNNING))))

    val manager = SynthesisQueueManager(
      storeFile = store,
      runner = SynthesisJobRunner { _, _ -> QueueJobExecutionResult("lib1", 1000L) },
      dispatcher = Dispatchers.Unconfined,
    )

    val recovered = manager.jobs.value
    assertEquals(1, recovered.size)
    assertEquals(SynthesisJobStatus.PAUSED, recovered[0].status)
    assertTrue(!recovered[0].errorMessage.isNullOrBlank())
  }

  @Test
  fun sequentialExecution_failedJobDoesNotBlockNextJob() = runBlocking {
    val store = File(tempFolder.root, "queue_seq.json")
    val executedOrder = mutableListOf<String>()
    val manager = SynthesisQueueManager(
      storeFile = store,
      runner = SynthesisJobRunner { job, onProgress ->
        executedOrder += job.id
        onProgress(1, 2)
        if (job.id == "bad") error("Simulated failure")
        onProgress(2, 2)
        QueueJobExecutionResult("out_${job.id}", 1200L)
      },
      dispatcher = Dispatchers.Default,
    )

    manager.enqueueAll(listOf(sampleJob("bad", "Bad Job"), sampleJob("good", "Good Job")))

    var waited = 0
    while (waited < 40 && manager.jobs.value.any { !it.isTerminal }) {
      delay(50)
      waited++
    }

    val jobs = manager.jobs.value.associateBy { it.id }
    assertEquals(listOf("bad", "good"), executedOrder)
    assertEquals(SynthesisJobStatus.FAILED, jobs["bad"]?.status)
    assertEquals(SynthesisJobStatus.DONE, jobs["good"]?.status)
    assertEquals("out_good", jobs["good"]?.outputLibraryItemId)
  }

  @Test
  fun pauseRunningForTimeout_marksActiveJobPaused() = runBlocking {
    val store = File(tempFolder.root, "queue_timeout.json")
    val manager = SynthesisQueueManager(
      storeFile = store,
      runner = SynthesisJobRunner { _, _ ->
        delay(5_000)
        QueueJobExecutionResult("x", 100L)
      },
      dispatcher = Dispatchers.Default,
    )

    manager.enqueue(sampleJob("slow", "Long chapter"))
    var waited = 0
    while (waited < 40 && manager.jobs.value.firstOrNull()?.status != SynthesisJobStatus.RUNNING) {
      delay(25)
      waited++
    }
    manager.pauseActiveForTimeout("Paused by timeout")
    val state = manager.jobs.value.first()
    assertEquals(SynthesisJobStatus.PAUSED, state.status)
    assertEquals("Paused by timeout", state.errorMessage)
  }
}
