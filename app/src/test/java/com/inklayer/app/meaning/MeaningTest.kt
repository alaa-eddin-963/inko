package com.inklayer.app.meaning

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

    @Test fun `target never equals the source`() {
        assertEquals("ar", Meaning.targetFor("de", "ar"))
        assertEquals("en", Meaning.targetFor("ar", "ar"))
        assertEquals("de", Meaning.targetFor("en", "en"))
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
