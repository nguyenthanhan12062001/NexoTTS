package com.nexo.tts.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRepositoryTest {
  private val repository = UpdateRepository()

  @Test
  fun `extracts owner and repo from various github urls`() {
    assertEquals("an/nexotts", repository.extractOwnerRepo("https://github.com/an/nexotts"))
    assertEquals("an/nexotts", repository.extractOwnerRepo("https://github.com/an/nexotts.git"))
    assertEquals("an/nexotts", repository.extractOwnerRepo("https://github.com/an/nexotts/"))
    assertEquals("an/nexotts", repository.extractOwnerRepo("an/nexotts"))
    assertNull(repository.extractOwnerRepo("not a repo url"))
  }

  @Test
  fun `extracts versionCode from release notes and compares semver`() {
    val notes = """
      ## NexoTTS v1.2.0
      - **Version Code**: 10200
      - **Minimum Supported**: 10000
    """.trimIndent()
    assertEquals(10200, repository.extractVersionCode(notes))
    assertTrue(repository.compareSemver("1.2.0", "1.1.9") > 0)
    assertEquals(0, repository.compareSemver("1.0.0", "1.0.0-beta.1"))
    assertTrue(repository.compareSemver("2.0.0", "1.99.99") > 0)
  }
}
