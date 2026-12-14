package com.inklayer.app.meaning

import android.content.Context
import android.net.ConnectivityManager
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Free on-device translation (ML Kit). Each language is downloaded once, then works offline. */
class OfflineTranslator(private val context: Context) {

    sealed interface Result {
        data class Done(val text: String) : Result
        data class Failed(val message: String) : Result
    }

    /** Language tag of [text], or null when it cannot be told. */
    suspend fun detect(text: String): String? {
        val client = LanguageIdentification.getClient()
        return try {
            Meaning.pickLanguage(
                client.identifyPossibleLanguages(text).await().map { it.languageTag to it.confidence }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            client.close()
        }
    }

    /** True when translating needs no download. English is built in. */
    suspend fun isReady(source: String, target: String): Boolean = try {
        val have = RemoteModelManager.getInstance()
            .getDownloadedModels(TranslateRemoteModel::class.java).await()
            .map { it.language }
        listOf(source, target).all { it == TranslateLanguage.ENGLISH || it in have }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    suspend fun translate(text: String, source: String, target: String): Result {
        val from = TranslateLanguage.fromLanguageTag(source)
        val to = TranslateLanguage.fromLanguageTag(target)
        if (from == null || to == null) return Result.Failed("This language can't be translated offline.")
        val ready = isReady(from, to)
        // Without this check ML Kit waits silently for a connection.
        if (!ready && !isOnline()) {
            return Result.Failed("Connect to the internet once to download this language.")
        }

        val client = Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build()
        )
        return try {
            if (!ready) {
                withTimeoutOrNull(DOWNLOAD_TIMEOUT_MS) {
                    client.downloadModelIfNeeded().await()
                    true
                } ?: return Result.Failed("The language download is taking too long. Try again in a moment.")
            }
            Result.Done(client.translate(text).await())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.Failed("Translation didn't work. Please try again.")
        } finally {
            client.close()
        }
    }

    private fun isOnline(): Boolean =
        context.getSystemService(ConnectivityManager::class.java)?.activeNetwork != null

    private companion object {
        const val DOWNLOAD_TIMEOUT_MS = 180_000L
    }
}
