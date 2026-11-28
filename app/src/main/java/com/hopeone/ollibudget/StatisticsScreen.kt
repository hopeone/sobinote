package com.hopeone.ollibudget

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hopeone.ollibudget.data.*
import java.time.LocalDate
import java.time.YearMonth
import java.math.BigInteger

internal data class StatBar(val label: String, val value: BigInteger)

internal fun dailySales(entries: List<BudgetEntry>, month: YearMonth): List<StatBar> = entries
    .filter { it.type == TransactionType.DAILY_SALES.code && YearMonth.from(LocalDate.ofEpochDay(it.day)) == month }
    .groupBy { it.day }
    .toSortedMap()
    .map { (day, rows) -> StatBar(LocalDate.ofEpochDay(day).toString(), rows.fold(BigInteger.ZERO) { total, row -> total + row.amount.toBigInteger() }) }

@Composable
internal fun StatisticsScreen(
    entries: List<BudgetEntry>, categories: List<Category>, methods: List<PaymentMethod>, vendors: List<Vendor>
) {
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var view by rememberSaveable { mutableIntStateOf(0) }
    var methodType by rememberSaveable { mutableStateOf(TransactionType.PURCHASE) }
    val month = YearMonth.parse(monthText)
    val labels = listOf("월별 추이", "카테고리별 지출", "거래처별 지출", "거래수단별", "매출")
    val sections = remember(entries, categories, methods, vendors, month, view, methodType) {
        val monthly = entries.filter { YearMonth.from(LocalDate.ofEpochDay(it.day)) == month }
        val expenses = monthly.filter { it.type == TransactionType.PURCHASE.code }
        when (view) {
            0 -> {
                val start = month.minusMonths(5)
                val months = (0L..5L).map { start.plusMonths(it) }
                val trend = months.map { it.toString() to monthTotals(entries, it) }
                listOf(
                    "월별 수입" to trend.map { (label, totals) -> StatBar(label, totals.income) },
                    "월별 지출" to trend.map { (label, totals) -> StatBar(label, totals.expense) },
                    "월별 합계" to trend.map { (label, totals) -> StatBar(label, totals.balance) }
                )
            }
            1 -> listOf(labels[view] to groupAmounts(expenses, BudgetEntry::categoryId) { id ->
                categories.firstOrNull { it.id == id }?.let { it.name + if (it.active) "" else " (삭제됨)" } ?: "미분류"
            })
            2 -> listOf(labels[view] to groupAmounts(expenses, BudgetEntry::vendorId) { id ->
                vendors.firstOrNull { it.id == id }?.let { it.name + if (it.active) "" else " (삭제됨)" } ?: "미선택"
            })
            3 -> listOf("${methodType.label} 거래수단별" to groupAmounts(monthly.filter { it.type == methodType.code }, BudgetEntry::paymentMethodId) { id ->
                methods.firstOrNull { it.id == id }?.let { it.name + if (it.active) "" else " (삭제됨)" } ?: "미선택"
            })
            else -> {
                val days = dailySales(entries, month)
                listOf("월 매출 ${money(days.fold(BigInteger.ZERO) { total, row -> total + row.value })}원" to days)
            }
        }
    }
    MonthStepper(month) { monthText = it.toString() }
    Choice("통계", labels.indices.toList(), view, { labels[it] }) { view = it }
    if (view == 3) Choice("거래 유형", TransactionType.entries, methodType, { it.label }) { methodType = it }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        sections.forEachIndexed { index, (title, bars) ->
            item(key = "heading-$index") { Text(title, style = MaterialTheme.typography.titleMedium) }
            if (bars.isEmpty()) item(key = "empty-$index") { Text("표시할 거래가 없습니다.") }
            val maximum = bars.maxOfOrNull { it.value.abs().toDouble() }?.coerceAtLeast(1.0) ?: 1.0
            items(bars) { row ->
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(row.label, Modifier.weight(1f))
                        Text("${money(row.value)}원")
                    }
                    LinearProgressIndicator(
                        progress = { (row.value.abs().toDouble() / maximum).toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (row.value.signum() < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private fun groupAmounts(entries: List<BudgetEntry>, group: (BudgetEntry) -> Long?, label: (Long?) -> String): List<StatBar> =
    entries.groupBy(group).map { (id, rows) -> StatBar(label(id), rows.fold(BigInteger.ZERO) { total, row -> total + row.amount.toBigInteger() }) }
        .sortedByDescending { it.value }
