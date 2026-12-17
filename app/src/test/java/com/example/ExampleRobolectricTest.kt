package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `launch MainActivity and navigate primary screens without crashing`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("studio_text_input").assertExists()

    composeRule.onNodeWithTag("studio_settings_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_completion_sound_switch").performScrollTo().assertExists()
    composeRule.onNodeWithTag("settings_completion_sound_preview").performScrollTo().assertExists()
    composeRule.onNodeWithTag("settings_check_updates_button").performScrollTo().assertExists()

    composeRule.onNodeWithTag("settings_back_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("studio_text_input").assertExists()

    val context = ApplicationProvider.getApplicationContext<Context>()
    context.resources.openRawResourceFd(com.nexo.tts.core.ui.R.raw.nexo_completion_chime).use { fd ->
      assertTrue("Expected non-empty completion chime WAV", fd.length > 1000L)
    }
    val libraryLabel = context.getString(com.nexo.tts.core.ui.R.string.nav_library)
    composeRule.onNodeWithText(libraryLabel).performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_search_button").assertExists()
  }
}
