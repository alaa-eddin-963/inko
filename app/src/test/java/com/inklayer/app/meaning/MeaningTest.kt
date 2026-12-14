package com.inklayer.app.meaning

import com.inklayer.app.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class MeaningTest {
    @Test fun `short selections are words and sentences are not`() {
        assertTrue(Meaning.isWord("Entscheidung"))
        assertTrue(Meaning.isWord("auf jeden Fall"))
        assertFalse(Meaning.isWord("Ich habe heute keine Zeit"))
        assertFalse(Meaning.isWord(" "))
    }

    @Test fun `a known language wins over an unsure other guess`() {
        assertEquals("de", Meaning.pickLanguage(listOf("nl" to 0.5f, "de" to 0.3f, "en" to 0.1f)))
    }

    @Test fun `a very sure other language is kept`() {
        assertEquals("fr", Meaning.pickLanguage(listOf("fr" to 0.95f, "en" to 0.02f)))
    }

    @Test fun `undetermined text has no language`() {
        assertNull(Meaning.pickLanguage(listOf("und" to 1f)))
        assertNull(Meaning.pickLanguage(emptyList()))
    }

    @Test fun `only English words in English use the dictionary`() {
        assertEquals(MeaningWay.LOOK_UP, Meaning.wayFor("decision", "en", "en"))
        assertEquals(MeaningWay.ASK_AI, Meaning.wayFor("We had no time to talk about it", "en", "en"))
        assertEquals(MeaningWay.ASK_AI, Meaning.wayFor("Entscheidung", "de", "de"))
        assertEquals(MeaningWay.TRANSLATE, Meaning.wayFor("decision", "en", "ar"))
        assertEquals(MeaningWay.TRANSLATE, Meaning.wayFor("decision", null, "en"))
    }

    @Test fun `each text language keeps its own meaning language`() {
        val settings = AppSettings()
        assertEquals("en", settings.meaningLanguageFor("English"))
        assertEquals("ar", settings.meaningLanguageFor("German"))
        assertEquals("ar", settings.meaningLanguageFor("Other"))
        assertEquals("en", settings.meaningLanguageFor("Arabic"))
    }

    @Test fun `no translation is asked for within one language`() {
        for (text in listOf("decision", "We had no time to talk about it")) {
            assertFalse(Meaning.question(text, "English", "English").contains("translation"))
            assertTrue(Meaning.question(text, "English", "Arabic").contains("translation"))
        }
    }

    @Test fun `question survives the web address unchanged`() {
        val question = Meaning.question("Grüße & Küsse? قرار", "German", "Arabic")
        val url = Meaning.askUrl(question)
        assertEquals(question, URLDecoder.decode(url.substringAfter("&q="), "UTF-8"))
        assertFalse(url.substringAfter("&q=").contains("&"))
    }

    @Test fun `long text is shortened`() {
        val question = Meaning.question("wort ".repeat(1000), null, "Arabic")
        assertTrue(question.length < Meaning.MAX_QUESTION_TEXT + 200)
    }
}
