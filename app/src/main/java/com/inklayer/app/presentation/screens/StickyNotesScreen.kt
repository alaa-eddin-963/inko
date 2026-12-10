package com.inklayer.app.presentation.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.inklayer.app.InkLayerApp
import com.inklayer.app.data.StickyNote
import com.inklayer.app.data.StickyNoteRepository
import com.inklayer.app.drawing.StrokeRenderer
import com.inklayer.app.overlay.OverlayService
import com.inklayer.app.presentation.components.EmptyState
import com.inklayer.app.presentation.components.InkTopBar
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun StickyNotesScreen(navController: NavHostController) {
    val context = LocalContext.current
    val repository = remember(context) {
        StickyNoteRepository((context.applicationContext as InkLayerApp).database.stickyNoteDao())
    }
    val notes by repository.observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf<StickyNote?>(null) }

    Scaffold(
        topBar = { InkTopBar("Sticky notes", onBack = { navController.popBackStack() }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    val intent = Intent(context, OverlayService::class.java).apply { action = OverlayService.ACTION_CREATE_NOTE }
                    context.startForegroundService(intent)
                },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("New floating note") }
            )
        }
    ) { padding ->
        if (notes.isEmpty()) {
            EmptyState(
                Icons.Filled.StickyNote2,
                "No sticky notes yet",
                "Sticky notes float above every app. Write on them with the pen, and drag them wherever you like.",
                Modifier.padding(padding)
            )
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 180.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(notes, key = { it.id }) { note ->
                NoteCard(note, onDelete = { confirmDelete = note })
            }
        }
    }

    confirmDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this note?") },
            text = { Text("This can't be undone. If the note is open on screen, close it there too.") },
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
private fun NoteCard(note: StickyNote, onDelete: () -> Unit) {
    val density = LocalDensity.current.density
    val paper = Color(note.colorArgb)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(note.widthDp / note.heightDp.coerceAtLeast(1f))
            .shadow(6.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(paper)
    ) {
        // Handwriting preview, scaled from the note's real size to the card.
        Canvas(Modifier.fillMaxSize().padding(top = 36.dp)) {
            val noteWidthPx = note.widthDp * density
            val scale = size.width / noteWidthPx
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.save()
                canvas.nativeCanvas.scale(scale, scale)
                StrokeRenderer.draw(canvas.nativeCanvas, note.strokes)
                canvas.nativeCanvas.restore()
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (note.isPinned) {
                Icon(Icons.Filled.PushPin, "Pinned", tint = Color(0x99000000), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(note.updatedAt)),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = Color(0x99000000),
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, "Delete", tint = Color(0x99000000), modifier = Modifier.size(20.dp))
            }
        }
        if (note.strokes.isEmpty()) {
            Text(
                "Empty note",
                color = Color(0x66000000),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}
