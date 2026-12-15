package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.core.ai.GeminiAudioTranscriber
import com.example.core.firebase.toSafeFirestoreId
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
    fun `app name matches MAXXENVOICE and firestore config exists`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val databaseId = context.getString(R.string.firestore_database_id)
        assertEquals("MAXXENVOICE", appName)
        assertTrue(databaseId.isNotBlank())
    }

    @Test
    fun `toSafeFirestoreId sanitizes keys for security rules regex`() {
        assertEquals("preferred_city", toSafeFirestoreId("preferred city!"))
        assertTrue(toSafeFirestoreId("   ").startsWith("item_"))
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
    fun `gemini audio transcription structured JSON parses cleanly`() {
        val raw = """
            {
              "detectedLanguage": "English & Hinglish",
              "summary": "Quick team standup covering release checks.",
              "verbatimTranscript": "Let's finalize the Android release build today.",
              "segments": ["[00:00] Speaker 1: Let's finalize the Android release build today."],
              "actionItems": ["Run release smoke checks"]
            }
        """.trimIndent()
        val parsed = GeminiAudioTranscriber.parseTranscriptionJson("standup.m4a", raw)
        assertEquals("English & Hinglish", parsed.detectedLanguage)
        assertEquals("Let's finalize the Android release build today.", parsed.verbatimTranscript)
        assertEquals(1, parsed.segments.size)
        assertEquals("Run release smoke checks", parsed.actionItems.first())
    }

    @Test
    fun `unauthenticated cold start renders AuthScreen gate with Google Sign-In button`() {
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("auth_screen_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("auth_screen_title").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
    }
}
