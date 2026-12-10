package com.inklayer.app.presentation.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.inklayer.app.InkLayerApp
import com.inklayer.app.data.Annotation
import com.inklayer.app.data.AnnotationRepository
import kotlinx.coroutines.launch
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

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Annotation Library") },
            navigationIcon = {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        )
    }) { padding ->
        if (annotations.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                Text("No saved annotations yet. Use Save from the floating toolbar while writing.")
            }
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(12.dp)) {
            items(annotations, key = { it.id }) { annotation ->
                AnnotationRow(annotation) {
                    scope.launch { repository.delete(annotation) }
                }
            }
        }
    }
}

@Composable
private fun AnnotationRow(annotation: Annotation, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            val bitmap = remember(annotation.imagePath) {
                runCatching { BitmapFactory.decodeFile(annotation.imagePath) }.getOrNull()
            }
            if (bitmap != null) {
                Image(bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.height(72.dp))
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(DateFormat.getDateTimeInstance().format(Date(annotation.createdAt)))
                Text("${annotation.strokes.size} strokes · ${annotation.width}x${annotation.height}")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete")
            }
        }
    }
}
