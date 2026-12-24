package com.hopeone.ollibudget

import com.hopeone.ollibudget.data.BudgetEntry
import com.hopeone.ollibudget.data.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class MonthlyTotalsTest {
    private fun entry(type: TransactionType, date: String, amount: Long) =
        BudgetEntry(type = type.code, day = LocalDate.parse(date).toEpochDay(), description = "테스트", amount = amount)

    @Test
    fun dailySalesAndOtherMonthsAreExcluded() {
        val entries = listOf(
            entry(TransactionType.SALES, "2026-11-01", 5_000),
            entry(TransactionType.PURCHASE, "2026-11-30", 2_000),
            entry(TransactionType.DAILY_SALES, "2026-11-01", 9_000),
            entry(TransactionType.SALES, "2026-10-31", 7_000),
            entry(TransactionType.PURCHASE, "2026-12-01", 8_000)
        )
        val totals = monthTotals(entries, YearMonth.of(2026, 11))
        assertEquals(MonthTotals(5_000.toBigInteger(), 2_000.toBigInteger(), 9_000.toBigInteger()), totals)
        assertEquals(3_000L.toBigInteger(), totals.balance)
    }

    @Test
    fun emptyMonthAndNegativeBalances() {
        val month = YearMonth.of(2026, 11)
        assertEquals(MonthTotals(), monthTotals(emptyList(), month))
        assertEquals((-1_000L).toBigInteger(), monthTotals(listOf(entry(TransactionType.PURCHASE, "2026-11-30", 1_000)), month).balance)
    }
    @Test
    fun monthlySumCanExceedTheRangeOfOneTransaction() {
        val month = YearMonth.of(2026, 11)
        val a = entry(TransactionType.SALES, "2026-11-01", Long.MAX_VALUE)
        assertEquals(Long.MAX_VALUE.toBigInteger() * 2.toBigInteger(), monthTotals(listOf(a, a), month).balance)
    }

    @Test fun categorySharesHandleZeroAndLargeTotals() {
        val amount = Long.MAX_VALUE.toBigInteger()
        assertEquals(0.0, expenseShare(amount, 0L.toBigInteger()), 0.0)
        assertEquals(0.5, expenseShare(amount, amount + amount), 0.00001)
    }

    @Test fun annualReportKeepsEmptyMonthsAndExcludesSalesAndOtherYears() {
        val months = annualMonths(listOf(
            entry(TransactionType.SALES, "2026-01-01", 100),
            entry(TransactionType.PURCHASE, "2026-12-31", 150),
            entry(TransactionType.DAILY_SALES, "2026-12-31", 900),
            entry(TransactionType.SALES, "2027-01-01", 800)
        ), 2026)
        assertEquals((12 downTo 1).toList(), months.keys.map { it.monthValue })
        assertEquals(MonthTotals(), months[YearMonth.of(2026, 2)])
        assertEquals(150.toBigInteger(), months.values.first().expense)
        assertEquals(100.toBigInteger(), months.values.last().income)
        assertEquals((-50).toBigInteger(), annualTotal(months.values).balance)
        assertEquals(MonthTotals(), annualTotal(annualMonths(emptyList(), 2026).values))
    }

    @Test fun categoryRankingAndDetailsKeepTypeAndMonthSeparate() {
        val month = YearMonth.of(2026, 12)
        val type = TransactionType.PURCHASE
        val rows = (1L..7L).map { entry(type, "2026-12-01", it).copy(categoryId = it) } +
            listOf(entry(type, "2026-12-31", 2).copy(categoryId = 7),
                entry(type, "2026-11-30", 99), entry(TransactionType.SALES, "2026-12-01", 11),
                entry(TransactionType.DAILY_SALES, "2026-12-01", 100))
        val ranked = categoryAmounts(rows, month, type)
        assertEquals(7, ranked.size)
        assertEquals(2, ranked.first().rows.size)
        assertEquals(listOf(9, 6, 5, 4, 3, 3).map { it.toBigInteger() }, donutAmounts(ranked))
        assertEquals(5, donutAmounts(ranked.take(5)).size)
        assertEquals(0.3, expenseShare(ranked.first().amount, 30.toBigInteger()), 0.00001)
        assertEquals(11.toBigInteger(), categoryAmounts(rows, month, TransactionType.SALES).single().amount)
        assertEquals(0, categoryAmounts(rows, month.plusMonths(1), type).size)
        val zero = categoryAmounts(listOf(entry(type, "2026-12-03", 0)), month, type).single().amount
        assertEquals(0.0, expenseShare(zero, zero), 0.0)
    }
}
