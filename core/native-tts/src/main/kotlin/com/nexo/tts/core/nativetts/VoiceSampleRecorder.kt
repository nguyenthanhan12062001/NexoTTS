package com.nexo.tts.core.nativetts

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class VoiceRecorderState(
  val isRecording: Boolean = false,
  val elapsedMs: Long = 0L,
  val amplitude: Float = 0f,
  val errorMessage: String? = null,
)

/**
 * Lightweight 16-bit mono 24 kHz PCM microphone recorder that writes standard RIFF WAV files
 * suitable for immediate VieNeu Voice Cloning enrollment, preview, and trimming.
 */
class VoiceSampleRecorder {
  companion object {
    const val SAMPLE_RATE_HZ = 24_000
    const val MAX_RECORDING_MS = 30_000L
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mainHandler = Handler(Looper.getMainLooper())
  private val _state = MutableStateFlow(VoiceRecorderState())
  val state: StateFlow<VoiceRecorderState> = _state.asStateFlow()

  private val stopRequested = AtomicBoolean(false)
  private var recordJob: Job? = null
  private var currentOutputFile: File? = null

  @SuppressLint("MissingPermission")
  fun startRecording(
    context: Context,
    outputFile: File,
    onCompleted: (File) -> Unit,
    onError: (String) -> Unit,
  ) {
    if (_state.value.isRecording) return
    val hasPermission = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED
    if (!hasPermission) {
      val msg = "Cần quyền Micro để thu âm giọng mẫu."
      _state.value = VoiceRecorderState(errorMessage = msg)
      mainHandler.post { onError(msg) }
      return
    }

    stopRequested.set(false)
    currentOutputFile = outputFile
    _state.value = VoiceRecorderState(isRecording = true, elapsedMs = 0L, amplitude = 0f)

    recordJob = scope.launch {
      val minBuf = AudioRecord.getMinBufferSize(
        SAMPLE_RATE_HZ,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      ).coerceAtLeast(4096)

      var audioRecord: AudioRecord? = null
      val writer = WavFileWriter(outputFile)
      var totalSamples = 0L

      try {
        audioRecord = AudioRecord(
          MediaRecorder.AudioSource.VOICE_RECOGNITION,
          SAMPLE_RATE_HZ,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          minBuf * 2,
        )
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
          audioRecord.release()
          audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2,
          )
        }
        check(audioRecord.state == AudioRecord.STATE_INITIALIZED) {
          "Không thể khởi tạo micro trên thiết bị này."
        }

        audioRecord.startRecording()
        val shortBuf = ShortArray(minBuf / 2)
        val startMs = System.currentTimeMillis()

        while (isActive && !stopRequested.get()) {
          val read = audioRecord.read(shortBuf, 0, shortBuf.size)
          if (read > 0) {
            val floats = FloatArray(read)
            var sumSq = 0.0
            for (i in 0 until read) {
              val f = (shortBuf[i] / 32768f).coerceIn(-1f, 1f)
              floats[i] = f
              sumSq += f * f
            }
            writer.appendFloatSamples(floats, SAMPLE_RATE_HZ)
            totalSamples += read
            val rms = sqrt(sumSq / read).toFloat()
            val level = (abs(rms) * 4.5f).coerceIn(0f, 1f)
            val elapsed = System.currentTimeMillis() - startMs
            _state.value = VoiceRecorderState(
              isRecording = true,
              elapsedMs = elapsed,
              amplitude = level,
            )
            if (elapsed >= MAX_RECORDING_MS) {
              break
            }
          } else if (read < 0) {
            break
          }
        }

        runCatching { audioRecord.stop() }
        runCatching { audioRecord.release() }
        audioRecord = null

        if (totalSamples < SAMPLE_RATE_HZ / 2) {
          writer.abortAndDelete()
          val msg = "Bản thu quá ngắn (< 0.5 giây). Hãy thử thu lại dài hơn."
          _state.value = VoiceRecorderState(errorMessage = msg)
          mainHandler.post { onError(msg) }
        } else {
          writer.finish(SAMPLE_RATE_HZ)
          _state.value = VoiceRecorderState(isRecording = false)
          mainHandler.post { onCompleted(outputFile) }
        }
      } catch (t: Throwable) {
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        writer.abortAndDelete()
        val msg = t.message?.ifBlank { null } ?: "Lỗi khi thu âm từ micro."
        _state.value = VoiceRecorderState(isRecording = false, errorMessage = msg)
        mainHandler.post { onError(msg) }
      }
    }
  }

  fun stopRecording() {
    stopRequested.set(true)
  }

  fun cancelAndRelease() {
    stopRequested.set(true)
    recordJob?.cancel()
    recordJob = null
    _state.value = VoiceRecorderState()
  }
}
