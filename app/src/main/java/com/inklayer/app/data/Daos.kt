package com.inklayer.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM annotations ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations WHERE id = :id")
    suspend fun getById(id: String): AnnotationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AnnotationEntity)

    @Delete
    suspend fun delete(entity: AnnotationEntity)
}

@Dao
interface StickyNoteDao {
    @Query("SELECT * FROM sticky_notes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<StickyNoteEntity>>

    @Query("SELECT * FROM sticky_notes")
    suspend fun getAllOnce(): List<StickyNoteEntity>

    @Query("SELECT * FROM sticky_notes WHERE id = :id")
    suspend fun getById(id: String): StickyNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: StickyNoteEntity)

    @Delete
    suspend fun delete(entity: StickyNoteEntity)
}

@Dao
interface VocabularyDao {
    @Query("SELECT * FROM vocabulary_entries ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<VocabularyEntryEntity>>

    @Query(
        "SELECT * FROM vocabulary_entries WHERE " +
            "(:language IS NULL OR language = :language) AND " +
            "(word LIKE '%' || :query || '%' OR translation LIKE '%' || :query || '%') " +
            "ORDER BY createdAt DESC"
    )
    fun search(query: String, language: String?): Flow<List<VocabularyEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: VocabularyEntryEntity)

    @Update
    suspend fun update(entity: VocabularyEntryEntity)

    @Delete
    suspend fun delete(entity: VocabularyEntryEntity)

    @Query("SELECT * FROM vocabulary_collections ORDER BY createdAt DESC")
    fun observeCollections(): Flow<List<VocabularyCollectionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollection(entity: VocabularyCollectionEntity)
}

@Dao
interface TextNoteDao {
    @Query("SELECT * FROM text_notes ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<TextNoteEntity>>

    @Query("SELECT * FROM text_notes WHERE text LIKE '%' || :query || '%' ORDER BY isPinned DESC, updatedAt DESC")
    fun search(query: String): Flow<List<TextNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TextNoteEntity)

    @Query("DELETE FROM text_notes WHERE id = :id")
    suspend fun deleteById(id: String)
}
