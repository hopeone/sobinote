package com.hopeone.ollibudget

import com.hopeone.ollibudget.data.LastPaymentMethod
import com.hopeone.ollibudget.data.PaymentMethod
import com.hopeone.ollibudget.data.TransactionType
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class SecondRevisionTest {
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
}
