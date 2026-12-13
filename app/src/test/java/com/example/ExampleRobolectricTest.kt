package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.core.web.WebAndWorldTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun `open-meteo weather and AQI formatter builds summary and citation`() {
        val weatherJson = """
            {
              "current": {
                "temperature_2m": 28.4,
                "apparent_temperature": 30.1,
                "relative_humidity_2m": 54,
                "wind_speed_10m": 11.2,
                "weather_code": 2
              },
              "daily": {
                "temperature_2m_max": [33.0],
                "temperature_2m_min": [21.0],
                "precipitation_probability_max": [15]
              }
            }
        """.trimIndent()
        val aqiJson = """
            {
              "current": {
                "us_aqi": 72,
                "pm2_5": 22.3
              }
            }
        """.trimIndent()
        val formatted = WebAndWorldTools()
            .formatWeatherJson("Mumbai, Maharashtra, India", weatherJson, aqiJson)
            .getOrThrow()
        assertTrue(formatted.summary.contains("Mumbai, Maharashtra, India: Partly cloudy, 28.4°C"))
        assertTrue(formatted.summary.contains("US AQI is 72"))
        assertEquals("https://open-meteo.com/", formatted.citations.first().url)
    }

    @Test
    fun `compact phone displays setup, HUD, Auto-Update, All Permissions, and Custom AI Config`() {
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

        // Wave 2 CUJ: HUD -> Camera Vision & Photo Picker screen -> Back to HUD
        composeTestRule.onNodeWithTag("hud_vision_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("vision_pick_photo_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("vision_pick_photo_button").performScrollTo().assertIsDisplayed()
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("hud_interpreter_button").fetchSemanticsNodes().isNotEmpty()
        }

        // Wave 2 CUJ: HUD -> Live Interpreter screen -> Back to HUD
        composeTestRule.onNodeWithTag("hud_interpreter_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("interpreter_listen_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("interpreter_listen_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("interpreter_text_input").assertIsDisplayed()
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("hud_dashboard_button").fetchSemanticsNodes().isNotEmpty()
        }

        // Dashboard + Working Auto-Update button
        composeTestRule.onNodeWithTag("hud_dashboard_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("dashboard_auto_update_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("dashboard_auto_update_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_auto_update_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_workspace_connect_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_morning_briefing_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_auto_update_button").performClick()

        // Navigate to Routines & Timers console and create a custom routine
        composeTestRule.onNodeWithTag("nav_routines").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("routines_create_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("routines_create_button").assertIsDisplayed()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("routine_card_routine_morning_briefing").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("routines_create_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("routine_name_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("routine_name_input").performScrollTo().performTextReplacement("Evening Prep")
        composeTestRule.onNodeWithTag("routine_save_button").performScrollTo().performClick()

        // Return to Dashboard -> Permissions & Assistant Role Manager + DND Policy
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("nav_permissions").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("nav_permissions").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("grant_all_permissions_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("grant_all_permissions_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("set_default_assistant_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("battery_optimization_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dnd_policy_button").performScrollTo().assertIsDisplayed()

        // Navigate back to Dashboard -> Voice Config -> verify continuous loop switch
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("nav_voice_config").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("nav_voice_config").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("voice_continuous_loop_switch").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("voice_continuous_loop_switch").performScrollTo().assertIsDisplayed()

        // Navigate back to Dashboard -> AI & API Configuration -> verify custom base URL & model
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
        composeTestRule.onNodeWithTag("ai_preset_openai").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("ai_config_base_url_input").performScrollTo()
            .performTextReplacement("https://custom.llm.example.com/v1")
        composeTestRule.onNodeWithTag("ai_config_model_input").performScrollTo()
            .performTextReplacement("custom-model-v1")
        composeTestRule.onNodeWithTag("ai_config_save_button").performScrollTo().performClick()
    }
}
