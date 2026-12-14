package com.inklayer.app.meaning

import java.net.URLEncoder

/** Languages the meaning card knows by name. Names match the vocabulary language list. */
enum class KnownLanguage(val label: String, val tag: String) {
    GERMAN("German", "de"),
    ENGLISH("English", "en"),
    ARABIC("Arabic", "ar");

    companion object {
        fun fromTag(tag: String?): KnownLanguage? = entries.firstOrNull { it.tag == tag }
        fun fromLabel(label: String): KnownLanguage? = entries.firstOrNull { it.label == label }
    }
}

/** How the card explains a text. */
enum class MeaningWay {
    /** Offline translation into another language. */
    TRANSLATE,
    /** English word explained in English by the online dictionary. */
    LOOK_UP,
    /** Same language, but no dictionary for it: only Google AI can explain it. */
    ASK_AI
}

/** Pure decisions behind the meaning card (no Android classes, so they run in JVM tests). */
object Meaning {
    /** Longest text put in a question; it travels in a web address, which cannot be very long. */
    const val MAX_QUESTION_TEXT = 800
    private const val SURE = 0.8f

    /** Short selections are most likely words; longer ones sentences. */
    fun isWord(text: String): Boolean =
        text.isNotBlank() && text.length <= 40 && text.trim().count { it.isWhitespace() } <= 3

    /**
     * Picks the language from the detector's guesses (tag to confidence). Single words are easily
     * mistaken for an unrelated language, so one of ours wins unless the other guess is very sure.
     */
    fun pickLanguage(guesses: List<Pair<String, Float>>): String? {
        val real = guesses.filter { it.first != "und" }
        val top = real.maxByOrNull { it.second } ?: return null
        if (KnownLanguage.fromTag(top.first) == null && top.second >= SURE) return top.first
        return real.filter { KnownLanguage.fromTag(it.first) != null }.maxByOrNull { it.second }?.first
    }

    /** [source] is null while the language of the text is unknown. */
    fun wayFor(text: String, source: String?, target: String): MeaningWay = when {
        source != target -> MeaningWay.TRANSLATE
        source == KnownLanguage.ENGLISH.tag && isWord(text) -> MeaningWay.LOOK_UP
        else -> MeaningWay.ASK_AI
    }

    fun question(text: String, sourceLabel: String?, answerLabel: String): String {
        val quoted = "\"${text.trim().take(MAX_QUESTION_TEXT)}\""
        val from = sourceLabel?.let { "$it " }.orEmpty()
        val sameLanguage = sourceLabel == answerLabel
        return if (isWord(text)) {
            "Explain the ${from}word or phrase $quoted in simple $answerLabel: its meaning, its grammar " +
                "(article and plural, or verb forms), and two example sentences" + (if (sameLanguage) "." else " with translation.")
        } else {
            "Explain this ${from}text in simple $answerLabel: $quoted. " +
                (if (sameLanguage) "Say it in easier words, then give" else "Give the translation,") +
                " the important words and the grammar."
        }
    }

    /** Google Search AI Mode (powered by Gemini) with the question filled in: free, no API key. */
    fun askUrl(question: String): String =
        "https://www.google.com/search?udm=50&q=" + URLEncoder.encode(question, "UTF-8")
}
