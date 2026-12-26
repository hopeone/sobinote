package com.hopeone.ollibudget

import com.hopeone.ollibudget.data.Category
import com.hopeone.ollibudget.data.LastPaymentMethod
import com.hopeone.ollibudget.data.PaymentMethod
import com.hopeone.ollibudget.data.TransactionType
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class SecondRevisionTest {
    @Test fun newEntriesPreferNamedActiveRowsWithinTheirType() {
        val income = TransactionType.SALES
        val expense = TransactionType.PURCHASE
        val categories = listOf(
            Category(1, income.code, "기타"), Category(2, expense.code, "식자재"),
            Category(3, income.code, " 카드사\t정 산 "), Category(4, expense.code, "양념")
        )
        val methods = listOf(
            PaymentMethod(5, income.code, "카드"), PaymentMethod(6, expense.code, "현금"),
            PaymentMethod(7, income.code, "현금"), PaymentMethod(8, expense.code, "카드")
        )
        assertEquals(EntryDefaults(3L, 7L), entryDefaults(income, categories, methods))
        assertEquals(EntryDefaults(4L, 8L), entryDefaults(expense, categories, methods))
        assertNull(entryDefaults(TransactionType.DAILY_SALES, categories, methods))
    }

    @Test fun missingDefaultsUseFirstActiveRowInDisplayOrderOrNull() {
        val type = TransactionType.PURCHASE
        val categories = listOf(Category(1, type.code, "양념", active = false),
            Category(9, type.code, "기타"), Category(3, type.code, "육류"))
        val methods = listOf(PaymentMethod(4, type.code, "카드", active = false),
            PaymentMethod(6, type.code, "현금"))
        assertEquals(EntryDefaults(9L, 6L), entryDefaults(type, categories, methods))
        assertEquals(EntryDefaults(null, null), entryDefaults(type, categories.take(1), emptyList()))
        assertEquals(EntryDefaults(null, null), entryDefaults(TransactionType.SALES, categories, methods))
    }

    @Test
    fun summaryFiltersAndRegistrationTypesUseTheSameMapping() {
        val income = TransactionType.SALES
        val expense = TransactionType.PURCHASE
        val sales = TransactionType.DAILY_SALES
        assertEquals(listOf("수입", "지출", "합계", "매출"), HomeSummary.entries.map { it.label })
        assertEquals(listOf(income, expense, null, sales), HomeSummary.entries.map { it.newType })
        assertEquals(listOf(income, expense), TransactionType.entries.filter { HomeSummary.BALANCE.includes(it.code) })
        assertEquals(listOf(income), TransactionType.entries.filter { HomeSummary.INCOME.includes(it.code) })
        assertEquals(listOf(expense), TransactionType.entries.filter { HomeSummary.EXPENSE.includes(it.code) })
        assertEquals(listOf(sales), TransactionType.entries.filter { HomeSummary.SALES.includes(it.code) })
    }

    @Test
    fun paymentDefaultIsIndependentByTypeAndSkipsInactiveRows() {
        val income = TransactionType.SALES
        val expense = TransactionType.PURCHASE
        val last = listOf(LastPaymentMethod(income.code, 1), LastPaymentMethod(expense.code, 2))
        val methods = listOf(
            PaymentMethod(id = 1, type = income.code, name = "카드"),
            PaymentMethod(id = 2, type = expense.code, name = "현금", active = false)
        )
        assertEquals(1L, defaultPaymentMethod(income, last, methods))
        assertNull(defaultPaymentMethod(expense, last, methods))
        assertNull(defaultPaymentMethod(TransactionType.DAILY_SALES, last, methods))
    }

    @Test
    fun paymentDetailsUseKoreanAmPmAndOmitUnknownTime() {
        val zone = ZoneId.of("Asia/Seoul")
        val morning = Instant.parse("2026-11-28T00:15:00Z").toEpochMilli()
        val afternoon = Instant.parse("2026-11-28T05:25:00Z").toEpochMilli()
        assertEquals("카드 오전 9:15", paymentDetails("카드", morning, zone))
        assertEquals("계좌이체 오후 2:25", paymentDetails("계좌이체", afternoon, zone))
        assertEquals("현금", paymentDetails("현금", null, zone))
        assertEquals("", paymentDetails(null, null, zone))
    }

    @Test
    fun entrySubtitleOmitsSeparatorsForMissingValues() {
        assertEquals("현금 오후 4:17 · 배달료", entrySubtitle("현금 오후 4:17", "배달료"))
        assertEquals("현금", entrySubtitle("현금", "  "))
        assertEquals("배달료", entrySubtitle("", "배달료"))
        assertEquals("", entrySubtitle("", ""))
    }
}
