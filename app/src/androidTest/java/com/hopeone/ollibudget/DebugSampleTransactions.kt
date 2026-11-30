package com.hopeone.ollibudget

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hopeone.ollibudget.data.BudgetDatabase
import com.hopeone.ollibudget.data.BudgetEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

// 이전 개발 설치에서 추적한 ID만 지워지는지 임시 DB로 검사한다.
@RunWith(AndroidJUnit4::class)
class LegacySampleCleanupTest {
    @Test fun removesTrackedRowsOnly() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext, BudgetDatabase::class.java
        ).build()
        try {
            val dao = db.budgetDao()
            dao.seedDefaults()
            dao.insertEntries(listOf(
                BudgetEntry(1L, "purchase", 1L, "[테스트] 직접 등록한 거래", 100L),
                BudgetEntry(2L, "purchase", 1L, "이름을 수정한 샘플", 200L)
            ))
            db.openHelper.writableDatabase.execSQL("CREATE TABLE debug_sample_entry_ids (id INTEGER PRIMARY KEY)")
            db.openHelper.writableDatabase.execSQL("INSERT INTO debug_sample_entry_ids VALUES (2)")
            db.removeLegacySamples()
            db.removeLegacySamples()
            assertEquals(listOf(1L), dao.entries().first().map { it.id })
        } finally { db.close() }
    }
}
