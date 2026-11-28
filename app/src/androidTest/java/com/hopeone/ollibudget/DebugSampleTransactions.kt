package com.hopeone.ollibudget

import android.content.ContentValues
import android.content.pm.ApplicationInfo
import android.database.sqlite.SQLiteDatabase
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hopeone.ollibudget.data.BudgetDatabase
import com.hopeone.ollibudget.data.TransactionType
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DebugSampleTransactions {
    @Test
    fun manageSamples() = runBlocking {
        val mode = InstrumentationRegistry.getArguments().getString("sampleTransactions")
        assumeTrue(mode in listOf("seed", "ensure", "delete"))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
        val database = BudgetDatabase.get(context)
        val dao = database.budgetDao()

        database.withTransaction {
            val sql = database.openHelper.writableDatabase
            // 설명이나 메모를 편집해도 생성된 거래 ID만 정확하게 식별한다.
            sql.execSQL("CREATE TABLE IF NOT EXISTS debug_sample_entry_ids (id INTEGER PRIMARY KEY)")
            if (mode == "ensure") {
                val existingCounts = sql.query(
                    "SELECT type, COUNT(*) FROM entries WHERE id IN (SELECT id FROM debug_sample_entry_ids) GROUP BY type"
                ).use { cursor ->
                    buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getInt(1)) }
                }
                if (existingCounts == TransactionType.entries.associate { it.code to 10 }) {
                    android.util.Log.i("BudgetSamples", "기존 테스트 거래 30건을 그대로 유지했습니다.")
                    return@withTransaction
                }
            }
            sql.execSQL("DELETE FROM entries WHERE id IN (SELECT id FROM debug_sample_entry_ids)")
            sql.execSQL("DELETE FROM debug_sample_entry_ids")
            val existing = dao.entries().first()
            if (mode != "delete") {
                dao.seedDefaults()
                val categories = dao.categories().first().groupBy { it.type }
                val methods = dao.paymentMethods().first().groupBy { it.type }
                val today = LocalDate.now()
                val zone = ZoneId.systemDefault()
                val random = Random(today.toEpochDay())
                descriptions.forEach { (type, names) ->
                    val typeCategories = categories.getValue(type.code).let { rows ->
                        rows.filter { it.active }.ifEmpty { rows }
                    }
                    val typeMethods = methods.getValue(type.code).let { rows ->
                        rows.filter { it.active }.ifEmpty { rows }
                    }
                    names.forEachIndexed { index, name ->
                        val day = today.withDayOfMonth(1 + index * (today.dayOfMonth - 1) / names.lastIndex)
                        val savedAt = day.atTime(8 + (index * 3 + type.ordinal) % 14, (index * 17 + 5) % 60)
                            .atZone(zone).toInstant().toEpochMilli()
                        val values = ContentValues().apply {
                            put("type", type.code)
                            put("day", day.toEpochDay())
                            put("description", "[테스트] $name")
                            put("amount", random.nextLong(45, 4_501) * 100)
                            put("categoryId", typeCategories[index % typeCategories.size].id)
                            put("paymentMethodId", typeMethods[index % typeMethods.size].id)
                            put("memo", "화면 및 기능 확인용 임의 거래")
                            put("savedAt", savedAt)
                        }
                        val id = sql.insert("entries", SQLiteDatabase.CONFLICT_ABORT, values)
                        sql.execSQL("INSERT INTO debug_sample_entry_ids (id) VALUES (?)", arrayOf(id))
                    }
                }
            }
            val sampleIds = sql.query("SELECT id FROM debug_sample_entry_ids").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getLong(0)) }
            }
            val all = dao.entries().first()
            assertEquals(existing, all.filterNot { it.id in sampleIds })
            val counts = all.filter { it.id in sampleIds }.groupingBy { it.type }.eachCount()
            assertEquals(if (mode != "delete") TransactionType.entries.associate { it.code to 10 } else emptyMap(), counts)
        }
    }

    private val descriptions = mapOf(
        TransactionType.SALES to listOf("카드 정산", "배달 정산", "점심 현금 수입", "주말 카드 정산", "예약금 입금",
            "포장 결제 수령", "단체 주문 정산", "저녁 현금 수입", "배달앱 주간 정산", "행사 매장 수입"),
        TransactionType.PURCHASE to listOf("양파 20kg", "돼지고기 12kg", "달걀 4판", "춘장 14kg", "쌀 20kg",
            "전기요금", "매장 임대료", "포장 용기", "주방 세제", "행주와 장갑"),
        TransactionType.DAILY_SALES to listOf("점심 홀 판매", "저녁 홀 판매", "주말 배달 판매", "점심 포장 판매", "저녁 배달 판매",
            "단체 예약 판매", "평일 홀 판매", "야간 포장 판매", "주말 홀 판매", "특선 메뉴 판매")
    )
}
