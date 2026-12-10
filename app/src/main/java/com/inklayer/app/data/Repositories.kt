package com.inklayer.app.data

import com.inklayer.app.core.InkStroke
import com.inklayer.app.core.StrokeSerializer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

data class Annotation(
    val id: String,
    val imagePath: String,
    val strokes: List<InkStroke>,
    val createdAt: Long,
    val width: Int,
    val height: Int
)

class AnnotationRepository(private val dao: AnnotationDao) {
    fun observeAll(): Flow<List<Annotation>> =
        dao.observeAll().map { list -> list.map { it.toModel() } }

    suspend fun save(imagePath: String, strokes: List<InkStroke>, width: Int, height: Int): Annotation {
        val entity = AnnotationEntity(
            id = UUID.randomUUID().toString(),
            imagePath = imagePath,
            strokesJson = StrokeSerializer.toJson(strokes),
            createdAt = System.currentTimeMillis(),
            width = width,
            height = height
        )
        dao.upsert(entity)
        return entity.toModel()
    }

    /** Deletes the record and its saved image file. */
    suspend fun delete(annotation: Annotation) {
        dao.getById(annotation.id)?.let { dao.delete(it) }
        runCatching { java.io.File(annotation.imagePath).delete() }
    }

    private fun AnnotationEntity.toModel() = Annotation(
        id = id,
        imagePath = imagePath,
        strokes = StrokeSerializer.fromJson(strokesJson),
        createdAt = createdAt,
        width = width,
        height = height
    )
}

data class StickyNote(
    val id: String,
    val strokes: List<InkStroke>,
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

class StickyNoteRepository(private val dao: StickyNoteDao) {
    fun observeAll(): Flow<List<StickyNote>> =
        dao.observeAll().map { list -> list.map { it.toModel() } }

    suspend fun getAllOnce(): List<StickyNote> = dao.getAllOnce().map { it.toModel() }

    suspend fun save(note: StickyNote) {
        dao.upsert(
            StickyNoteEntity(
                id = note.id,
                strokesJson = StrokeSerializer.toJson(note.strokes),
                x = note.x,
                y = note.y,
                widthDp = note.widthDp,
                heightDp = note.heightDp,
                colorArgb = note.colorArgb,
                isPinned = note.isPinned,
                isMinimized = note.isMinimized,
                createdAt = note.createdAt,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun delete(note: StickyNote) {
        dao.getById(note.id)?.let { dao.delete(it) }
    }

    fun newNote(x: Float, y: Float): StickyNote {
        val now = System.currentTimeMillis()
        return StickyNote(
            id = UUID.randomUUID().toString(),
            strokes = emptyList(),
            x = x,
            y = y,
            widthDp = 220f,
            heightDp = 220f,
            colorArgb = 0xFFFCE38A,
            isPinned = false,
            isMinimized = false,
            createdAt = now,
            updatedAt = now
        )
    }

    private fun StickyNoteEntity.toModel() = StickyNote(
        id = id,
        strokes = StrokeSerializer.fromJson(strokesJson),
        x = x,
        y = y,
        widthDp = widthDp,
        heightDp = heightDp,
        colorArgb = colorArgb,
        isPinned = isPinned,
        isMinimized = isMinimized,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

data class VocabularyEntry(
    val id: String,
    val word: String,
    val language: String,
    val translation: String,
    val exampleSentence: String,
    val notes: String,
    val collectionId: String?,
    val isLearned: Boolean,
    val createdAt: Long
)

class VocabularyRepository(private val dao: VocabularyDao) {
    fun observeAll(): Flow<List<VocabularyEntry>> =
        dao.observeAll().map { list -> list.map { it.toModel() } }

    fun search(query: String, language: String?): Flow<List<VocabularyEntry>> =
        dao.search(query, language).map { list -> list.map { it.toModel() } }

    suspend fun save(entry: VocabularyEntry) {
        dao.upsert(
            VocabularyEntryEntity(
                id = entry.id,
                word = entry.word,
                language = entry.language,
                translation = entry.translation,
                exampleSentence = entry.exampleSentence,
                notes = entry.notes,
                collectionId = entry.collectionId,
                isLearned = entry.isLearned,
                createdAt = entry.createdAt
            )
        )
    }

    suspend fun setLearned(entry: VocabularyEntry, learned: Boolean) {
        save(entry.copy(isLearned = learned))
    }

    suspend fun delete(entry: VocabularyEntry) {
        dao.delete(
            VocabularyEntryEntity(
                id = entry.id,
                word = entry.word,
                language = entry.language,
                translation = entry.translation,
                exampleSentence = entry.exampleSentence,
                notes = entry.notes,
                collectionId = entry.collectionId,
                isLearned = entry.isLearned,
                createdAt = entry.createdAt
            )
        )
    }

    fun newEntry(): VocabularyEntry = VocabularyEntry(
        id = UUID.randomUUID().toString(),
        word = "",
        language = "German",
        translation = "",
        exampleSentence = "",
        notes = "",
        collectionId = null,
        isLearned = false,
        createdAt = System.currentTimeMillis()
    )

    private fun VocabularyEntryEntity.toModel() = VocabularyEntry(
        id = id,
        word = word,
        language = language,
        translation = translation,
        exampleSentence = exampleSentence,
        notes = notes,
        collectionId = collectionId,
        isLearned = isLearned,
        createdAt = createdAt
    )
}
