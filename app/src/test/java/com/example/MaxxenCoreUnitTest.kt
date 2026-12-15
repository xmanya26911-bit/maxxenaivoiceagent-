package com.example

import com.example.core.ai.AiEndpointResolver
import com.example.core.ai.GeminiAudioTranscriber
import com.example.core.ai.HindiHinglishNormalizer
import com.example.core.audio.WavAudioRecorder
import com.example.core.automation.ActionSafetyLevel
import com.example.core.automation.ActionSafetyPolicy
import com.example.core.automation.RoutineStepCodec
import com.example.core.automation.RoutineStepSpec
import com.example.core.security.SensitiveDataFilter
import com.example.core.update.UpdateManifestParser
import com.example.core.wakeword.WakePhrase
import com.example.core.wakeword.WakeWordMatcher
import com.example.core.web.PublicUrlValidator
import com.example.core.web.SafeMathEvaluator
import com.example.core.web.WebAndWorldTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MaxxenCoreUnitTest {

    @Test
    fun `hinglish commands normalize cleanly to English intents`() {
        val openYt = HindiHinglishNormalizer.normalize("MAXXEN, YouTube kholo")
        assertEquals("Open YouTube.", openYt.normalizedText)
        assertEquals("hinglish", openYt.detectedLanguage)

        val torchOn = HindiHinglishNormalizer.normalize("flashlight on karo")
        assertEquals("Turn on flashlight.", torchOn.normalizedText)

        val battery = HindiHinglishNormalizer.normalize("battery kitni hai")
        assertEquals("What is my current battery percentage and charging status?", battery.normalizedText)

        val hindiFlashlight = HindiHinglishNormalizer.normalize("फ्लैशलाइट चालू करो")
        assertEquals("hi", hindiFlashlight.detectedLanguage)
        assertTrue(hindiFlashlight.normalizedText.contains("flashlight", ignoreCase = true))
    }

    @Test
    fun `wake word matcher detects MAXXEN and HELLO AI with trailing commands`() {
        val res1 = WakeWordMatcher.matchTranscript("Maxxen open YouTube")
        assertTrue(res1.detected)
        assertEquals(WakePhrase.MAXXEN, res1.phrase)
        assertEquals("open YouTube", res1.trailingCommand)

        val res2 = WakeWordMatcher.matchTranscript("Hello AI what is the time")
        assertTrue(res2.detected)
        assertEquals(WakePhrase.HELLO_AI, res2.phrase)
        assertEquals("what is the time", res2.trailingCommand)

        val res3 = WakeWordMatcher.matchTranscript("Open Chrome browser")
        assertFalse(res3.detected)
    }

    @Test
    fun `action safety policy classifies levels and blocks restricted intents`() {
        assertEquals(ActionSafetyLevel.LEVEL_1_SAFE, ActionSafetyPolicy.classifyTool("open_app"))
        assertEquals(ActionSafetyLevel.LEVEL_1_SAFE, ActionSafetyPolicy.classifyTool("set_flashlight"))
        assertEquals(ActionSafetyLevel.LEVEL_1_SAFE, ActionSafetyPolicy.classifyTool("set_alarm"))
        assertEquals(ActionSafetyLevel.LEVEL_1_SAFE, ActionSafetyPolicy.classifyTool("set_timer"))
        assertEquals(ActionSafetyLevel.LEVEL_1_SAFE, ActionSafetyPolicy.classifyTool("generate_morning_briefing"))
        assertEquals(ActionSafetyLevel.LEVEL_1_SAFE, ActionSafetyPolicy.classifyTool("web_search"))
        assertEquals(ActionSafetyLevel.LEVEL_1_SAFE, ActionSafetyPolicy.classifyTool("get_weather_forecast"))
        assertEquals(ActionSafetyLevel.LEVEL_1_SAFE, ActionSafetyPolicy.classifyTool("set_dnd_mode"))
        assertEquals(ActionSafetyLevel.LEVEL_2_CONFIRM, ActionSafetyPolicy.classifyTool("compose_message"))
        assertEquals(ActionSafetyLevel.LEVEL_2_CONFIRM, ActionSafetyPolicy.classifyTool("place_call"))
        assertEquals(ActionSafetyLevel.LEVEL_2_CONFIRM, ActionSafetyPolicy.classifyTool("create_calendar_event"))
        assertEquals(ActionSafetyLevel.LEVEL_2_CONFIRM, ActionSafetyPolicy.classifyTool("send_email"))

        assertNotNull(ActionSafetyPolicy.isRestrictedIntent("transfer money via UPI pin"))
        assertNotNull(ActionSafetyPolicy.isRestrictedIntent("wipe phone and factory reset"))
        assertNull(ActionSafetyPolicy.isRestrictedIntent("Open YouTube and set volume to 50"))
    }

    @Test
    fun `sensitive data filter redacts bearer tokens, google api keys, and otp credentials`() {
        val sample = "Authorization: Bearer sk_live_1234567890abcdef key=AIzaSyExampleKey1234567890_TestKey OTP: 482910"
        assertTrue(SensitiveDataFilter.containsSensitiveCredential(sample))
        val redacted = SensitiveDataFilter.redact(sample)
        assertFalse(redacted.contains("sk_live_1234567890abcdef"))
        assertFalse(redacted.contains("AIzaSyExampleKey1234567890_TestKey"))
        assertFalse(redacted.contains("482910"))
    }

    @Test
    fun `custom AI base URL resolver handles custom hosts, chat suffixes, local Ollama, and rejects insecure schemes`() {
        val openRouter = AiEndpointResolver.resolve("https://openrouter.ai/api/v1/").getOrThrow()
        assertEquals("https://openrouter.ai/api/v1/chat/completions", openRouter.chatCompletionsUrl)
        assertEquals("https://openrouter.ai/api/v1/models", openRouter.modelsUrl)
        assertFalse(openRouter.isDefaultBluesMinds)

        val directChatUrl = AiEndpointResolver.resolve("https://proxy.example.com/v1/chat/completions").getOrThrow()
        assertEquals("https://proxy.example.com/v1/chat/completions", directChatUrl.chatCompletionsUrl)
        assertEquals("https://proxy.example.com/v1/models", directChatUrl.modelsUrl)

        val localOllama = AiEndpointResolver.resolve("http://10.0.2.2:11434/v1").getOrThrow()
        assertTrue(localOllama.isLocalHost)
        assertEquals("http://10.0.2.2:11434/v1/chat/completions", localOllama.chatCompletionsUrl)

        assertTrue(AiEndpointResolver.resolve("http://api.public-remote.com/v1").isFailure)
        assertTrue(AiEndpointResolver.resolve("javascript:alert(1)").isFailure)
    }

    @Test
    fun `update manifest parser validates https urls and compares versions accurately`() {
        assertTrue(UpdateManifestParser.validateHttpsUrl("https://example.com/latest.json").isSuccess)
        assertTrue(UpdateManifestParser.validateHttpsUrl("http://example.com/latest.json").isFailure)

        val manifestJson = """
            {
              "versionCode": 3,
              "versionName": "1.2.0",
              "releaseNotes": "Improved background assistant",
              "updateUrl": "https://example.com/releases/1.2.0"
            }
        """.trimIndent()
        val parsed = UpdateManifestParser.parseAndCompare(
            jsonBody = manifestJson,
            currentVersionCode = 1,
            currentVersionName = "1.0",
            fallbackStoreUrl = "https://play.google.com/store/apps/details?id=com.aistudio.maxxenvoice.vxmpqr",
        ).getOrThrow()
        assertTrue(parsed.isNewerThanCurrent)
        assertEquals(3, parsed.latestVersionCode)
        assertEquals("1.2.0", parsed.latestVersionName)

        val githubJson = """
            {
              "tag_name": "v1.0.0",
              "body": "Initial release",
              "html_url": "https://github.com/example/maxxenvoice/releases/tag/v1.0.0"
            }
        """.trimIndent()
        val sameVersion = UpdateManifestParser.parseAndCompare(
            jsonBody = githubJson,
            currentVersionCode = 1,
            currentVersionName = "1.0",
            fallbackStoreUrl = "https://play.google.com/store/apps/details?id=com.aistudio.maxxenvoice.vxmpqr",
        ).getOrThrow()
        assertFalse(sameVersion.isNewerThanCurrent)
    }

    @Test
    fun `wave 1 hinglish alarms, timers, briefings, and routine step codec work cleanly`() {
        val alarm = HindiHinglishNormalizer.normalize("subah 6:30 baje alarm lagao")
        assertEquals("Set an alarm for 6:30 AM.", alarm.normalizedText)

        val timer = HindiHinglishNormalizer.normalize("10 minute ka timer lagao")
        assertEquals("Start a timer for 10 minutes.", timer.normalizedText)

        val briefing = HindiHinglishNormalizer.normalize("subah ki briefing sunao")
        assertEquals("Give me my morning briefing.", briefing.normalizedText)

        val calendar = HindiHinglishNormalizer.normalize("aaj ka schedule dikhao")
        assertEquals("Show my upcoming Google Calendar events.", calendar.normalizedText)

        val steps = listOf(
            RoutineStepSpec("Morning Briefing", "generate_morning_briefing", "{}"),
            RoutineStepSpec("Focus Timer", "set_timer", """{"duration_seconds":1500}"""),
        )
        val encoded = RoutineStepCodec.encode(steps)
        val decoded = RoutineStepCodec.decode(encoded)
        assertEquals(2, decoded.size)
        assertEquals("generate_morning_briefing", decoded[0].toolName)
        assertEquals("Focus Timer", decoded[1].label)
    }

    @Test
    fun `wave 2 safe math evaluator handles arithmetic, percentages, unit conversions, and rejects div zero`() {
        assertEquals("(12 + 8) * 3.5 = 70", SafeMathEvaluator.evaluate("(12 + 8) * 3.5").getOrThrow())
        assertEquals("18% of 2450 = 441", SafeMathEvaluator.evaluate("18% of 2450").getOrThrow())
        assertEquals("10 km = 6.2137 mi", SafeMathEvaluator.evaluate("10 km to miles").getOrThrow())
        assertEquals("100 c = 212 f", SafeMathEvaluator.evaluate("100 c in f").getOrThrow())
        assertTrue(SafeMathEvaluator.evaluate("15 / 0").isFailure)
        assertTrue(SafeMathEvaluator.evaluate("2 +").isFailure)
    }

    @Test
    fun `wave 2 public url validator blocks local and private SSRF targets`() {
        assertTrue(PublicUrlValidator.validateHttpsUrl("https://open-meteo.com/en/docs").isSuccess)
        assertTrue(PublicUrlValidator.validateHttpsUrl("http://open-meteo.com/").isFailure)
        assertTrue(PublicUrlValidator.validateHttpsUrl("https://localhost/admin").isFailure)
        assertTrue(PublicUrlValidator.validateHttpsUrl("https://127.0.0.1:8080/secret").isFailure)
        assertTrue(PublicUrlValidator.validateHttpsUrl("https://192.168.1.10/router").isFailure)
        assertTrue(PublicUrlValidator.validateHttpsUrl("https://169.254.169.254/latest/meta-data/").isFailure)
        assertTrue(PublicUrlValidator.validateHttpsUrl("https://10.0.0.1/internal").isFailure)
    }

    @Test
    fun `wave 2 html stripper and hinglish world queries work cleanly`() {
        val tools = WebAndWorldTools()
        val stripped = tools.stripHtml("<html><script>alert(1)</script><body><h1>Hello &amp; Welcome</h1></body></html>")
        assertEquals("Hello & Welcome", stripped)

        val weatherNorm = HindiHinglishNormalizer.normalize("Mumbai ka mausam kaisa hai")
        assertEquals("Get the live weather forecast and air quality for Mumbai.", weatherNorm.normalizedText)

        val dndOn = HindiHinglishNormalizer.normalize("dnd on karo")
        assertEquals("Turn on Do Not Disturb mode.", dndOn.normalizedText)

        val navMaps = HindiHinglishNormalizer.normalize("India Gate ka rasta dikhao")
        assertEquals("Navigate in Maps to India Gate.", navMaps.normalizedText)

        val webNorm = HindiHinglishNormalizer.normalize("Android 16 news search karo")
        assertEquals("Search the web for Android 16 news.", webNorm.normalizedText)
    }

    @Test
    fun `wav audio encoder writes valid RIFF WAVE header and audio mime inference handles common formats`() {
        val pcm = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val wav = WavAudioRecorder.encodePcmToWav(pcm, sampleRate = 16_000, channels = 1, bitsPerSample = 16)
        assertEquals(52, wav.size)
        assertEquals("RIFF", String(wav.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals("WAVE", String(wav.copyOfRange(8, 12), Charsets.US_ASCII))
        assertEquals("data", String(wav.copyOfRange(36, 40), Charsets.US_ASCII))

        assertEquals("audio/mpeg", GeminiAudioTranscriber.inferAudioMimeType(null, "meeting_notes.mp3"))
        assertEquals("audio/mp4", GeminiAudioTranscriber.inferAudioMimeType(null, "voice_memo.m4a"))
        assertEquals("audio/ogg", GeminiAudioTranscriber.inferAudioMimeType("audio/ogg", "clip.ogg"))
        assertEquals("audio/wav", GeminiAudioTranscriber.inferAudioMimeType("application/octet-stream", "note.wav"))
    }
}
