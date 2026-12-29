package com.medassist.app

import com.medassist.app.ui.uiStringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityAndLocalizationTest {

    @Test
    fun defaultUserProfilePreservesWarmLightStandardEnglishLatinDefaults() {
        val profile = UserProfile()
        assertEquals(AppDisplayMode.DAYLIGHT_LIGHT, profile.displayMode)
        assertEquals(TextSizeScale.STANDARD, profile.textSize)
        assertEquals(1.0f, profile.textSize.scale, 1e-4f)
        assertEquals(AppLanguage.ENGLISH, profile.uiLanguage)
        assertTrue(profile.voiceEnabled)
        assertFalse(profile.chineseOcrEnabled)
    }

    @Test
    fun enumFromCodeRoundTripsAndFallsBackToDefaults() {
        for (mode in AppDisplayMode.entries) {
            assertEquals(mode, AppDisplayMode.fromCode(mode.code))
        }
        assertEquals(AppDisplayMode.DAYLIGHT_LIGHT, AppDisplayMode.fromCode("unknown"))
        assertEquals(AppDisplayMode.DAYLIGHT_LIGHT, AppDisplayMode.fromCode(null))

        for (size in TextSizeScale.entries) {
            assertEquals(size, TextSizeScale.fromCode(size.code))
        }
        assertEquals(TextSizeScale.STANDARD, TextSizeScale.fromCode("huge"))
        assertEquals(TextSizeScale.STANDARD, TextSizeScale.fromCode(null))
        assertTrue(TextSizeScale.LARGE.scale > TextSizeScale.STANDARD.scale)
        assertTrue(TextSizeScale.EXTRA_LARGE.scale > TextSizeScale.LARGE.scale)
    }

    @Test
    fun uiStringsProvideDistinctNonBlankTranslationsForAllFourLanguages() {
        val en = uiStringsFor(AppLanguage.ENGLISH)
        val zh = uiStringsFor(AppLanguage.MANDARIN)
        val ms = uiStringsFor(AppLanguage.MALAY)
        val ta = uiStringsFor(AppLanguage.TAMIL)

        for (s in listOf(en, zh, ms, ta)) {
            assertTrue(s.tabToday.isNotBlank())
            assertTrue(s.scanShort.isNotBlank())
            assertTrue(s.medicationAlarmHeader.isNotBlank())
            assertTrue(s.alreadyTookIt.isNotBlank())
            assertTrue(s.verifySet.isNotBlank())
            assertTrue(s.chooseVoiceAndDisplay.isNotBlank())
            assertTrue(s.alertsAndVoiceTitle.isNotBlank())
            assertTrue(s.voiceGuidanceTitle.isNotBlank())
            assertTrue(s.remindersNotifTitle.isNotBlank())
            assertTrue(s.fullScreenAlarmTitle.isNotBlank())
            assertTrue(s.settingsTitle.isNotBlank())
            assertTrue(s.displayAndAccessibility.isNotBlank())
            assertTrue(s.snooze10Min.isNotBlank())
        }
        assertNotEquals(en.scanShort, zh.scanShort)
        assertNotEquals(en.scanShort, ms.scanShort)
        assertNotEquals(en.scanShort, ta.scanShort)
        assertNotEquals(en.settingsTitle, zh.settingsTitle)
        assertNotEquals(en.settingsTitle, ms.settingsTitle)
        assertNotEquals(en.settingsTitle, ta.settingsTitle)
    }

    @Test
    fun guidedEnrollmentStringsAndVoicePromptsCoverAllFourLanguagesAndSteps() {
        val en = uiStringsFor(AppLanguage.ENGLISH)
        val zh = uiStringsFor(AppLanguage.MANDARIN)
        val ms = uiStringsFor(AppLanguage.MALAY)
        val ta = uiStringsFor(AppLanguage.TAMIL)

        for (s in listOf(en, zh, ms, ta)) {
            assertTrue(s.enrollStepFront.isNotBlank())
            assertTrue(s.enrollStepTilt.isNotBlank())
            assertTrue(s.enrollStepFlipBack.isNotBlank())
            assertTrue(s.enrollStepBackTilt.isNotBlank())
            assertTrue(s.enrollStepLight.isNotBlank())
            assertTrue(s.enrollFlipBanner.isNotBlank())
            assertTrue(s.enrollStartGuided.isNotBlank())
            assertTrue(s.enrollLearningAngle.isNotBlank())
        }
        assertNotEquals(en.enrollFlipBanner, zh.enrollFlipBanner)
        assertNotEquals(en.enrollFlipBanner, ms.enrollFlipBanner)
        assertNotEquals(en.enrollFlipBanner, ta.enrollFlipBanner)

        for (lang in AppLanguage.entries) {
            val prompts = (0..4).map { step -> VoicePhrases.enrollmentStepPrompt(lang, step, "Metformin") }
            assertTrue("All 5 step prompts must be non-blank for $lang", prompts.all { it.isNotBlank() && it.contains("Metformin") })
            assertEquals("Each guided enrollment step should give a distinct voice cue for $lang", 5, prompts.toSet().size)
        }
    }
}
