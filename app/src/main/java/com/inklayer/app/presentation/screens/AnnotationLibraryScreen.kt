package com.inklayer.app.presentation.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.navigation.NavHostController
import com.inklayer.app.InkLayerApp
import com.inklayer.app.data.Annotation
import com.inklayer.app.data.AnnotationRepository
import com.inklayer.app.presentation.components.EmptyState
import com.inklayer.app.presentation.components.InkTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun AnnotationLibraryScreen(navController: NavHostController) {
    val context = LocalContext.current
    val repository = remember(context) {
        AnnotationRepository((context.applicationContext as InkLayerApp).database.annotationDao())
    }
    val annotations by repository.observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var viewing by remember { mutableStateOf<Annotation?>(null) }
    var confirmDelete by remember { mutableStateOf<Annotation?>(null) }

    Scaffold(topBar = { InkTopBar("Saved annotations", onBack = { navController.popBackStack() }) }) { padding ->
        if (annotations.isEmpty()) {
            EmptyState(
                Icons.Filled.PhotoLibrary,
                "No saved annotations yet",
                "While writing over an app, tap ⋯ → Save screenshot. It will show up here with your ink.",
                Modifier.padding(padding)
            )
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 200.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(annotations, key = { it.id }) { annotation ->
                AnnotationCard(annotation, onOpen = { viewing = annotation })
            }
        }
    }

    viewing?.let { annotation ->
        AnnotationViewer(
            annotation,
            onClose = { viewing = null },
            onShare = { share(context, annotation) },
            onDelete = { confirmDelete = annotation }
        )
    }

    confirmDelete?.let { annotation ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this annotation?") },
            text = { Text("The screenshot and its ink will be removed from this tablet.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repository.delete(annotation) }
                    confirmDelete = null
                    viewing = null
                }) { Text("Delete", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AnnotationCard(annotation: Annotation, onOpen: () -> Unit) {
    val thumb = rememberBitmap(annotation.imagePath, sampleSize = 4)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.clickable(onClick = onOpen)
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(annotation.width.toFloat() / annotation.height.coerceAtLeast(1))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
        ) {
            thumb?.let {
                Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(annotation.createdAt)),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                "${annotation.strokes.size} strokes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun AnnotationViewer(annotation: Annotation, onClose: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    val image = rememberBitmap(annotation.imagePath, sampleSize = 1)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xF0000000))) {
            image?.let {
                Image(
                    it.asImageBitmap(), null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(top = 72.dp, bottom = 24.dp, start = 24.dp, end = 24.dp)
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(12.dp).align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Close", tint = Color.White) }
                Spacer(Modifier.width(8.dp))
                Text(
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(annotation.createdAt)),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onShare) { Icon(Icons.Filled.Share, "Share", tint = Color.White) }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete", tint = Color(0xFFFF6B6B)) }
            }
        }
    }
}

/** Decodes an image off the main thread; [sampleSize] > 1 makes a smaller thumbnail. */
@Composable
private fun rememberBitmap(path: String, sampleSize: Int): Bitmap? {
    val bitmap by produceState<Bitmap?>(initialValue = null, path, sampleSize) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sampleSize })
            }.getOrNull()
        }
    }
    return bitmap
}

private fun share(context: Context, annotation: Annotation) {
    val file = File(annotation.imagePath)
    if (!file.exists()) return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share annotation"))
}
