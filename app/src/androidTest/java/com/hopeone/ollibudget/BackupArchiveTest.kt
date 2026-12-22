package com.hopeone.ollibudget

import android.content.ContextWrapper
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hopeone.ollibudget.data.BudgetDatabase
import com.hopeone.ollibudget.data.BudgetEntry
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import org.json.JSONObject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

// 실제 사용자 DB와 분리된 Room 인스턴스로 교체, 안전 백업과 롤백를 검사한다.
@RunWith(AndroidJUnit4::class)
class BackupArchiveTest {
    @Test fun restoreReplacesOnlyAfterVerifiedSafetyBackup() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Room.inMemoryDatabaseBuilder(context, BudgetDatabase::class.java).build()
        val destination = Room.inMemoryDatabaseBuilder(context, BudgetDatabase::class.java).build()
        val root = File(context.cacheDir, "archive-test-${UUID.randomUUID()}").apply { mkdirs() }
        val archive = File(root, "test.zip")
        fun isolated(name: String) = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = File(root, "$name-private").apply { mkdirs() }
            override fun getSharedPreferences(key: String, mode: Int) =
                super.getSharedPreferences("${root.name}-$name-$key", mode)
            override fun getFilesDir(): File = File(root, name).apply { mkdirs() }
        }
        val sourceContext = isolated("source")
        val destinationContext = isolated("destination")
        val photo = File(File(sourceContext.filesDir, "receipts").apply { mkdirs() }, "receipt.jpg")
        photo.outputStream().use {
            android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888)
                .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        try {
            source.budgetDao().seedDefaults()
            destination.budgetDao().seedDefaults()
            val category = source.budgetDao().categories().first().first { it.type == "purchase" }
            val row = BudgetEntry(1L, "purchase", 20000, "테스트용 원본", 500L, categoryId = category.id, savedAt = 123456L, receiptName = photo.name)
            source.budgetDao().insertEntries(listOf(row, row.copy(id = 2, amount = 600)))
            val sourceArchive = BackupArchive(sourceContext, source)
            val info = sourceArchive.write(archive)
            assertEquals(2, info.count)
            assertEquals(archive.length(), info.bytes)
            val restore = BackupArchive(destinationContext, destination)
            val original = row.copy(amount = 700, receiptName = null, categoryId = null)
            destination.budgetDao().insertEntries(listOf(original))
            val before = listOf(original)

            // 이전 형식은 동일한 테이블과 사진을 쓰되 metadata가 없다.
            fun variant(name: String, change: (JSONObject) -> Unit): File {
                val file = File(root, name)
                ZipFile(archive).use { input ->
                    ZipOutputStream(file.outputStream()).use { output ->
                        for (entry in input.entries().asSequence()) {
                            output.putNextEntry(ZipEntry(entry.name))
                            val bytes = input.getInputStream(entry).use { it.readBytes() }
                            if (entry.name == "budget.json") {
                                val json = JSONObject(String(bytes, Charsets.UTF_8))
                                json.put("version", 1)
                                json.remove("metadata")
                                change(json)
                                output.write(json.toString().toByteArray())
                            } else output.write(bytes)
                            output.closeEntry()
                        }
                    }
                }
                return file
            }
            val broken = File(root, "broken.zip").apply { writeBytes(archive.readBytes().copyOf(30)) }
            val empty = variant("empty.zip") { it.put("entries", org.json.JSONArray()) }
            val bad = variant("bad.zip") { it.put("version", 99) }
            for (file in listOf(broken, empty, bad)) {
                assertTrue(runCatching { restore.restore(file) }.isFailure)
                assertEquals(before, destination.budgetDao().restoreSnapshot())
            }
            assertTrue(runCatching { restore.restore(archive, emptyList()) }.exceptionOrNull() is ChangedData)
            val block = File(destinationContext.noBackupFilesDir, "safety").apply { writeText("blocked") }
            assertTrue(runCatching { restore.restore(archive) }.exceptionOrNull() is SafetyFailure)
            assertEquals(before, destination.budgetDao().restoreSnapshot())
            check(block.delete())

            val db = destination.openHelper.writableDatabase
            db.execSQL("CREATE TRIGGER fail_restore BEFORE INSERT ON entries BEGIN SELECT RAISE(ABORT,'test'); END")
            assertTrue(runCatching { restore.restore(archive) }.isFailure)
            assertEquals(before, destination.budgetDao().restoreSnapshot())
            db.execSQL("DROP TRIGGER fail_restore")

            restore.restore(variant("legacy.zip") {})
            assertEquals(source.budgetDao().restoreSnapshot(), destination.budgetDao().restoreSnapshot())
            val safety = restore.localFiles().first()
            restore.restore(safety)
            assertEquals(before, destination.budgetDao().restoreSnapshot())
            restore.restore(archive)
            assertEquals(source.budgetDao().restoreSnapshot(), destination.budgetDao().restoreSnapshot())
            assertArrayEquals(photo.readBytes(), File(destinationContext.filesDir, "receipts/${photo.name}").readBytes())
        } finally {
            source.close()
            destination.close()
            root.deleteRecursively()
        }
    }
}
