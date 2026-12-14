package com.inklayer.app.meaning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EnglishDictionaryTest {
    @Test fun `marks around the word are removed`() {
        assertEquals("decision", EnglishDictionary.cleanWord(" “decision.” "))
        assertEquals("can't", EnglishDictionary.cleanWord("can’t,"))
        assertEquals("give up", EnglishDictionary.cleanWord("give\n up"))
        assertEquals("", EnglishDictionary.cleanWord("..."))
    }

    @Test fun `answer becomes a few short lines`() {
        val json = """[
            {"word":"run","phonetic":"/ɹʌn/","meanings":[
              {"partOfSpeech":"verb","definitions":[
                {"definition":"To move swiftly.","example":"Run!"},{"definition":"To flow."},{"definition":"To sail."}]}]},
            {"word":"run","meanings":[
              {"partOfSpeech":"noun","definitions":[{"definition":"Act of running."}]},
              {"partOfSpeech":"verb","definitions":[{"definition":"To manage."}]}]}]"""
        assertEquals(
            "/ɹʌn/\n• (verb) To move swiftly. Example: “Run!”\n• (verb) To flow.\n• (noun) Act of running.",
            EnglishDictionary.format(json)
        )
    }

    @Test fun `unexpected answers give nothing`() {
        assertNull(EnglishDictionary.format("""{"title":"No Definitions Found"}"""))
        assertNull(EnglishDictionary.format("<html>"))
        assertNull(EnglishDictionary.format("[]"))
    }
}
