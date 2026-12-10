package com.inklayer.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

data class TextNote(
    val id: String,
    val text: String,
    val isPinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

class TextNoteRepository(private val dao: TextNoteDao) {

    fun observe(query: String = ""): Flow<List<TextNote>> =
        (if (query.isBlank()) dao.observeAll() else dao.search(query.trim())).map { list -> list.map { it.toModel() } }

    /** Saves a new note with [text]; returns it. */
    suspend fun add(text: String): TextNote {
        val now = System.currentTimeMillis()
        val note = TextNote(UUID.randomUUID().toString(), text, isPinned = false, createdAt = now, updatedAt = now)
        save(note)
        return note
    }

    suspend fun save(note: TextNote) {
        dao.upsert(TextNoteEntity(note.id, note.text, note.isPinned, note.createdAt, note.updatedAt))
    }

    suspend fun update(note: TextNote, text: String) = save(note.copy(text = text, updatedAt = System.currentTimeMillis()))

    suspend fun setPinned(note: TextNote, pinned: Boolean) = save(note.copy(isPinned = pinned))

    suspend fun delete(note: TextNote) = dao.deleteById(note.id)

    private fun TextNoteEntity.toModel() = TextNote(id, text, isPinned, createdAt, updatedAt)
}
