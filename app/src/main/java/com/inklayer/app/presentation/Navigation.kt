package com.inklayer.app.presentation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.inklayer.app.presentation.screens.AnnotationLibraryScreen
import com.inklayer.app.presentation.screens.HomeScreen
import com.inklayer.app.presentation.screens.NotesScreen
import com.inklayer.app.presentation.screens.SettingsScreen
import com.inklayer.app.presentation.screens.StickyNotesScreen
import com.inklayer.app.vocabulary.VocabularyAddEditScreen
import com.inklayer.app.vocabulary.VocabularyScreen

@Composable
fun AppNavHost(
    startDestination: String,
    hasOverlayPermission: () -> Boolean,
    requestOverlayPermission: () -> Unit,
    startOverlay: () -> Unit,
    stopOverlay: () -> Unit
) {
    val navController: NavHostController = rememberNavController()
    NavHost(navController = navController, startDestination = startDestination) {
        composable("home") {
            HomeScreen(
                navController = navController,
                hasOverlayPermission = hasOverlayPermission,
                requestOverlayPermission = requestOverlayPermission,
                startOverlay = startOverlay,
                stopOverlay = stopOverlay
            )
        }
        composable("library") { AnnotationLibraryScreen(navController) }
        composable("sticky") { StickyNotesScreen(navController) }
        composable("vocabulary") { VocabularyScreen(navController) }
        composable("notes") { NotesScreen(navController) }
        composable("vocabulary_add") { VocabularyAddEditScreen(navController, entryId = null) }
        composable("vocabulary_edit/{id}") { backStackEntry ->
            VocabularyAddEditScreen(navController, entryId = backStackEntry.arguments?.getString("id"))
        }
        composable("settings") { SettingsScreen(navController) }
    }
}
