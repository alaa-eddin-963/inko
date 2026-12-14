package com.inklayer.app.lens

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.annotation.RequiresApi
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.inklayer.app.capture.CaptureSignals
import com.inklayer.app.core.InkPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Reads the text the user marked with the pen. The app's own text comes first (exact, any
 * language); pictures and scans go through on-device text recognition, which knows Latin letters
 * only. Runs only when asked, and nothing it reads or captures is stored or sent anywhere.
 */
class ScreenTextReader(private val service: AccessibilityService) {

    sealed interface Result {
        data class Found(val text: String) : Result
        data object Nothing : Result
        /** The app forbids screenshots (banking, protected video). */
        data object Protected : Result
        /** Android has not granted screen access to the service yet. */
        data object NoAccess : Result
    }

    private val density = service.resources.displayMetrics.density

    /** [path] is the pen mark in screen pixels. Call on the main thread. */
    suspend fun read(path: List<InkPoint>): Result {
        val slop = 12f * density
        val marked = Rect(
            path.minOf { it.x }.toInt(), path.minOf { it.y }.toInt(),
            path.maxOf { it.x }.toInt() + 1, path.maxOf { it.y }.toInt() + 1
        )

        // Browsers only prepare their text once someone asks, so an empty first answer is retried.
        var page = PageText()
        for (attempt in 0 until TEXT_ATTEMPTS) {
            if (attempt > 0) delay(RETRY_MS)
            page = withContext(Dispatchers.Default) { collect(marked, (24 * density).toInt()) }
            val text = TextRegion.join(TextRegion.pick(path, page.words, slop))
            if (text.isNotBlank()) return Result.Found(text)
        }

        // Text whose letters could not be located. Recognition can't read Arabic, so use it whole.
        val whole = page.unplaced.minByOrNull { it.length }?.takeIf { it.length <= MAX_WHOLE_TEXT }
        if (whole != null && whole.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.ARABIC }) {
            return Result.Found(whole)
        }

        val seen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) recognise(path, marked, slop) else Result.Nothing
        return if (seen !is Result.Found && whole != null) Result.Found(whole) else seen
    }

    // ---- the app's own text --------------------------------------------------------------------

    private class PageText(
        val words: MutableList<ScreenWord> = mutableListOf(),
        /** Texts under the mark that did not tell where their letters are. */
        val unplaced: MutableList<String> = mutableListOf(),
        var visited: Int = 0,
        var paragraph: Int = 0
    )

    private fun collect(marked: Rect, margin: Int): PageText {
        val page = PageText()
        val area = Rect(marked).apply { inset(-margin, -margin) }
        val window = service.windows
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .sortedByDescending { it.layer }
            .firstOrNull { w ->
                Rect().also(w::getBoundsInScreen).contains(marked.centerX(), marked.centerY())
            }
        val root = window?.root ?: service.rootInActiveWindow ?: return page
        visit(root, area, marked, page)
        return page
    }

    /** Returns true when this node or something inside it had text under the mark. */
    private fun visit(node: AccessibilityNodeInfo, area: Rect, marked: Rect, page: PageText): Boolean {
        if (++page.visited > MAX_NODES || !node.isVisibleToUser) return false
        val bounds = Rect().also(node::getBoundsInScreen)
        if (!bounds.isEmpty && !Rect.intersects(bounds, area)) return false

        // Containers may repeat their children's text, so the innermost text wins.
        var found = false
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (visit(child, area, marked, page)) found = true
        }
        if (found || node.isPassword) return found

        val text = node.text?.toString()?.takeIf { it.isNotBlank() } ?: return false
        val words = locateWords(node, text, page.paragraph)
        if (words.isNotEmpty()) {
            page.words += words
            page.paragraph++
        } else if (bounds.contains(marked.centerX(), marked.centerY())) {
            page.unplaced += text.trim()
        }
        return true
    }

    private fun locateWords(node: AccessibilityNodeInfo, text: String, paragraph: Int): List<ScreenWord> {
        // Android's own name for this data, or the AndroidX one that Chrome uses.
        val prefix = LETTER_DATA_PREFIXES.firstOrNull { it + "KEY" in node.availableExtraData } ?: return emptyList()
        val key = prefix + "KEY"
        val length = text.length.coerceAtMost(MAX_LETTERS)
        val args = Bundle().apply {
            putInt(prefix + "ARG_START_INDEX", 0)
            putInt(prefix + "ARG_LENGTH", length)
        }
        if (!node.refreshWithExtraData(key, args)) return emptyList()
        @Suppress("DEPRECATION")
        val letters = node.extras.getParcelableArray(key) ?: return emptyList()
        // Chrome answers with the paragraph's box for every letter until it has loaded the real ones.
        if (length > 1 && letters.filterNotNull().distinct().size <= 1) return emptyList()

        val words = mutableListOf<ScreenWord>()
        var i = 0
        while (i < length) {
            if (text[i].isWhitespace()) { i++; continue }
            val start = i
            val box = RectF()
            while (i < length && !text[i].isWhitespace()) {
                (letters.getOrNull(i) as? RectF)?.let { if (it.width() > 0f && it.height() > 0f) box.union(it) }
                i++
            }
            if (!box.isEmpty) {
                words += ScreenWord(text.substring(start, i), box.left, box.top, box.right, box.bottom, paragraph)
            }
        }
        return words
    }

    // ---- pictures and scans --------------------------------------------------------------------

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun recognise(path: List<InkPoint>, marked: Rect, slop: Float): Result {
        // Our toolbar and ink must not be in the picture.
        CaptureSignals.hideOverlays.value = true
        val shot = try {
            delay(HIDE_MS)
            screenshot()
        } finally {
            CaptureSignals.hideOverlays.value = false
        }
        val screen = when (shot) {
            is Shot.Taken -> shot.bitmap
            is Shot.Failed -> return when (shot.code) {
                ERROR_SECURE_WINDOW -> Result.Protected
                AccessibilityService.ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS -> Result.NoAccess
                else -> Result.Nothing
            }
        }

        // Only the marked part, with room so words at its edge are whole.
        val crop = Rect(marked).apply { inset(-(160 * density).toInt(), -(48 * density).toInt()) }
        if (!crop.intersect(0, 0, screen.width, screen.height)) return Result.Nothing
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val part = withContext(Dispatchers.Default) {
                Bitmap.createBitmap(screen, crop.left, crop.top, crop.width(), crop.height())
            }
            val words = recognizer.process(InputImage.fromBitmap(part, 0)).await().textBlocks
                .flatMapIndexed { block, b ->
                    b.lines.flatMap { line ->
                        // Only the line keeps a hyphen at its end; the last word arrives without it.
                        val ending = line.text.substringAfterLast(' ')
                        line.elements.mapIndexedNotNull { i, e ->
                            val text = if (i == line.elements.lastIndex && ending.startsWith(e.text)) ending else e.text
                            e.boundingBox?.let { r ->
                                ScreenWord(
                                    text, (r.left + crop.left).toFloat(), (r.top + crop.top).toFloat(),
                                    (r.right + crop.left).toFloat(), (r.bottom + crop.top).toFloat(), block
                                )
                            }
                        }
                    }
                }
            val text = TextRegion.join(TextRegion.pick(path, words, slop))
            if (text.isBlank()) Result.Nothing else Result.Found(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.Nothing
        } finally {
            recognizer.close()
        }
    }

    private sealed interface Shot {
        class Taken(val bitmap: Bitmap) : Shot
        class Failed(val code: Int) : Shot
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun screenshot(): Shot = suspendCancellableCoroutine { cont ->
        val callback = object : AccessibilityService.TakeScreenshotCallback {
            override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                val bitmap = result.hardwareBuffer.use { buffer ->
                    Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                }
                if (cont.isActive) cont.resume(if (bitmap != null) Shot.Taken(bitmap) else Shot.Failed(0))
            }

            override fun onFailure(errorCode: Int) {
                if (cont.isActive) cont.resume(Shot.Failed(errorCode))
            }
        }
        try {
            service.takeScreenshot(Display.DEFAULT_DISPLAY, service.mainExecutor, callback)
        } catch (e: SecurityException) {
            // The service was switched on before it could take screenshots.
            cont.resume(Shot.Failed(AccessibilityService.ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS))
        }
    }

    private companion object {
        val LETTER_DATA_PREFIXES = listOf(
            "android.view.accessibility.extra.DATA_TEXT_CHARACTER_LOCATION_",
            "android.core.view.accessibility.extra.DATA_TEXT_CHARACTER_LOCATION_"
        )
        const val TEXT_ATTEMPTS = 3
        const val RETRY_MS = 200L
        const val HIDE_MS = 150L
        const val MAX_NODES = 4000
        const val MAX_LETTERS = 10_000
        const val MAX_WHOLE_TEXT = 2000
        /** AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW (Android 14). */
        const val ERROR_SECURE_WINDOW = 6
    }
}
