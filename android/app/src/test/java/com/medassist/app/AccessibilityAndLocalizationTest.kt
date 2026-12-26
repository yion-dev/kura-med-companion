package com.medassist.app

import com.medassist.app.ui.uiStringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityAndLocalizationTest {

    @Test
    fun defaultUserProfilePreservesObsidianStandardEnglishLatinDefaults() {
        val profile = UserProfile()
        assertEquals(AppDisplayMode.OBSIDIAN_DARK, profile.displayMode)
        assertEquals(TextSizeScale.STANDARD, profile.textSize)
        assertEquals(1.0f, profile.textSize.scale, 1e-4f)
        assertEquals(AppLanguage.ENGLISH, profile.uiLanguage)
        assertFalse(profile.chineseOcrEnabled)
    }

    @Test
    fun enumFromCodeRoundTripsAndFallsBackToDefaults() {
        for (mode in AppDisplayMode.entries) {
            assertEquals(mode, AppDisplayMode.fromCode(mode.code))
        }
        assertEquals(AppDisplayMode.OBSIDIAN_DARK, AppDisplayMode.fromCode("unknown"))
        assertEquals(AppDisplayMode.OBSIDIAN_DARK, AppDisplayMode.fromCode(null))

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
}
