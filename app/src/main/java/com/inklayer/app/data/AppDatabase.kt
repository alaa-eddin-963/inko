package com.inklayer.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AnnotationEntity::class,
        StickyNoteEntity::class,
        VocabularyCollectionEntity::class,
        VocabularyEntryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun annotationDao(): AnnotationDao
    abstract fun stickyNoteDao(): StickyNoteDao
    abstract fun vocabularyDao(): VocabularyDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "inklayer.db"
                ).build().also { instance = it }
            }
    }
}
