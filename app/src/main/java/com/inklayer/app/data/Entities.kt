package com.inklayer.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A saved screen annotation: the underlying screenshot composited with ink, plus the raw strokes. */
@Entity(tableName = "annotations")
data class AnnotationEntity(
    @PrimaryKey val id: String,
    val imagePath: String,
    val strokesJson: String,
    val createdAt: Long,
    val width: Int,
    val height: Int
)

@Entity(tableName = "sticky_notes")
data class StickyNoteEntity(
    @PrimaryKey val id: String,
    val strokesJson: String,
    val x: Float,
    val y: Float,
    val widthDp: Float,
    val heightDp: Float,
    val colorArgb: Long,
    val isPinned: Boolean,
    val isMinimized: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "vocabulary_collections")
data class VocabularyCollectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long
)

@Entity(tableName = "vocabulary_entries")
data class VocabularyEntryEntity(
    @PrimaryKey val id: String,
    val word: String,
    val language: String,
    val translation: String,
    val exampleSentence: String,
    val notes: String,
    val collectionId: String?,
    val isLearned: Boolean,
    val createdAt: Long
)

/** A saved piece of text (from the selection menu, the clipboard or typed), easy to copy back. */
@Entity(tableName = "text_notes")
data class TextNoteEntity(
    @PrimaryKey val id: String,
    val text: String,
    val isPinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)
