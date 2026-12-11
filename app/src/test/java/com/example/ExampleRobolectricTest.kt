package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp")
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name matches MAXXENVOICE`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("MAXXENVOICE", appName)
    }

    @Test
    fun `compact phone displays setup, adapts HUD orb and controls, and opens Dashboard`() {
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("setup_api_key_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("setup_api_key_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("setup_test_connection_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("setup_skip_button").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("setup_skip_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("hud_mic_fab").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("hud_waveform_orb").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_mic_fab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_text_input").assertIsDisplayed()

        composeTestRule.onNodeWithTag("hud_dashboard_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("nav_ai_config").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("nav_ai_config").performScrollTo().assertIsDisplayed()
    }
}
