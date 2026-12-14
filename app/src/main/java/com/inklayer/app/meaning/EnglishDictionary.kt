package com.inklayer.app.meaning

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

/** English words explained in English (dictionaryapi.dev, Wiktionary data): free, no key, online. */
object EnglishDictionary {

    sealed interface Result {
        data class Found(val text: String) : Result
        data class Failed(val message: String) : Result
    }

    private const val ADDRESS = "https://api.dictionaryapi.dev/api/v2/entries/en/"
    private const val TIMEOUT_MS = 10_000
    private const val MAX_PER_KIND = 2
    private const val MAX_TOTAL = 5

    suspend fun lookUp(text: String): Result = withContext(Dispatchers.IO) {
        val word = cleanWord(text)
        if (word.isEmpty()) return@withContext Result.Failed(NOT_FOUND)
        try {
            val connection = URL(ADDRESS + URLEncoder.encode(word, "UTF-8").replace("+", "%20"))
                .openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                when (connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> {
                        val json = connection.inputStream.bufferedReader().use { it.readText() }
                        format(json)?.let { Result.Found(it) } ?: Result.Failed(NOT_FOUND)
                    }
                    HttpURLConnection.HTTP_NOT_FOUND -> Result.Failed(NOT_FOUND)
                    else -> Result.Failed(UNAVAILABLE)
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: UnknownHostException) {
            Result.Failed("Connect to the internet to look up this word.")
        } catch (e: IOException) {
            Result.Failed(UNAVAILABLE)
        }
    }

    /** Marks picked up with the word ("decision.", “Decision”) would make the dictionary miss it. */
    fun cleanWord(text: String): String = text
        .replace('’', '\'')
        .replace(Regex("\\s+"), " ")
        .trim { !it.isLetterOrDigit() }

    /** The answer as short lines: how it sounds, then a few meanings. Null when there are none. */
    fun format(json: String): String? = try {
        val entries = JsonParser.parseString(json).asJsonArray.map { it.asJsonObject }
        val sound = entries.firstNotNullOfOrNull { it.text("phonetic") }
        // The same kind (noun, verb…) can come back in several entries.
        val byKind = LinkedHashMap<String, MutableList<String>>()
        for (entry in entries) for (meaning in entry.objects("meanings")) {
            val lines = byKind.getOrPut(meaning.text("partOfSpeech").orEmpty()) { mutableListOf() }
            for (item in meaning.objects("definitions")) {
                val definition = item.text("definition") ?: continue
                lines += definition + item.text("example")?.let { " Example: “$it”" }.orEmpty()
            }
        }
        val meanings = byKind.flatMap { (kind, lines) ->
            lines.distinct().take(MAX_PER_KIND).map { if (kind.isEmpty()) "• $it" else "• ($kind) $it" }
        }.take(MAX_TOTAL)
        if (meanings.isEmpty()) null else (listOfNotNull(sound) + meanings).joinToString("\n")
    } catch (e: RuntimeException) {
        null // Not the expected shape.
    }

    private fun JsonObject.text(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonObject.objects(name: String): List<JsonObject> =
        (get(name) as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

    private const val NOT_FOUND = "This word isn't in the dictionary. Try Ask Google AI."
    private const val UNAVAILABLE = "The dictionary isn't answering right now. Try again, or use Ask Google AI."
}
