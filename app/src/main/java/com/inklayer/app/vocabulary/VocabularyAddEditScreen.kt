package com.inklayer.app.vocabulary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.inklayer.app.InkLayerApp
import com.inklayer.app.data.VocabularyEntry
import com.inklayer.app.data.VocabularyRepository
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

    LaunchedEffect(entryId) {
        if (entryId != null) {
            repository.observeAll().first().firstOrNull { it.id == entryId }?.let { entry = it }
            loaded = true
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (entryId == null) "Add Word" else "Edit Word") },
            navigationIcon = {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                if (entryId != null) {
                    IconButton(onClick = {
                        scope.launch { repository.delete(entry); navController.popBackStack() }
                    }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete")
                    }
                }
            }
        )
    }) { padding ->
        if (!loaded) return@Scaffold
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            OutlinedTextField(
                value = entry.word,
                onValueChange = { entry = entry.copy(word = it) },
                label = { Text("Word") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = entry.language,
                onValueChange = { entry = entry.copy(language = it) },
                label = { Text("Language") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            OutlinedTextField(
                value = entry.translation,
                onValueChange = { entry = entry.copy(translation = it) },
                label = { Text("Translation") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            OutlinedTextField(
                value = entry.exampleSentence,
                onValueChange = { entry = entry.copy(exampleSentence = it) },
                label = { Text("Example sentence") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            OutlinedTextField(
                value = entry.notes,
                onValueChange = { entry = entry.copy(notes = it) },
                label = { Text("Personal notes") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )

            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End) {
                Button(onClick = {
                    scope.launch {
                        repository.save(entry)
                        navController.popBackStack()
                    }
                }) { Text("Save") }
            }
        }
    }
}
