package com.inklayer.app.presentation.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.inklayer.app.InkLayerApp
import com.inklayer.app.core.Clipboard
import com.inklayer.app.data.TextNote
import com.inklayer.app.data.TextNoteRepository
import com.inklayer.app.presentation.components.EmptyState
import com.inklayer.app.presentation.components.InkTopBar
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Saved text: copy back with one tap, paste from the clipboard, pin, search, edit, delete. */
@Composable
fun NotesScreen(navController: NavHostController) {
    val context = LocalContext.current
    val repository = remember(context) {
        TextNoteRepository((context.applicationContext as InkLayerApp).database.textNoteDao())
    }
    var query by remember { mutableStateOf("") }
    val notes by repository.observe(query).collectAsState(initial = emptyList())
    val anyNotes by repository.observe().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<TextNote?>(null) }
    var creating by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<TextNote?>(null) }

    fun pasteFromClipboard() {
        val clip = Clipboard.read(context)
        if (clip == null) {
            Toast.makeText(context, "Nothing copied yet", Toast.LENGTH_SHORT).show()
        } else {
            scope.launch { repository.add(clip.trim()) }
            Toast.makeText(context, "Saved from clipboard", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            InkTopBar("Notes", onBack = { navController.popBackStack() }) {
                IconButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, "New note") }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { pasteFromClipboard() },
                icon = { Icon(Icons.Filled.ContentPaste, null) },
                text = { Text("Paste from clipboard") }
            )
        }
    ) { padding ->
        if (anyNotes.isEmpty()) {
            EmptyState(
                Icons.Filled.Notes,
                "No notes yet",
                "Select text in any app and tap \"Save to InkLayer\", or copy something and tap Paste from clipboard. Copy it back any time with one tap.",
                Modifier.padding(padding)
            )
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding), horizontalAlignment = Alignment.CenterHorizontally) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search notes") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notes, key = { it.id }) { note ->
                    NoteRow(
                        note,
                        onCopy = { Clipboard.copy(context, note.text) },
                        onEdit = { editing = note },
                        onPin = { scope.launch { repository.setPinned(note, !note.isPinned) } },
                        onDelete = { confirmDelete = note }
                    )
                }
            }
        }
    }

    if (creating || editing != null) {
        NoteEditor(
            initial = editing?.text.orEmpty(),
            title = if (editing == null) "New note" else "Edit note",
            onDismiss = { creating = false; editing = null },
            onSave = { text ->
                val target = editing
                scope.launch { if (target == null) repository.add(text) else repository.update(target, text) }
                creating = false
                editing = null
            }
        )
    }

    confirmDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this note?") },
            text = { Text(note.text, maxLines = 4, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repository.delete(note) }
                    confirmDelete = null
                }) { Text("Delete", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun NoteRow(note: TextNote, onCopy: () -> Unit, onEdit: () -> Unit, onPin: () -> Unit, onDelete: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.clickable(onClick = onEdit).padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
            Text(note.text, style = MaterialTheme.typography.bodyLarge, maxLines = 6, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(note.updatedAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onPin) {
                    Icon(
                        if (note.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        if (note.isPinned) "Unpin" else "Pin",
                        tint = if (note.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, "Delete", tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), modifier = Modifier.size(20.dp))
                }
                FilledTonalButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy")
                }
            }
        }
    }
}

@Composable
private fun NoteEditor(initial: String, title: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                minLines = 4,
                maxLines = 12,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim()) }, enabled = text.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
