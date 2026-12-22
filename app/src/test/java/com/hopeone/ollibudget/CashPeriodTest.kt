package com.hopeone.ollibudget

import com.hopeone.ollibudget.data.BudgetEntry
import com.hopeone.ollibudget.data.TransactionType.*
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class CashPeriodTest {
    @Test fun periodsUseTradeDayAndExcludeDailySales() {
        val feb = YearMonth.of(2024, 2)
        val day = feb.atEndOfMonth()
        val rows = listOf(
            BudgetEntry(type = SALES.code, day = day.toEpochDay(), description = "", amount = 3_000_000_000L, savedAt = 1),
            BudgetEntry(type = PURCHASE.code, day = day.toEpochDay(), description = "", amount = 4_000_000_000L),
            BudgetEntry(type = DAILY_SALES.code, day = day.toEpochDay(), description = "", amount = 999),
            BudgetEntry(type = SALES.code, day = feb.atDay(1).toEpochDay(), description = "", amount = 100),
            BudgetEntry(type = PURCHASE.code, day = day.plusDays(1).toEpochDay(), description = "", amount = 50),
            BudgetEntry(type = SALES.code, day = feb.plusMonths(11).atDay(1).toEpochDay(), description = "", amount = 1)
        )
        val daily = cashEntries(rows, day, day)
        assertEquals(2, daily.size)
        assertEquals(CashTotals(3_000_000_000L, 4_000_000_000L), cashTotals(daily))
        assertEquals(-999_999_900L, cashTotals(cashEntries(rows, feb.atDay(1), day)).balance)
        assertEquals(-999_999_950L, cashTotals(cashEntries(rows, day.withDayOfYear(1), day.withDayOfYear(366))).balance)
        assertNull(cashTotals(listOf(rows.first().copy(amount = Long.MAX_VALUE), rows.first())).income)
    }

    @Test fun weeksIncludeLeapDayAndCrossYear() {
        val feb = YearMonth.of(2024, 2)
        assertTrue(feb.atDay(29) in calendarDays(feb))
        val december = calendarDays(YearMonth.of(2023, 12))
        assertEquals(42, december.size)
        assertEquals("2023-11-26", december.first().toString())
        assertEquals("2024-01-06", december.last().toString())
    }
}
