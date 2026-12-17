package com.example

import android.content.Context
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
  fun `launch MainActivity and navigate 10-screen Creative Voice Studio without crashing`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("studio_text_input").assertExists()
    composeRule.onNodeWithTag("studio_generate_button").performScrollTo().assertExists()

    // Open Screen 03 Voice Picker from Studio voice row
    composeRule.onNodeWithTag("studio_voice_row").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("voice_picker_search").assertExists()
    composeRule.onNodeWithTag("voice_picker_back_button").performClick()
    composeRule.waitForIdle()

    // Switch to Screen 02 Library tab
    composeRule.onNodeWithTag("nav_tab_library").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_search_button").assertExists()

    // Switch to Screen 04 Models tab
    composeRule.onNodeWithTag("nav_tab_models").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("models_search_button").assertExists()
    composeRule.onNodeWithTag("models_import_local_button").assertExists()

    // Switch to Screen 05 Settings tab and verify expandable groups + Screen 10 About
    composeRule.onNodeWithTag("nav_tab_settings").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("settings_group_audio").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_completion_sound_switch").performScrollTo().assertExists()
    composeRule.onNodeWithTag("settings_completion_sound_preview").performScrollTo().assertExists()

    composeRule.onNodeWithTag("settings_group_updates").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_check_updates_button").performScrollTo().assertExists()

    composeRule.onNodeWithTag("settings_group_about").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("about_author_title")
      .assertExists()
      .assertTextContains("Nguyen Thanh An", substring = true)
    composeRule.onNodeWithTag("about_version_text")
      .assertExists()
      .assertTextContains(BuildConfig.VERSION_NAME, substring = true)
    composeRule.onNodeWithTag("about_back_button").performClick()
    composeRule.waitForIdle()

    // Return to Studio tab via bottom bar
    composeRule.onNodeWithTag("nav_tab_studio").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("studio_text_input").assertExists()

    val context = ApplicationProvider.getApplicationContext<Context>()
    context.resources.openRawResourceFd(com.nexo.tts.core.ui.R.raw.nexo_completion_chime).use { fd ->
      assertTrue("Expected non-empty completion chime WAV", fd.length > 1000L)
    }
  }
}
