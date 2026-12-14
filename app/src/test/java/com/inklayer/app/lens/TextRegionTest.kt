package com.inklayer.app.lens

import com.inklayer.app.core.InkPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextRegionTest {
    private val slop = 20f

    // Two touching lines of 100px words, 40px high: "eins zwei drei" / "vier fünf sechs"
    private val words = listOf("eins", "zwei", "drei", "vier", "fünf", "sechs").mapIndexed { i, t ->
        val x = (i % 3) * 120f
        val y = (i / 3) * 40f
        ScreenWord(t, x, y, x + 100f, y + 40f)
    }

    private fun pick(vararg p: Pair<Float, Float>) =
        TextRegion.pick(p.map { InkPoint(it.first, it.second) }, words, slop).map { it.text }

    @Test fun `tap picks the word under the pen`() = assertEquals(listOf("zwei"), pick(170f to 20f, 172f to 21f))

    @Test fun `tap far from text picks nothing`() = assertTrue(pick(900f to 900f).isEmpty())

    @Test fun `circle picks the words inside`() =
        assertEquals(listOf("zwei", "drei"), pick(112f to -5f, 350f to -5f, 350f to 45f, 112f to 45f, 112f to 0f))

    @Test fun `circle over two lines keeps reading order`() =
        assertEquals(listOf("eins", "vier"), pick(-5f to 85f, -5f to -5f, 108f to -5f, 108f to 85f, 0f to 85f))

    @Test fun `underline just below a line means the line above it`() =
        assertEquals(listOf("eins", "zwei"), pick(0f to 43f, 120f to 44f, 222f to 43f))

    @Test fun `line through words picks them and ignores a grazed neighbour`() =
        assertEquals(listOf("vier", "fünf"), pick(5f to 60f, 250f to 62f))

    @Test fun `scribble on one word picks it`() =
        assertEquals(listOf("zwei"), pick(130f to 20f, 210f to 21f, 131f to 22f))

    @Test fun `hyphenated line ends are repaired`() {
        val split = listOf(ScreenWord("Entschei-", 300f, 0f, 400f, 40f), ScreenWord("dung", 0f, 40f, 60f, 80f))
        assertEquals("Entscheidung", TextRegion.join(split))
    }

    @Test fun `hyphen inside a line is kept`() {
        val same = listOf(ScreenWord("Vor-", 0f, 0f, 50f, 40f), ScreenWord("und", 60f, 0f, 90f, 40f))
        assertEquals("Vor- und", TextRegion.join(same))
    }

    @Test fun `punctuation goes from a single word but stays in a sentence`() {
        assertEquals("Haus", TextRegion.join(listOf(words[0].copy(text = "„Haus“,"))))
        assertEquals("قرار", TextRegion.join(listOf(words[0].copy(text = "قرار،"))))
        assertEquals("Das Haus.", TextRegion.join(listOf(words[0].copy(text = "Das"), words[1].copy(text = "Haus."))))
    }

    @Test fun `paragraphs are separated`() =
        assertEquals("eins\nvier", TextRegion.join(listOf(words[0], words[3].copy(paragraph = 1))))
}
