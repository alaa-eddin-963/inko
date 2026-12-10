package com.inklayer.app.capture

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.inklayer.app.InkLayerApp
import com.inklayer.app.core.Clipboard
import com.inklayer.app.data.TextNoteRepository
import com.inklayer.app.data.VocabularyRepository
import com.inklayer.app.presentation.theme.InkLayerTheme
import com.inklayer.app.settings.AppTheme
import com.inklayer.app.settings.SettingsRepository
import com.inklayer.app.vocabulary.LANGUAGES
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Small sheet that floats over the current app to save a piece of text as a vocabulary word or a
 * note. Opened from:
 *  - the text-selection menu of any app ("Save to InkLayer", ACTION_PROCESS_TEXT),
 *  - the share sheet (ACTION_SEND text/plain),
 *  - the floating toolbar's "Save copied text" (reads the clipboard once this window has focus;
 *    Android only lets the focused app read it).
 */
class QuickSaveActivity : ComponentActivity() {

    private val text = MutableStateFlow("")
    private var readClipboardOnFocus = false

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

        setContent {
            val theme by settings.settings.collectAsState(initial = null)
            val initialText by text.collectAsState()
            InkLayerTheme(useDarkTheme = (theme?.theme ?: AppTheme.DARK) == AppTheme.DARK) {
                QuickSaveSheet(
                    initialText = initialText,
                    onCancel = { finish() },
                    onSaveWord = { word, translation, language ->
                        lifecycleScope.launch {
                            words.save(words.newEntry().copy(word = word, translation = translation, language = language))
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

@Composable
private fun QuickSaveSheet(
    initialText: String,
    onCancel: () -> Unit,
    onSaveWord: (word: String, translation: String, language: String) -> Unit,
    onSaveNote: (String) -> Unit
) {
    // Short selections are most likely words; longer ones notes.
    var saveAs by remember(initialText) {
        mutableStateOf(if (initialText.isNotEmpty() && initialText.length <= 40 && initialText.count { it == ' ' } <= 3) SaveAs.WORD else SaveAs.NOTE)
    }
    var body by remember(initialText) { mutableStateOf(initialText) }
    var translation by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(LANGUAGES.first()) }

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
                Text("Save to InkLayer", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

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
                    onValueChange = { body = it },
                    label = { Text(if (saveAs == SaveAs.WORD) "Word" else "Note") },
                    singleLine = saveAs == SaveAs.WORD,
                    minLines = if (saveAs == SaveAs.WORD) 1 else 3,
                    maxLines = 10,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (saveAs == SaveAs.WORD) {
                    OutlinedTextField(
                        value = translation,
                        onValueChange = { translation = it },
                        label = { Text("Translation (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LANGUAGES.forEach { lang ->
                            FilterChip(selected = language == lang, onClick = { language = lang }, label = { Text(lang) })
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onCancel) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = body.isNotBlank(),
                        onClick = {
                            if (saveAs == SaveAs.WORD) onSaveWord(body.trim(), translation.trim(), language)
                            else onSaveNote(body.trim())
                        }
                    ) { Text(if (saveAs == SaveAs.WORD) "Save word" else "Save note") }
                }
            }
        }
    }
}
