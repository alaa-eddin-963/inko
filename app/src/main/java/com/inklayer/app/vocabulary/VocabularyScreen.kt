package com.inklayer.app.vocabulary

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.inklayer.app.InkLayerApp
import com.inklayer.app.core.Clipboard
import com.inklayer.app.data.VocabularyEntry
import com.inklayer.app.data.VocabularyRepository
import com.inklayer.app.presentation.components.EmptyState
import com.inklayer.app.presentation.components.InkTopBar
import kotlinx.coroutines.launch

/** Languages offered as quick filters and as one-tap choices when adding a word. */
val LANGUAGES = listOf("German", "English", "Arabic", "Other")
private const val ALL = "All"

@Composable
fun VocabularyScreen(navController: NavHostController) {
    val context = LocalContext.current
    val repository = remember(context) {
        VocabularyRepository((context.applicationContext as InkLayerApp).database.vocabularyDao())
    }
    var query by remember { mutableStateOf("") }
    var languageFilter by remember { mutableStateOf(ALL) }
    val scope = rememberCoroutineScope()

    val entries by repository.search(query, languageFilter.takeIf { it != ALL })
        .collectAsState(initial = emptyList())
    val all by repository.observeAll().collectAsState(initial = emptyList())

    Scaffold(
        topBar = { InkTopBar("Vocabulary", onBack = { navController.popBackStack() }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { navController.navigate("vocabulary_add") },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("Add word") }
            )
        }
    ) { padding ->
        if (all.isEmpty()) {
            EmptyState(
                Icons.Filled.MenuBook,
                "No words yet",
                "Collect words while you read: tap ⋯ → Add vocabulary word on the floating toolbar, or tap Add word here.",
                Modifier.padding(padding)
            )
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                val learned = all.count { it.isLearned }
                Text(
                    "${all.size} words · $learned learned",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search words or translations") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (listOf(ALL) + LANGUAGES).forEach { lang ->
                        FilterChip(
                            selected = languageFilter == lang,
                            onClick = { languageFilter = lang },
                            label = { Text(lang) }
                        )
                    }
                }
            }
            if (entries.isEmpty()) {
                Text(
                    "No words match.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    modifier = Modifier.padding(24.dp)
                )
            }
            LazyColumn(
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(entries, key = { it.id }) { entry ->
                    WordCard(
                        entry,
                        onOpen = { navController.navigate("vocabulary_edit/${entry.id}") },
                        onToggleLearned = { scope.launch { repository.setLearned(entry, !entry.isLearned) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun WordCard(entry: VocabularyEntry, onOpen: () -> Unit, onToggleLearned: () -> Unit) {
    val context = LocalContext.current
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.clickable(onClick = onOpen).padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(entry.word, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (entry.language.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(entry.language, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (entry.translation.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(entry.translation, style = MaterialTheme.typography.bodyMedium)
                }
                if (entry.exampleSentence.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "“${entry.exampleSentence}”",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = { Clipboard.copy(context, entry.word) }) {
                Icon(
                    Icons.Filled.ContentCopy,
                    contentDescription = "Copy word",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onToggleLearned) {
                Icon(
                    if (entry.isLearned) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = if (entry.isLearned) "Learned" else "Mark as learned",
                    tint = if (entry.isLearned) Color(0xFF2EC4B6) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}
