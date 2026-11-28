package com.hopeone.ollibudget

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hopeone.ollibudget.data.BudgetDatabase
import com.hopeone.ollibudget.data.TransactionType
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BudgetMigrationTest {
    @Test
    fun upgradesVersionOne() = verifyLegacyUpgrade(1)

    @Test
    fun upgradesVersionTwo() = verifyLegacyUpgrade(2)

    private fun verifyLegacyUpgrade(version: Int) = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "migration-${UUID.randomUUID()}.db"
        val schema = instrumentation.context.assets.open(
            "com.hopeone.ollibudget.data.BudgetDatabase/$version.json"
        ).bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        try {
            val path = context.getDatabasePath(name)
            path.parentFile?.mkdirs()
            SQLiteDatabase.openOrCreateDatabase(path, null).use { sqlite ->
                val entities = schema.getJSONArray("entities")
                for (index in 0 until entities.length()) {
                    val entity = entities.getJSONObject(index)
                    val table = entity.getString("tableName")
                    sqlite.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                    val indices = entity.optJSONArray("indices")
                    for (indexNumber in 0 until (indices?.length() ?: 0)) {
                        val indexSql = checkNotNull(indices).getJSONObject(indexNumber).getString("createSql")
                        sqlite.execSQL(indexSql.replace("\${TABLE_NAME}", table))
                    }
                }
                val type = TransactionType.PURCHASE.code
                sqlite.execSQL(
                    "INSERT INTO payment_methods (id, type, name, position, active) VALUES (?, ?, ?, ?, ?)",
                    arrayOf(10L, type, "카드", 0, 1)
                )
                sqlite.execSQL(
                    "INSERT INTO entries (type, day, description, amount, memo, paymentMethodId) VALUES (?, ?, ?, ?, ?, ?)",
                    arrayOf(type, 123L, "기존 식재료", 30_000L, "기존 메모", 10L)
                )
                if (version == 2) sqlite.execSQL("UPDATE entries SET receiptName = 'legacy.jpg'")
                sqlite.version = version
            }
            val database = Room.databaseBuilder(context, BudgetDatabase::class.java, name)
                .addMigrations(BudgetDatabase.migration1To2, BudgetDatabase.migration2To3)
                .build()
            try {
                val row = database.budgetDao().entries().first().single()
                assertEquals(30_000L, row.amount)
                assertEquals("기존 식재료", row.description)
                assertEquals("기존 메모", row.memo)
                assertEquals(if (version == 2) "legacy.jpg" else null, row.receiptName)
                val last = database.budgetDao().lastPaymentMethods().first().single()
                assertEquals(TransactionType.PURCHASE.code, last.type)
                assertEquals(10L, last.methodId)
                assertNull(row.savedAt)
            } finally {
                database.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
