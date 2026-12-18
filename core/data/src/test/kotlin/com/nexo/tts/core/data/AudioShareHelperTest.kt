package com.nexo.tts.core.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioShareHelperTest {

  @Test
  fun resolveMimeType_mapsKnownExtensionsAccurately() {
    assertEquals("audio/mp4", AudioShareHelper.resolveMimeType("story.m4a"))
    assertEquals("audio/wav", AudioShareHelper.resolveMimeType("story.WAV"))
    assertEquals("audio/mpeg", AudioShareHelper.resolveMimeType("clip.mp3"))
    assertEquals("application/x-subrip", AudioShareHelper.resolveMimeType("subs.srt"))
    assertEquals("audio/*", AudioShareHelper.resolveMimeType("unknown.bin"))
  }

  @Test
  fun resolveCommonMimeType_handlesSingleMixedAudioAndSrtCombos() {
    assertEquals("audio/mp4", AudioShareHelper.resolveCommonMimeType(listOf(File("a.m4a"), File("b.m4a"))))
    assertEquals("audio/*", AudioShareHelper.resolveCommonMimeType(listOf(File("a.m4a"), File("b.wav"))))
    assertEquals("*/*", AudioShareHelper.resolveCommonMimeType(listOf(File("a.m4a"), File("a.srt"))))
  }

  @Test
  fun preparedPayload_triggersWarningOnlyAbove25Mb() {
    val small = PreparedSharePayload(files = listOf(File("a.m4a")), mimeType = "audio/mp4", totalBytes = 25L * 1024L * 1024L)
    assertFalse(small.exceedsSizeWarning)

    val large = PreparedSharePayload(files = listOf(File("a.wav")), mimeType = "audio/wav", totalBytes = 25L * 1024L * 1024L + 1L)
    assertTrue(large.exceedsSizeWarning)
  }
}
