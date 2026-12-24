package com.hopeone.ollibudget

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.lazy.LazyColumn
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
    entries: List<BudgetEntry>, categories: List<Category>, methods: List<PaymentMethod>, vendors: List<Vendor>, annual: () -> Unit
) {
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var view by rememberSaveable { mutableIntStateOf(0) }
    var methodType by rememberSaveable { mutableStateOf(TransactionType.PURCHASE) }
    val month = YearMonth.parse(monthText)
    val labels = listOf("월별 추이", "카테고리별 지출", "거래처별 지출", "거래수단별", "매출")
    val totals = remember(entries, month) { monthTotals(entries, month) }
    val monthly = remember(entries, month) { entries.filter { YearMonth.from(LocalDate.ofEpochDay(it.day)) == month } }
    val sections = remember(entries, categories, methods, vendors, month, view, methodType) {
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.weight(1f)) { Choice("분석", labels.indices.toList(), view, { labels[it] }) { view = it } }
        TextButton(annual) { Text("연간 통계") }
    }
    if (view == 3) Choice("거래 유형", TransactionType.entries, methodType, { it.label }) { methodType = it }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            SummaryAmounts(totals)
            if (monthly.isEmpty()) Text("이 달에 등록된 거래가 없습니다.")
            else {
                // 같은 기준으로 비교하고 두 금액이 모두 0이어도 나눗셈을 안전하게 처리한다.
                val scale = maxOf(totals.income, totals.expense, BigInteger.ONE).toDouble()
                listOf(HomeSummary.INCOME, HomeSummary.EXPENSE).forEach { field ->
                    Text(field.label, style = MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator(progress = { (field.amount(totals).toDouble() / scale).toFloat() },
                        modifier = Modifier.fillMaxWidth().height(12.dp), color = homeAmountColor(field == HomeSummary.EXPENSE))
                }
            }
        }
        sections.forEachIndexed { index, (title, bars) ->
            item(key = "heading-$index") { Text(title, style = MaterialTheme.typography.titleMedium) }
            if (bars.isEmpty()) item(key = "empty-$index") { Text("표시할 거래가 없습니다.") }
            if (view == 1 && totals.expense.signum() > 0) item {
                Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Canvas(Modifier.size(166.dp).padding(16.dp)) {
                        var angle = -90f
                        bars.forEachIndexed { i, bar ->
                            val sweep = (360 * expenseShare(bar.value, totals.expense)).toFloat()
                            drawArc(sliceColor(i), angle, sweep, false, style = Stroke(24.dp.toPx()))
                            angle += sweep
                        }
                    }
                    Text("지출 비중")
                }
            }
            val maximum = bars.maxOfOrNull { it.value.abs().toDouble() }?.coerceAtLeast(1.0) ?: 1.0
            items(bars.size) { i ->
                val row = bars[i]
                val percent = if (view == 1) " · %.1f%%".format(java.util.Locale.KOREA, 100 * expenseShare(row.value, totals.expense)) else ""
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(row.label + percent, Modifier.weight(1f))
                        Text("${money(row.value)}원", Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    LinearProgressIndicator(
                        progress = { (row.value.abs().toDouble() / maximum).toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (view == 1) sliceColor(i) else if (row.value.signum() < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private fun groupAmounts(entries: List<BudgetEntry>, group: (BudgetEntry) -> Long?, label: (Long?) -> String): List<StatBar> =
    entries.groupBy(group).map { (id, rows) -> StatBar(label(id), rows.fold(BigInteger.ZERO) { total, row -> total + row.amount.toBigInteger() }) }
        .sortedByDescending { it.value }

// 원 단위 합산을 마친 뒤 그래프를 그릴 때만 실수로 변환한다.
internal fun expenseShare(value: BigInteger, total: BigInteger): Double =
    if (total.signum() <= 0) 0.0 else value.toDouble() / total.toDouble()

private fun sliceColor(index: Int) = Color.hsv((42f + index * 137.5f) % 360f, 0.62f, 0.79f)
