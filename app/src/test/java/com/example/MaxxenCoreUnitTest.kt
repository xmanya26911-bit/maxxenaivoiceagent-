package com.example

import com.example.core.ai.HindiHinglishNormalizer
import com.example.core.automation.ActionSafetyLevel
import com.example.core.automation.ActionSafetyPolicy
import com.example.core.security.SensitiveDataFilter
import com.example.core.wakeword.WakePhrase
import com.example.core.wakeword.WakeWordMatcher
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
        assertEquals(ActionSafetyLevel.LEVEL_2_CONFIRM, ActionSafetyPolicy.classifyTool("compose_message"))
        assertEquals(ActionSafetyLevel.LEVEL_2_CONFIRM, ActionSafetyPolicy.classifyTool("place_call"))

        assertNotNull(ActionSafetyPolicy.isRestrictedIntent("transfer money via UPI pin"))
        assertNotNull(ActionSafetyPolicy.isRestrictedIntent("wipe phone and factory reset"))
        assertNull(ActionSafetyPolicy.isRestrictedIntent("Open YouTube and set volume to 50"))
    }

    @Test
    fun `sensitive data filter redacts bearer tokens and otp credentials`() {
        val sample = "Authorization: Bearer sk_live_1234567890abcdef OTP: 482910"
        assertTrue(SensitiveDataFilter.containsSensitiveCredential(sample))
        val redacted = SensitiveDataFilter.redact(sample)
        assertFalse(redacted.contains("sk_live_1234567890abcdef"))
        assertFalse(redacted.contains("482910"))
    }
}
