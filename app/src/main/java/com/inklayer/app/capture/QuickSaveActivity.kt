package com.inklayer.app.capture

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.inklayer.app.InkLayerApp
import com.inklayer.app.core.Clipboard
import com.inklayer.app.data.TextNoteRepository
import com.inklayer.app.data.VocabularyRepository
import com.inklayer.app.meaning.EnglishDictionary
import com.inklayer.app.meaning.KnownLanguage
import com.inklayer.app.meaning.Meaning
import com.inklayer.app.meaning.MeaningWay
import com.inklayer.app.meaning.OfflineTranslator
import com.inklayer.app.presentation.theme.InkLayerTheme
import com.inklayer.app.settings.AppSettings
import com.inklayer.app.settings.AppTheme
import com.inklayer.app.settings.SettingsRepository
import com.inklayer.app.vocabulary.LANGUAGES
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Meaning card that floats over the current app: translates a piece of text, looks up English words
 * in an English dictionary, asks Google AI about it, and saves it as a vocabulary word or a note. Opened from:
 *  - the text-selection menu of any app ("Save to InkLayer", ACTION_PROCESS_TEXT),
 *  - the share sheet (ACTION_SEND text/plain),
 *  - the floating toolbar's "Save copied text" (reads the clipboard once this window has focus;
 *    Android only lets the focused app read it).
 */
class QuickSaveActivity : ComponentActivity() {

    private val text = MutableStateFlow("")
    private var readClipboardOnFocus = false

    // Started "for result" because browsers only open as a partial sheet that way.
    private val browserSheet = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val incoming = when (intent.action) {
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        }
        text.value = incoming?.trim().orEmpty()
        readClipboardOnFocus = intent.getBooleanExtra(EXTRA_FROM_CLIPBOARD, false)

        val app = application as InkLayerApp
        val words = VocabularyRepository(app.database.vocabularyDao())
        val notes = TextNoteRepository(app.database.textNoteDao())
        val settings = SettingsRepository(applicationContext)

        val translator = OfflineTranslator(applicationContext)

        setContent {
            val current by settings.settings.collectAsState(initial = null)
            val initialText by text.collectAsState()
            InkLayerTheme(useDarkTheme = (current?.theme ?: AppTheme.DARK) == AppTheme.DARK) {
                QuickSaveSheet(
                    initialText = initialText,
                    translator = translator,
                    settings = current,
                    onMeaningLanguage = { textLanguage, tag ->
                        lifecycleScope.launch { settings.setMeaningLanguage(textLanguage, tag) }
                    },
                    onAsk = ::askGoogleAi,
                    onCancel = { finish() },
                    onSaveWord = { word, translation, language, meaning ->
                        lifecycleScope.launch {
                            words.save(
                                words.newEntry().copy(word = word, translation = translation, language = language, notes = meaning)
                            )
                            Toast.makeText(this@QuickSaveActivity, "Saved to Vocabulary", Toast.LENGTH_SHORT).show()
                            finish()
                        }
                    },
                    onSaveNote = { note ->
                        lifecycleScope.launch {
                            notes.add(note)
                            Toast.makeText(this@QuickSaveActivity, "Saved to Notes", Toast.LENGTH_SHORT).show()
                            finish()
                        }
                    }
                )
            }
        }
    }

    /** Opens the question in a browser sheet beside or below the card. Sent only when tapped. */
    private fun askGoogleAi(question: String) {
        val metrics = resources.displayMetrics
        val tab = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setInitialActivityHeightPx((metrics.heightPixels * 0.7f).toInt())
            .setInitialActivityWidthPx((metrics.widthPixels * 0.45f).toInt())
            .build()
        tab.intent.data = Uri.parse(Meaning.askUrl(question))
        try {
            browserSheet.launch(tab.intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Install a browser to ask Google AI.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStart() {
        super.onStart()
        CaptureSignals.cardOpen.value = true
    }

    override fun onStop() {
        CaptureSignals.cardOpen.value = false
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && readClipboardOnFocus) {
            readClipboardOnFocus = false
            val clip = Clipboard.read(this)
            if (clip == null) {
                Toast.makeText(this, "Nothing copied yet. Copy some text first.", Toast.LENGTH_SHORT).show()
            } else {
                text.value = clip.trim()
            }
        }
    }

    companion object {
        const val EXTRA_FROM_CLIPBOARD = "from_clipboard"
    }
}

private enum class SaveAs { WORD, NOTE }

private sealed interface TranslateStatus {
    data object Idle : TranslateStatus
    data object NeedsDownload : TranslateStatus
    data object CanLookUp : TranslateStatus
    data object AskAi : TranslateStatus
    data class Working(val downloading: Boolean) : TranslateStatus
    data class Failed(val message: String) : TranslateStatus
}

@Composable
private fun QuickSaveSheet(
    initialText: String,
    translator: OfflineTranslator,
    settings: AppSettings?,
    onMeaningLanguage: (textLanguage: String, tag: String) -> Unit,
    onAsk: (String) -> Unit,
    onCancel: () -> Unit,
    onSaveWord: (word: String, translation: String, language: String, meaning: String) -> Unit,
    onSaveNote: (String) -> Unit
) {
    // Short selections are most likely words; longer ones notes.
    var saveAs by remember(initialText) {
        mutableStateOf(if (Meaning.isWord(initialText)) SaveAs.WORD else SaveAs.NOTE)
    }
    var body by remember(initialText) { mutableStateOf(initialText) }
    var translation by remember(initialText) { mutableStateOf("") }
    var translationEdited by remember(initialText) { mutableStateOf(false) }
    var translatedTo by remember(initialText) { mutableStateOf<String?>(null) }
    var includeTranslation by remember { mutableStateOf(true) }
    var meaning by remember(initialText) { mutableStateOf("") }
    var language by remember(initialText) { mutableStateOf(LANGUAGES.first()) }
    var languageChosen by remember(initialText) { mutableStateOf(false) }
    var detected by remember(initialText) { mutableStateOf<String?>(null) }
    var status by remember(initialText) { mutableStateOf<TranslateStatus>(TranslateStatus.Idle) }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    val fieldStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content)

    fun sourceTag(): String? = KnownLanguage.fromLabel(language)?.tag
        ?: detected?.takeIf { KnownLanguage.fromTag(it) == null }
    val meaningLanguage = settings?.meaningLanguageFor(language)
    val way = Meaning.wayFor(body, sourceTag(), meaningLanguage ?: KnownLanguage.ARABIC.tag)

    /**
     * Translates by itself when the languages are already downloaded. Downloading a language, or
     * sending a word to the online dictionary, happens only when [asked] with the button for it.
     */
    fun findMeaning(asked: Boolean) {
        job?.cancel()
        status = TranslateStatus.Idle
        val text = body.trim()
        if (settings == null || text.isEmpty() || (!asked && translationEdited)) return
        val lookUpAsked = asked && way == MeaningWay.LOOK_UP
        if (!translationEdited) {
            translation = ""
            translatedTo = null
        }
        job = scope.launch {
            if (!languageChosen) {
                detected = translator.detect(text)
                detected?.let { language = KnownLanguage.fromTag(it)?.label ?: LANGUAGES.last() }
            }
            val source = sourceTag()
            if (source == null) {
                if (asked) status = TranslateStatus.Failed("Choose the language of the text first.")
                return@launch
            }
            val target = settings.meaningLanguageFor(language)
            when (Meaning.wayFor(text, source, target)) {
                MeaningWay.TRANSLATE -> Unit
                MeaningWay.ASK_AI -> {
                    status = TranslateStatus.AskAi
                    return@launch
                }
                MeaningWay.LOOK_UP -> {
                    if (!lookUpAsked) {
                        status = TranslateStatus.CanLookUp
                        return@launch
                    }
                    status = TranslateStatus.Working(downloading = false)
                    status = when (val result = EnglishDictionary.lookUp(text)) {
                        is EnglishDictionary.Result.Found -> {
                            translation = result.text
                            translationEdited = false
                            translatedTo = target
                            TranslateStatus.Idle
                        }
                        is EnglishDictionary.Result.Failed -> TranslateStatus.Failed(result.message)
                    }
                    return@launch
                }
            }
            val ready = translator.isReady(source, target)
            if (!ready && !asked) {
                status = TranslateStatus.NeedsDownload
                return@launch
            }
            status = TranslateStatus.Working(downloading = !ready)
            status = when (val result = translator.translate(text, source, target)) {
                is OfflineTranslator.Result.Done -> {
                    translation = result.text
                    translationEdited = false
                    translatedTo = target
                    TranslateStatus.Idle
                }
                is OfflineTranslator.Result.Failed -> TranslateStatus.Failed(result.message)
            }
        }
    }

    LaunchedEffect(
        initialText, settings?.meaningLanguage, settings?.meaningLanguageForEnglish, settings?.meaningLanguageForArabic
    ) { findMeaning(asked = false) }

    // Dimmed backdrop; tapping it cancels.
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onCancel),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(24.dp)
                .imePadding()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Meaning", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = saveAs == SaveAs.WORD,
                        onClick = { saveAs = SaveAs.WORD },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        icon = { Icon(Icons.Filled.MenuBook, null, Modifier.size(18.dp)) }
                    ) { Text("Word") }
                    SegmentedButton(
                        selected = saveAs == SaveAs.NOTE,
                        onClick = { saveAs = SaveAs.NOTE },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        icon = { Icon(Icons.Filled.Notes, null, Modifier.size(18.dp)) }
                    ) { Text("Note") }
                }

                OutlinedTextField(
                    value = body,
                    onValueChange = {
                        body = it
                        // A translation of the old text must not be saved with the new one.
                        job?.cancel()
                        status = TranslateStatus.Idle
                        if (!translationEdited) translation = ""
                    },
                    textStyle = fieldStyle,
                    label = { Text(if (saveAs == SaveAs.WORD) "Word" else "Note") },
                    trailingIcon = {
                        val context = LocalContext.current
                        IconButton(enabled = body.isNotBlank(), onClick = { Clipboard.copy(context, body.trim()) }) {
                            Icon(Icons.Filled.ContentCopy, "Copy text", Modifier.size(20.dp))
                        }
                    },
                    singleLine = saveAs == SaveAs.WORD,
                    minLines = if (saveAs == SaveAs.WORD) 1 else 3,
                    maxLines = 10,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                ChipRow("Text is in", LANGUAGES, language) {
                    language = it
                    languageChosen = true
                    findMeaning(asked = false)
                }
                ChipRow(
                    "Explain in",
                    KnownLanguage.entries.map { it.label },
                    KnownLanguage.fromTag(meaningLanguage)?.label
                ) { label -> KnownLanguage.fromLabel(label)?.let { onMeaningLanguage(language, it.tag) } }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val working = status is TranslateStatus.Working
                    if (way != MeaningWay.ASK_AI) {
                        val lookUp = way == MeaningWay.LOOK_UP
                        FilledTonalButton(enabled = body.isNotBlank() && !working, onClick = { findMeaning(asked = true) }) {
                            if (working) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Icon(if (lookUp) Icons.Filled.MenuBook else Icons.Filled.Translate, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (lookUp) "Get meaning" else "Translate")
                        }
                    }
                    FilledTonalButton(
                        enabled = body.isNotBlank(),
                        onClick = {
                            val answerIn = KnownLanguage.fromTag(meaningLanguage) ?: KnownLanguage.ARABIC
                            onAsk(Meaning.question(body, KnownLanguage.fromLabel(language)?.label, answerIn.label))
                        }
                    ) {
                        Icon(Icons.Filled.AutoAwesome, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Ask Google AI")
                    }
                }
                val hint = when (val s = status) {
                    TranslateStatus.Idle -> null
                    TranslateStatus.NeedsDownload -> "Tap Translate to download this language once (about 30 MB each). After that it works offline."
                    TranslateStatus.CanLookUp -> "Tap Get meaning to look up this word in a free online English dictionary."
                    TranslateStatus.AskAi -> "Tap Ask Google AI to have this explained in $language."
                    is TranslateStatus.Working -> if (s.downloading) "Downloading the language. This happens only once…" else null
                    is TranslateStatus.Failed -> s.message
                }
                hint?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status is TranslateStatus.Failed) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }

                OutlinedTextField(
                    value = translation,
                    onValueChange = {
                        job?.cancel()
                        status = TranslateStatus.Idle
                        translation = it
                        translationEdited = it.isNotEmpty()
                    },
                    textStyle = fieldStyle,
                    label = {
                        val to = KnownLanguage.fromTag(translatedTo)?.label
                        val name = if (way == MeaningWay.TRANSLATE) "Translation" else "Meaning"
                        Text(if (to != null && translation.isNotEmpty()) "$name ($to)" else "$name (optional)")
                    },
                    maxLines = 12,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (saveAs == SaveAs.WORD) {
                    OutlinedTextField(
                        value = meaning,
                        onValueChange = { meaning = it },
                        textStyle = fieldStyle,
                        label = { Text("Explanation or notes (optional)") },
                        maxLines = 8,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (translation.isNotBlank()) {
                    Row(
                        Modifier.fillMaxWidth().clickable { includeTranslation = !includeTranslation },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = includeTranslation, onCheckedChange = { includeTranslation = it })
                        Text(if (way == MeaningWay.TRANSLATE) "Save the translation with the note" else "Save the meaning with the note")
                    }
                }

                Spacer(Modifier.height(2.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onCancel) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = body.isNotBlank(),
                        onClick = {
                            if (saveAs == SaveAs.WORD) onSaveWord(body.trim(), translation.trim(), language, meaning.trim())
                            else if (includeTranslation && translation.isNotBlank()) onSaveNote(body.trim() + "\n\n" + translation.trim())
                            else onSaveNote(body.trim())
                        }
                    ) { Text(if (saveAs == SaveAs.WORD) "Save word" else "Save note") }
                }
            }
        }
    }
}

@Composable
private fun ChipRow(label: String, options: List<String>, selected: String?, onSelect: (String) -> Unit) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(option) })
            }
        }
    }
}
