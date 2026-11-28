package com.hopeone.ollibudget

import com.hopeone.ollibudget.data.BudgetEntry
import com.hopeone.ollibudget.data.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class DailySalesTest {
    @Test
    fun groupsOnlyDailySalesInTheSelectedMonth() {
        val day = LocalDate.of(2026, 11, 5).toEpochDay()
        val row = BudgetEntry(type = TransactionType.DAILY_SALES.code, day = day, description = "홀", amount = 2_000)
        val entries = listOf(
            row, row.copy(amount = 3_000),
            row.copy(type = TransactionType.SALES.code, amount = 4_000),
            row.copy(type = TransactionType.PURCHASE.code, amount = 5_000),
            row.copy(day = LocalDate.of(2026, 12, 1).toEpochDay(), amount = 6_000)
        )
        assertEquals(listOf(StatBar("2026-11-05", 5_000.toBigInteger())), dailySales(entries, YearMonth.of(2026, 11)))
    }
}
