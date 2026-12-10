package com.inklayer.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AnnotationEntity::class,
        StickyNoteEntity::class,
        VocabularyCollectionEntity::class,
        VocabularyEntryEntity::class,
        TextNoteEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun annotationDao(): AnnotationDao
    abstract fun stickyNoteDao(): StickyNoteDao
    abstract fun vocabularyDao(): VocabularyDao
    abstract fun textNoteDao(): TextNoteDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        /** Version 2 adds the text_notes table; existing data is kept. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `text_notes` (`id` TEXT NOT NULL, `text` TEXT NOT NULL, " +
                        "`isPinned` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "inklayer.db"
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}
