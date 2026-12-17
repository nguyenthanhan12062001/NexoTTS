package com.nexo.tts.core.nativetts

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Transcodes a local RIFF WAV file into an AAC-LC `.m4a` (MPEG-4 audio) container
 * using Android's built-in [MediaCodec] and [MediaMuxer].
 */
object WavToM4aConverter {
  private const val TIMEOUT_US = 10_000L

  fun convert(wavFile: File, outputM4aFile: File) {
    require(wavFile.isFile && wavFile.length() >= 44L) { "Tệp WAV nguồn không hợp lệ." }
    outputM4aFile.parentFile?.mkdirs()
    if (outputM4aFile.exists()) outputM4aFile.delete()

    RandomAccessFile(wavFile, "r").use { raf ->
      val header = parseWavHeader(raf)
      val sampleRate = header.sampleRate.coerceIn(8000, 48000)
      val channels = header.channels.coerceIn(1, 2)
      val bitrate = when {
        sampleRate >= 44100 -> if (channels == 2) 160_000 else 128_000
        else -> if (channels == 2) 128_000 else 96_000
      }

      val format = MediaFormat.createAudioFormat(
        MediaFormat.MIMETYPE_AUDIO_AAC,
        sampleRate,
        channels,
      ).apply {
        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32_768)
      }

      val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
      var muxer: MediaMuxer? = null
      var codecStarted = false
      var muxerStarted = false

      try {
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        codecStarted = true
        muxer = MediaMuxer(outputM4aFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        raf.seek(header.dataOffset)
        val frameBytes = (header.bitsPerSample / 8) * header.channels
        val totalFrames = header.dataSize / frameBytes
        var framesRead = 0L
        var inputDone = false
        var outputDone = false
        var trackIndex = -1
        val bufferInfo = MediaCodec.BufferInfo()
        val readBuf = ByteArray(4096 * frameBytes)

        while (!outputDone) {
          if (!inputDone) {
            val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
            if (inIdx >= 0) {
              val inBuf = codec.getInputBuffer(inIdx)!!
              inBuf.clear()
              val maxOutFrames = min(
                inBuf.remaining() / (2 * channels),
                (totalFrames - framesRead).toInt().coerceAtLeast(0),
              ).coerceAtMost(4096)

              if (maxOutFrames <= 0 || framesRead >= totalFrames) {
                val ptsUs = (framesRead * 1_000_000L) / sampleRate
                codec.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
              } else {
                val bytesNeeded = maxOutFrames * frameBytes
                raf.readFully(readBuf, 0, bytesNeeded)
                val ptsUs = (framesRead * 1_000_000L) / sampleRate
                val pcm16Bytes = convertToPcm16(
                  src = readBuf,
                  frameCount = maxOutFrames,
                  srcChannels = header.channels,
                  dstChannels = channels,
                  bitsPerSample = header.bitsPerSample,
                  isFloat = header.isFloat,
                )
                inBuf.put(pcm16Bytes)
                codec.queueInputBuffer(inIdx, 0, pcm16Bytes.size, ptsUs, 0)
                framesRead += maxOutFrames
              }
            }
          }

          var drain = true
          while (drain) {
            val outIdx = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
            when {
              outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> drain = false
              outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                if (!muxerStarted) {
                  trackIndex = muxer.addTrack(codec.outputFormat)
                  muxer.start()
                  muxerStarted = true
                }
              }
              outIdx >= 0 -> {
                val outBuf = codec.getOutputBuffer(outIdx)!!
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                  bufferInfo.size = 0
                }
                if (bufferInfo.size > 0 && muxerStarted) {
                  outBuf.position(bufferInfo.offset)
                  outBuf.limit(bufferInfo.offset + bufferInfo.size)
                  muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                }
                val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                codec.releaseOutputBuffer(outIdx, false)
                if (isEos) {
                  outputDone = true
                  drain = false
                }
              }
              else -> drain = false
            }
          }
        }
      } finally {
        runCatching { if (codecStarted) codec.stop() }
        runCatching { codec.release() }
        runCatching { if (muxerStarted) muxer?.stop() }
        runCatching { muxer?.release() }
      }
    }
  }

  private data class WavHeader(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val isFloat: Boolean,
    val dataOffset: Long,
    val dataSize: Long,
  )

  private fun parseWavHeader(raf: RandomAccessFile): WavHeader {
    val hdr12 = ByteArray(12)
    raf.readFully(hdr12)
    require(String(hdr12, 0, 4, Charsets.US_ASCII) == "RIFF" && String(hdr12, 8, 4, Charsets.US_ASCII) == "WAVE") {
      "Định dạng tệp không phải RIFF/WAVE."
    }
    var audioFormat = 1
    var channels = 1
    var sampleRate = 24000
    var bitsPerSample = 16
    var dataOffset = -1L
    var dataSize = 0L

    val chunkHdr = ByteArray(8)
    while (raf.filePointer + 8 <= raf.length()) {
      raf.readFully(chunkHdr)
      val id = String(chunkHdr, 0, 4, Charsets.US_ASCII)
      val size = ByteBuffer.wrap(chunkHdr, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
      when (id) {
        "fmt " -> {
          require(size >= 16L) { "Header WAV fmt không hợp lệ." }
          val fmt = ByteArray(size.toInt())
          raf.readFully(fmt)
          val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
          audioFormat = bb.short.toInt() and 0xFFFF
          channels = bb.short.toInt() and 0xFFFF
          sampleRate = bb.int
          bb.int
          bb.short
          bitsPerSample = bb.short.toInt() and 0xFFFF
        }
        "data" -> {
          dataOffset = raf.filePointer
          dataSize = min(size, raf.length() - dataOffset)
          break
        }
        else -> {
          val skip = size + (size and 1L)
          raf.seek(min(raf.length(), raf.filePointer + skip))
        }
      }
    }
    require(dataOffset >= 0 && dataSize > 0 && sampleRate > 0 && channels > 0) {
      "Không tìm thấy dữ liệu âm thanh trong tệp WAV."
    }
    val isFloat = audioFormat == 3 && bitsPerSample == 32
    val isPcm = audioFormat == 1 && (bitsPerSample == 16 || bitsPerSample == 24 || bitsPerSample == 32)
    require(isFloat || isPcm) { "Định dạng PCM WAV ($audioFormat / $bitsPerSample-bit) chưa được hỗ trợ chuyển M4A." }
    return WavHeader(sampleRate, channels, bitsPerSample, isFloat, dataOffset, dataSize)
  }

  private fun convertToPcm16(
    src: ByteArray,
    frameCount: Int,
    srcChannels: Int,
    dstChannels: Int,
    bitsPerSample: Int,
    isFloat: Boolean,
  ): ByteArray {
    if (!isFloat && bitsPerSample == 16 && srcChannels == dstChannels) {
      return src.copyOf(frameCount * srcChannels * 2)
    }
    val inBb = ByteBuffer.wrap(src).order(ByteOrder.LITTLE_ENDIAN)
    val out = ByteArray(frameCount * dstChannels * 2)
    val outBb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
    for (f in 0 until frameCount) {
      var ch0 = 0f
      var ch1 = 0f
      for (c in 0 until srcChannels) {
        val sample = when {
          isFloat -> inBb.float
          bitsPerSample == 16 -> inBb.short.toFloat() / 32768f
          bitsPerSample == 24 -> {
            val b0 = inBb.get().toInt() and 0xFF
            val b1 = inBb.get().toInt() and 0xFF
            val b2 = inBb.get().toInt()
            ((b2 shl 16) or (b1 shl 8) or b0).toFloat() / 8388608f
          }
          bitsPerSample == 32 -> (inBb.int.toDouble() / 2147483648.0).toFloat()
          else -> 0f
        }
        if (c == 0) ch0 = sample
        if (c == 1) ch1 = sample
      }
      if (dstChannels == 1) {
        val mono = if (srcChannels > 1) (ch0 + ch1) * 0.5f else ch0
        outBb.putShort((mono.coerceIn(-1f, 1f) * Short.MAX_VALUE).roundToInt().toShort())
      } else {
        outBb.putShort((ch0.coerceIn(-1f, 1f) * Short.MAX_VALUE).roundToInt().toShort())
        val right = if (srcChannels > 1) ch1 else ch0
        outBb.putShort((right.coerceIn(-1f, 1f) * Short.MAX_VALUE).roundToInt().toShort())
      }
    }
    return out
  }
}
