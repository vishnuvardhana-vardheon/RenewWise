package com.vardheon.renewwise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationTest {
    private val placeholder = Regex("%\\d?\\$?[sd]")

    @Test
    fun everyLanguageHasTheSameKeys() {
        val base = HI.keys
        for ((lang, map) in TRANSLATIONS) assertEquals("keys differ for $lang", base, map.keys)
    }

    @Test
    fun placeholdersSurviveTranslation() {
        for ((lang, map) in TRANSLATIONS) for ((k, v) in map) {
            assertEquals("$lang: $k", placeholder.findAll(k).map { it.value }.sorted().toList(), placeholder.findAll(v).map { it.value }.sorted().toList())
            assertTrue("$lang: empty for $k", v.isNotBlank())
        }
    }
}
