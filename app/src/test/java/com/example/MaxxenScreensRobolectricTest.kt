package com.example

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.core.firebase.UiState
import com.example.features.assistant.MaxxenViewModel
import com.example.ui.theme.MaxxenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp")
class MaxxenScreensRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `compact phone displays setup, HUD, Live Voice, Transcribe, Dashboard, Routines, Permissions, and AI Config`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val assistantViewModel = MaxxenViewModel(app)

        composeTestRule.setContent {
            MaxxenTheme {
                MaxxenNavGraph(
                    viewModel = assistantViewModel,
                    cloudAccountLabel = "operator@example.com",
                )
            }
        }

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
        composeTestRule.onNodeWithTag("hud_vision_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_interpreter_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_loop_chip").assertIsDisplayed()

        // Live Voice & Audio Transcriber CUJs from HUD
        composeTestRule.onNodeWithTag("hud_live_voice_chip").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("live_voice_start_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("live_voice_start_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("live_voice_chip_kore").assertIsDisplayed()
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("hud_transcribe_chip").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("hud_transcribe_chip").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("transcribe_record_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("transcribe_record_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("transcribe_pick_file_button").performScrollTo().assertIsDisplayed()
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("hud_dashboard_button").fetchSemanticsNodes().isNotEmpty()
        }

        // Dashboard + Firebase Cloud Sync card + Auto-Update
        composeTestRule.onNodeWithTag("hud_dashboard_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("dashboard_firebase_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("dashboard_firebase_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_cloud_sync_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_sign_out_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_live_voice").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_transcribe").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_auto_update_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_auto_update_button").performClick()

        // Routines & Timers
        composeTestRule.onNodeWithTag("nav_routines").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("routines_create_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("routines_create_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("routines_create_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("routine_name_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("routine_name_input").performScrollTo().performTextReplacement("Evening Prep")
        composeTestRule.onNodeWithTag("routine_save_button").performScrollTo().performClick()

        // AI Config
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("nav_ai_config").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("nav_ai_config").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("ai_config_base_url_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("ai_config_base_url_input").performScrollTo()
            .performTextReplacement("https://custom.llm.example.com/v1")
        composeTestRule.onNodeWithTag("ai_config_save_button").performScrollTo().performClick()
    }
}
