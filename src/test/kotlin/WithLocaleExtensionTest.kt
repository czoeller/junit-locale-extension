package de.czoeller.junit.extension.locale

import java.util.Locale

import org.junit.jupiter.api.TestTemplate
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WithLocaleExtensionTest {

    @TestTemplate
    @WithLocale("de-DE", "en-US", "fr-FR", "ja-JP")
    fun `Locale getDefault() returns the locale for each run`(locale: String) {
        assertEquals(Locale.getDefault().toLanguageTag(), locale)
    }

    @TestTemplate
    @WithLocale
    fun `falls back to default locale when no tag is given`(localeTag: String) {
        assertEquals(Locale.getDefault().toLanguageTag(), localeTag)
    }

    @TestTemplate
    @WithLocale(" de-DE ")
    fun `trims provided language tags`(locale: Locale) {
        assertEquals("de", locale.language)
    }
}

@WithLocale("de-DE", "en-US")
class ClassLevelWithLocaleExtensionTest {

    @TestTemplate
    fun `class level annotation provides locales`(locale: Locale) {
        assertTrue(setOf("de", "en").contains(locale.language))
    }

    @TestTemplate
    @ValueSource(strings = ["testInput1", "testInput2"])
    fun `class level annotation provides locales and other parameter not interfered`(
        input1: String,
        @LocaleParameter locale: Locale,
        input2: String
    ) {
        assertTrue(setOf("de", "en").contains(locale.language))
        assertEquals("testInput1", input1)
        assertEquals("testInput2", input2)
    }
}
