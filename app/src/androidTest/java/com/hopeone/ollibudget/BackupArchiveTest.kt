package com.hopeone.ollibudget

import android.content.ContextWrapper
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hopeone.ollibudget.data.BudgetDatabase
import com.hopeone.ollibudget.data.BudgetEntry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

// 실제 사용자 DB와 분리된 Room 인스턴스로 복원 반복과 충돌 보호를 검사한다.
@RunWith(AndroidJUnit4::class)
class BackupArchiveTest {
    @Test fun restoreAddsMissingEntriesAndRejectsConflicts() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Room.inMemoryDatabaseBuilder(context, BudgetDatabase::class.java).build()
        val destination = Room.inMemoryDatabaseBuilder(context, BudgetDatabase::class.java).build()
        val root = File(context.cacheDir, "archive-test-${UUID.randomUUID()}").apply { mkdirs() }
        val archive = File(root, "test.zip")
        fun isolated(name: String) = object : ContextWrapper(context) {
            override fun getFilesDir(): File = File(root, name).apply { mkdirs() }
        }
        val sourceContext = isolated("source")
        val destinationContext = isolated("destination")
        val photo = File(File(sourceContext.filesDir, "receipts").apply { mkdirs() }, "receipt.jpg")
        photo.writeBytes(byteArrayOf(1, 2, 3, 4))
        try {
            source.budgetDao().seedDefaults()
            destination.budgetDao().seedDefaults()
            val category = source.budgetDao().categories().first().first { it.type == "purchase" }
            val row = BudgetEntry(1L, "purchase", 20000, "테스트용 원본", 500L, categoryId = category.id, receiptName = photo.name)
            source.budgetDao().insertEntries(listOf(row, row.copy(id = 2, amount = 600)))
            BackupArchive(sourceContext, source).write(archive)
            val restore = BackupArchive(destinationContext, destination)
            restore.restore(archive)
            restore.restore(archive)
            assertEquals(2, destination.budgetDao().entries().first().size)
            assertArrayEquals(photo.readBytes(), File(destinationContext.filesDir, "receipts/${photo.name}").readBytes())

            destination.budgetDao().updateEntry(row.copy(amount = 700))
            val before = destination.budgetDao().entries().first()
            val failure = runCatching { restore.restore(archive) }.exceptionOrNull()
            assertTrue(failure is BackupConflict)
            assertEquals(before, destination.budgetDao().entries().first())
        } finally {
            source.close()
            destination.close()
            root.deleteRecursively()
        }
    }
}
