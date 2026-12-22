package com.hopeone.ollibudget

import com.hopeone.ollibudget.data.BudgetEntry
import com.hopeone.ollibudget.data.TransactionType
import java.time.LocalDate
import java.time.YearMonth

// 날짜 셀은 일요일부터 마지막 주 토요일까지 만든다. 인접 달 날짜도 선택할 수 있다.
internal fun calendarDays(month: YearMonth): List<LocalDate> {
    val first = month.atDay(1)
    val offset = first.dayOfWeek.value % 7
    val size = (offset + month.lengthOfMonth() + 6) / 7 * 7
    return List(size) { first.plusDays((it - offset).toLong()) }
}

// Room에서 이미 구독 중인 거래를 거래일 구간으로 한 번만 걸러 매출을 제외한다.
internal fun cashEntries(entries: List<BudgetEntry>, first: LocalDate, last: LocalDate): List<BudgetEntry> {
    val days = first.toEpochDay()..last.toEpochDay()
    return entries.filter { it.day in days && HomeSummary.BALANCE.includes(it.type) }
}

// Long 범위를 넘는 합계가 음수로 뒤집히지 않도록 범위 초과 시 표시값을 비운다.
internal data class CashTotals(val income: Long?, val expense: Long?) {
    val balance: Long? get() = if (income != null && expense != null) income - expense else null
}

internal fun cashTotals(rows: List<BudgetEntry>): CashTotals {
    fun total(type: TransactionType): Long? {
        var sum = 0L
        for (row in rows) {
            if (row.type != type.code) continue
            if (row.amount > Long.MAX_VALUE - sum) return null
            sum += row.amount
        }
        return sum
    }
    return CashTotals(total(TransactionType.SALES), total(TransactionType.PURCHASE))
}
