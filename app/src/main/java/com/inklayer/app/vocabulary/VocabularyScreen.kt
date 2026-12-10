package com.inklayer.app.vocabulary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import com.inklayer.app.data.VocabularyRepository
import kotlinx.coroutines.launch

private val LANGUAGES = listOf("All", "German", "English", "Arabic", "Other")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabularyScreen(navController: NavHostController) {
    val context = LocalContext.current
    val repository = remember(context) {
        VocabularyRepository((context.applicationContext as InkLayerApp).database.vocabularyDao())
    }
    var query by remember { mutableStateOf("") }
    var languageFilter by remember { mutableStateOf("All") }
    var expanded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val entries by repository.search(query, languageFilter.takeIf { it != "All" })
        .collectAsState(initial = emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Vocabulary") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { navController.navigate("vocabulary_add") }) {
                Icon(Icons.Filled.Add, contentDescription = "Add word")
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(12.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search") },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LANGUAGES.forEach { lang ->
                    androidx.compose.material3.FilterChip(
                        selected = languageFilter == lang,
                        onClick = { languageFilter = lang },
                        label = { Text(lang) }
                    )
                }
            }

            LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
                items(entries, key = { it.id }) { entry ->
                    Card(
                        onClick = { navController.navigate("vocabulary_edit/${entry.id}") },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                    ) {
                        Row(
                            Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("${entry.word} (${entry.language})")
                                Text(entry.translation)
                            }
                            Checkbox(
                                checked = entry.isLearned,
                                onCheckedChange = { checked ->
                                    scope.launch { repository.setLearned(entry, checked) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
