package com.inklayer.app.vocabulary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.inklayer.app.InkLayerApp
import com.inklayer.app.data.VocabularyRepository
import com.inklayer.app.presentation.components.InkTopBar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun VocabularyAddEditScreen(navController: NavHostController, entryId: String?) {
    val context = LocalContext.current
    val repository = remember(context) {
        VocabularyRepository((context.applicationContext as InkLayerApp).database.vocabularyDao())
    }
    val scope = rememberCoroutineScope()

    var entry by remember { mutableStateOf(repository.newEntry()) }
    var loaded by remember { mutableStateOf(entryId == null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(entryId) {
        if (entryId != null) {
            repository.observeAll().first().firstOrNull { it.id == entryId }?.let { entry = it }
            loaded = true
        }
    }

    val canSave = entry.word.isNotBlank()
    fun save() = scope.launch {
        repository.save(entry.copy(word = entry.word.trim(), translation = entry.translation.trim()))
        navController.popBackStack()
    }

    Scaffold(topBar = {
        InkTopBar(
            if (entryId == null) "Add word" else "Edit word",
            onBack = { navController.popBackStack() }
        ) {
            if (entryId != null) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Color(0xFFFF6B6B))
                }
            }
            TextButton(onClick = { save() }, enabled = canSave) { Text("Save") }
        }
    }) { padding ->
        if (!loaded) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field("Word", entry.word, { entry = entry.copy(word = it) })
                Field("Translation or meaning", entry.translation, { entry = entry.copy(translation = it) }, singleLine = false)

                Text("Language", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LANGUAGES.forEach { lang ->
                        FilterChip(
                            selected = entry.language.equals(lang, ignoreCase = true),
                            onClick = { entry = entry.copy(language = lang) },
                            label = { Text(lang) }
                        )
                    }
                }

                Field("Example sentence", entry.exampleSentence, { entry = entry.copy(exampleSentence = it) }, singleLine = false)
                Field("Personal notes", entry.notes, { entry = entry.copy(notes = it) }, singleLine = false)

                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { save() },
                    enabled = canSave,
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) { Text(if (entryId == null) "Add word" else "Save changes") }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${entry.word}\"?") },
            text = { Text("This word will be removed from your vocabulary.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { repository.delete(entry); navController.popBackStack() }
                }) { Text("Delete", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, singleLine: Boolean = true) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    )
}
