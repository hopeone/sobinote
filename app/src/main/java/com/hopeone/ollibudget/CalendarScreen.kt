package com.hopeone.ollibudget

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hopeone.ollibudget.data.*
import java.time.LocalDate
import java.time.YearMonth

// 밝은 바탕과 어두운 바탕에서 각각 읽기 쉬운 입출금 색상을 사용한다.
@Composable
private fun cashColor(expense: Boolean): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (expense) {
        if (dark) Color(0xFFFF8B78) else Color(0xFFD44332)
    } else if (dark) Color(0xFF80BAFF) else Color(0xFF166AC5)
}

// 가용 폭에 맞춰 크기를 줄이고 긴 금액은 줄바꿈한다. 달력 안에서만 원 단위를 생략한다.
@Composable
private fun Amount(
    value: Long?, color: Color = MaterialTheme.colorScheme.onSurface,
    size: Int = 16, cell: Boolean = false, center: Boolean = false
) {
    BasicText(
        if (value == null) "범위 초과" else money(value) + if (cell) "" else "원",
        modifier = Modifier.fillMaxWidth(),
        style = LocalTextStyle.current.copy(color = color, fontWeight = FontWeight.SemiBold,
            fontSize = size.sp, lineHeight = (size + 4).sp,
            textAlign = if (center) TextAlign.Center else TextAlign.End),
        softWrap = true,
        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = size.sp, stepSize = 0.5.sp)
    )
}

@Composable
private fun TotalsRow(totals: CashTotals) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        listOf("수입" to totals.income, "지출" to totals.expense, "합계" to totals.balance)
            .forEachIndexed { index, (label, amount) ->
                Column(Modifier.weight(1f).padding(horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, style = MaterialTheme.typography.labelMedium)
                    Amount(amount, if (index == 2) MaterialTheme.colorScheme.onSurface else cashColor(index == 1),
                        center = true)
                }
            }
    }
    HorizontalDivider()
}

// 통계와 달력에서 같은 연도 선택기를 사용하고 달력에서만 월도 선택한다.
@Composable
private fun PeriodHeader(period: YearMonth, annual: Boolean, change: (YearMonth) -> Unit, more: () -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val unit = if (annual) "해" else "달"
    fun step(delta: Long) = change(if (annual) period.plusYears(delta) else period.plusMonths(delta))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ step(-1) }) { Icon(painterResource(R.drawable.ic_budget_back), "이전 $unit") }
        TextButton({ picking = true }, Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
            Text(if (annual) "${period.year}년" else "${period.year}년 ${period.monthValue}월",
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
        IconButton({ step(1) }) { Icon(painterResource(R.drawable.ic_budget_back), "다음 $unit", Modifier.rotate(180f)) }
        if (!annual) TextButton({ change(YearMonth.now()) }, contentPadding = PaddingValues(0.dp)) { Text("오늘") }
        TextButton(more, contentPadding = PaddingValues(horizontal = 6.dp)) {
            Text(if (annual) "상세 통계" else "거래내역")
        }
    }
    if (picking) {
        var year by rememberSaveable { mutableStateOf(period.year.toString()) }
        var month by rememberSaveable { mutableIntStateOf(period.monthValue) }
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(if (annual) "연도 선택" else "연월 선택") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(year, { if (it.length <= 4 && it.all(Char::isDigit)) year = it },
                        label = { Text("연도") }, singleLine = true)
                    if (!annual) Choice("월", (1..12).toList(), month, { "${it}월" }) { month = it }
                }
            },
            confirmButton = {
                TextButton({
                    change(YearMonth.of(year.toInt(), month))
                    picking = false
                }, enabled = year.toIntOrNull() in 1..9999) { Text("확인") }
            },
            dismissButton = { TextButton({ picking = false }) { Text("취소") } }
        )
    }
}

@Composable
internal fun AnnualScreen(entries: List<BudgetEntry>, more: () -> Unit, open: (YearMonth) -> Unit) {
    var year by rememberSaveable { mutableIntStateOf(YearMonth.now().year) }
    val january = YearMonth.of(year, 1)
    val rows = remember(entries, year) {
        cashEntries(entries, january.atDay(1), january.plusMonths(11).atEndOfMonth())
    }
    val months = remember(rows) { rows.groupBy { LocalDate.ofEpochDay(it.day).monthValue }.mapValues { cashTotals(it.value) } }
    PeriodHeader(january, true, { year = it.year }, more)
    TotalsRow(remember(rows) { cashTotals(rows) })
    LazyColumn(Modifier.fillMaxSize()) {
        items(12) { index ->
            val month = 12 - index
            val totals = months[month] ?: CashTotals(0, 0)
            Row(Modifier.fillMaxWidth().clickable { open(YearMonth.of(year, month)) }
                .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${month}월", Modifier.weight(0.5f), fontWeight = FontWeight.Bold)
                Box(Modifier.weight(1f).padding(end = 10.dp)) { Amount(totals.income, cashColor(false)) }
                Column(Modifier.weight(1f)) {
                    Amount(totals.expense, cashColor(true))
                    Amount(totals.balance, size = 12)
                }
            }
            HorizontalDivider()
        }
    }
}

private const val weekdays = "일월화수목금토"

@Composable
private fun weekdayColor(index: Int) = when (index) {
    0 -> cashColor(true)
    6 -> cashColor(false)
    else -> MaterialTheme.colorScheme.onSurface
}

@Composable
internal fun CalendarScreen(
    entries: List<BudgetEntry>, categories: List<Category>, methods: List<PaymentMethod>,
    month: YearMonth, change: (YearMonth) -> Unit, more: () -> Unit, edit: (Long) -> Unit,
    canAdd: Boolean, add: (Long, TransactionType) -> Unit
) {
    val today = LocalDate.now()
    var selectedDay by rememberSaveable {
        mutableLongStateOf((if (YearMonth.from(today) == month) today else month.atDay(1)).toEpochDay())
    }
    LaunchedEffect(month) {
        if (YearMonth.from(LocalDate.ofEpochDay(selectedDay)) != month) selectedDay = month.atDay(1).toEpochDay()
    }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val dates = remember(month) { calendarDays(month) }
    val groups = remember(entries, month) {
        val days = dates.first().toEpochDay()..dates.last().toEpochDay()
        entries.filter { it.day in days }.groupBy { it.day }
    }
    val selectedRows = groups[selectedDay].orEmpty()
    fun select(date: LocalDate) {
        change(YearMonth.from(date))
        selectedDay = date.toEpochDay()
    }
    PeriodHeader(month, false, { next ->
        select(if (next == YearMonth.from(today)) today else next.atDay(1))
    }, more)
    TotalsRow(remember(entries, month) { cashTotals(cashEntries(entries, month.atDay(1), month.atEndOfMonth())) })
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        weekdays.forEachIndexed { index, day ->
            Text(day.toString(), Modifier.weight(1f), color = weekdayColor(index),
                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        }
    }
    Box(Modifier.fillMaxSize().pointerInput(month) {
        var distance = 0f
        detectHorizontalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
            if (kotlin.math.abs(distance) > 48.dp.toPx()) change(month.plusMonths(if (distance < 0) 1 else -1))
        }) { _, dx -> distance += dx }
    }) {
        key(month) {
            EntryList(selectedRows, categories, methods, edit, flatHome = true, calendar = true) {
                dates.chunked(7).forEach { week ->
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        week.forEachIndexed { index, date ->
                            val current = YearMonth.from(date) == month
                            val active = date.toEpochDay() == selectedDay
                            val items = groups[date.toEpochDay()].orEmpty()
                            Column(Modifier.weight(1f).heightIn(min = 58.dp).fillMaxHeight()
                                .border(0.25.dp, MaterialTheme.colorScheme.outlineVariant)
                                .alpha(if (current || active) 1f else 0.42f)
                                .semantics { contentDescription = date.toString(); selected = active }
                                .clickable { select(date) }) {
                                Text(date.dayOfMonth.toString(), Modifier.fillMaxWidth()
                                    .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .padding(horizontal = 3.dp, vertical = 2.dp),
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else weekdayColor(index),
                                    style = MaterialTheme.typography.labelMedium)
                                if (items.isNotEmpty()) {
                                    val totals = remember(items) { cashTotals(items) }
                                    Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
                                        if (totals.income != 0L) Amount(totals.income, cashColor(false), 11, true)
                                        else Spacer(Modifier.height(15.dp))
                                        if (totals.expense != 0L) Amount(totals.expense, cashColor(true), 11, true)
                                        if (totals.income != 0L && totals.expense != 0L) Amount(totals.balance, size = 11, cell = true)
                                    }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val date = LocalDate.ofEpochDay(selectedDay)
                    IconButton({ select(date.minusDays(1)) }) {
                        Icon(painterResource(R.drawable.ic_budget_back), "이전 날")
                    }
                    Text("${date.monthValue}월 ${date.dayOfMonth}일", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    IconButton({ select(date.plusDays(1)) }) {
                        Icon(painterResource(R.drawable.ic_budget_back), "다음 날", Modifier.rotate(180f))
                    }
                    TextButton({ choosing = true }, enabled = canAdd) { Text("거래 추가") }
                }
                SummaryAmounts(monthTotals(selectedRows, month))
                HorizontalDivider(Modifier.padding(top = 6.dp))
            }
        }
    }
    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false }, title = { Text("거래 추가") },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TransactionType.entries.forEach { type ->
                    TextButton({ choosing = false; add(selectedDay, type) }, enabled = canAdd) {
                        Text(type.label, color = if (type == TransactionType.DAILY_SALES) MaterialTheme.colorScheme.primary else cashColor(type == TransactionType.PURCHASE))
                    }
                }
            }
        },
        confirmButton = { TextButton({ choosing = false }) { Text("취소") } }
    )
}
