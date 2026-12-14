package com.inklayer.app.lens

import com.inklayer.app.core.InkPoint
import com.inklayer.app.drawing.DrawingEngine
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

/** One word on the screen, in screen pixels. Words are kept in reading order. */
data class ScreenWord(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    /** Words of different paragraphs are joined with a line break. */
    val paragraph: Int = 0
) {
    val width get() = right - left
    val height get() = bottom - top
}

/** Works out which words a pen mark means. No Android classes, so it runs in JVM tests. */
object TextRegion {

    fun isTap(path: List<InkPoint>, slop: Float): Boolean =
        path.maxOf { it.x } - path.minOf { it.x } < slop && path.maxOf { it.y } - path.minOf { it.y } < slop

    /** Tap = that word; closed loop = the words inside; open line = the words it runs through or under. */
    fun pick(path: List<InkPoint>, words: List<ScreenWord>, slop: Float): List<ScreenWord> {
        if (path.isEmpty() || words.isEmpty()) return emptyList()
        if (isTap(path, slop)) return listOfNotNull(wordAt(path.first(), words, slop))
        // A tight or scribbled loop may contain no word centre; then treat it as a line.
        if (isLoop(path)) inside(path, words).let { if (it.isNotEmpty()) return it }
        return alongLine(path, words)
    }

    private fun wordAt(p: InkPoint, words: List<ScreenWord>, slop: Float): ScreenWord? {
        fun distance(w: ScreenWord) = hypot(
            max(0f, max(w.left - p.x, p.x - w.right)),
            max(0f, max(w.top - p.y, p.y - w.bottom))
        )
        return words.minByOrNull(::distance)?.takeIf { distance(it) <= slop }
    }

    private fun isLoop(path: List<InkPoint>): Boolean {
        val length = path.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }.sum()
        return hypot(path.last().x - path.first().x, path.last().y - path.first().y) < length * 0.35f
    }

    private fun inside(path: List<InkPoint>, words: List<ScreenWord>): List<ScreenWord> = words.filter { w ->
        val y = (w.top + w.bottom) / 2f
        listOf(0.2f, 0.5f, 0.8f).count { DrawingEngine.pointInPolygon(w.left + w.width * it, y, path) } >= 2
    }

    private fun alongLine(path: List<InkPoint>, words: List<ScreenWord>): List<ScreenWord> {
        val from = FloatArray(words.size) { Float.MAX_VALUE }
        val to = FloatArray(words.size) { -Float.MAX_VALUE }
        fun visit(x: Float, y: Float) {
            fun hit(above: Float, below: Float) = words.indexOfFirst { w ->
                x in w.left..w.right && y >= w.top + w.height * above && y <= w.bottom + w.height * below
            }
            // Underlines sit at the very top of the next line, so each word reaches a bit lower.
            val i = hit(0.2f, 0.2f).takeIf { it >= 0 } ?: hit(0.2f, 0.6f)
            if (i >= 0) {
                from[i] = minOf(from[i], x)
                to[i] = maxOf(to[i], x)
            }
        }
        path.zipWithNext { a, b ->
            val steps = ceil(max(abs(b.x - a.x), abs(b.y - a.y)) / STEP).toInt().coerceIn(1, MAX_STEPS)
            for (s in 0..steps) visit(a.x + (b.x - a.x) * s / steps, a.y + (b.y - a.y) * s / steps)
        }
        val covered = words.indices.filter { to[it] >= from[it] }
        // Words only grazed at the ends of the line are not meant.
        val meant = covered.filter { to[it] - from[it] >= words[it].width * 0.3f }
        return meant.ifEmpty { listOfNotNull(covered.maxByOrNull { to[it] - from[it] }) }.map { words[it] }
    }

    /** Puts words back together, undoing hyphenation at line ends ("Entschei-" + "dung"). */
    fun join(words: List<ScreenWord>): String {
        val out = StringBuilder()
        words.forEachIndexed { i, w ->
            val text = w.text.replace("­", "")
            val prev = words.getOrNull(i - 1)
            when {
                prev == null -> Unit
                prev.paragraph != w.paragraph -> out.append('\n')
                prev.bottom <= w.top + w.height * 0.5f && out.length > 1 && out.last() == '-' &&
                    out[out.length - 2].isLetter() && text.firstOrNull()?.isLowerCase() == true ->
                    out.setLength(out.length - 1)
                else -> out.append(' ')
            }
            out.append(text)
        }
        val joined = out.toString().trim()
        if (joined.any { it.isWhitespace() }) return joined
        return joined.trim { it.category in PUNCTUATION }.ifEmpty { joined }
    }

    private const val STEP = 4f
    private const val MAX_STEPS = 2000
    private val PUNCTUATION = setOf(
        CharCategory.START_PUNCTUATION, CharCategory.END_PUNCTUATION, CharCategory.OTHER_PUNCTUATION,
        CharCategory.INITIAL_QUOTE_PUNCTUATION, CharCategory.FINAL_QUOTE_PUNCTUATION, CharCategory.DASH_PUNCTUATION
    )
}
