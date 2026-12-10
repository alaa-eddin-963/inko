package com.inklayer.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs against an in-memory Room database (Robolectric/instrumentation-style JVM test). */
@RunWith(AndroidJUnit4::class)
class VocabularyRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: VocabularyRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        repository = VocabularyRepository(db.vocabularyDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun savingAnEntryMakesItObservable() = runBlocking {
        val entry = repository.newEntry().copy(word = "Entscheidung", translation = "decision")
        repository.save(entry)

        val all = repository.observeAll().first()
        assertEquals(1, all.size)
        assertEquals("Entscheidung", all.first().word)
    }

    @Test
    fun markingLearnedPersists() = runBlocking {
        val entry = repository.newEntry().copy(word = "lernen")
        repository.save(entry)
        val saved = repository.observeAll().first().first()

        repository.setLearned(saved, true)

        val updated = repository.observeAll().first().first()
        assertTrue(updated.isLearned)
    }

    @Test
    fun deletingRemovesEntry() = runBlocking {
        val entry = repository.newEntry().copy(word = "löschen")
        repository.save(entry)
        val saved = repository.observeAll().first().first()

        repository.delete(saved)

        assertEquals(0, repository.observeAll().first().size)
    }
}
