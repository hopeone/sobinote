package com.hopeone.ollibudget

import com.hopeone.ollibudget.ui.theme.AppColors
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
private fun cashColor(expense: Boolean): Color = homeAmountColor(expense)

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
internal fun PeriodHeader(period: YearMonth, annual: Boolean, change: (YearMonth) -> Unit,
                          more: (() -> Unit)? = null, details: (() -> Unit)? = null) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val unit = if (annual) "해" else "달"
    fun step(delta: Long) = change(if (annual) period.plusYears(delta) else period.plusMonths(delta))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ step(-1) }) { Icon(painterResource(R.drawable.ic_budget_back), "이전 $unit") }
        TextButton({ picking = true }, Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
            Text(if (annual) "${period.year}년" else "${period.year}년 ${period.monthValue}월",
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
        }
        IconButton({ step(1) }) { Icon(painterResource(R.drawable.ic_budget_back), "다음 $unit", Modifier.rotate(180f)) }
        if (!annual && more != null) TextButton({ change(YearMonth.now()) }, contentPadding = PaddingValues(0.dp)) { Text("오늘") }
        if (more != null) TextButton(more, contentPadding = PaddingValues(horizontal = 6.dp)) {
            Text(if (annual) "상세 통계" else "거래내역")
        }
        if (details != null) TextButton(details) { Text("상세 통계") }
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

// 거래일 기준으로 한 해를 먼저 나누고, 기존 월 집계의 정수 계산을 그대로 사용한다.
internal fun annualMonths(entries: List<BudgetEntry>, year: Int): Map<YearMonth, MonthTotals> {
    val january = YearMonth.of(year, 1)
    val grouped = cashEntries(entries, january.atDay(1), january.plusMonths(11).atEndOfMonth())
        .groupBy { YearMonth.from(LocalDate.ofEpochDay(it.day)) }
    return (12 downTo 1).associate { number ->
        val month = YearMonth.of(year, number)
        month to monthTotals(grouped[month].orEmpty(), month)
    }
}

internal fun annualTotal(months: Collection<MonthTotals>) =
    MonthTotals(months.sumOf { it.income }, months.sumOf { it.expense })

@Composable
internal fun ReportCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(14.dp), content = content)
    }
}

@Composable
internal fun AnnualScreen(entries: List<BudgetEntry>, more: () -> Unit, open: (YearMonth) -> Unit) {
    var year by rememberSaveable { mutableIntStateOf(YearMonth.now().year) }
    val months = remember(entries, year) { annualMonths(entries, year) }
    val total = annualTotal(months.values)
    val palette = MaterialTheme.colorScheme
    val digits = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    val small = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
    val income = cashColor(false)
    val expense = cashColor(true)
    PeriodHeader(YearMonth.of(year, 1), true, { year = it.year }, more)
    key(year) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 12.dp)) {
            item {
                ReportCard {
                    listOf("수입" to total.income, "지출" to total.expense, "합계" to total.balance)
                        .forEachIndexed { index, (label, value) ->
                            if (index == 2) HorizontalDivider(Modifier.padding(vertical = 6.dp))
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Text(label, color = palette.onSurfaceVariant)
                                Text("${money(value)}원", Modifier.weight(1f), textAlign = TextAlign.End,
                                    style = digits.copy(fontSize = 17.sp), fontWeight = FontWeight.Bold,
                                    color = when (index) { 0 -> income; 1 -> expense; else -> palette.onSurface })
                            }
                        }
                }
            }
            months.forEach { (month, totals) ->
                item(key = month.monthValue) {
                    val mm = month.monthValue.toString().padStart(2, '0')
                    Row(Modifier.fillMaxWidth().clickable { open(month) }.padding(vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(0.34f)) {
                            Text("${month.monthValue}월", style = digits, fontWeight = FontWeight.Bold)
                            Text("$mm.01 ~ $mm.${month.lengthOfMonth()}", style = small, color = palette.onSurfaceVariant)
                        }
                        Column(Modifier.weight(0.66f), horizontalAlignment = Alignment.End) {
                            // 큰 글꼴이나 긴 금액은 숫자를 자르지 않고 다음 줄로 넘긴다.
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                                Text("${money(totals.income)}원", Modifier.semantics { contentDescription = "수입" },
                                    style = digits, color = income, textAlign = TextAlign.End)
                                Text("${money(totals.expense)}원", Modifier.semantics { contentDescription = "지출" },
                                    style = digits, color = expense, textAlign = TextAlign.End)
                            }
                            Text("합계 ${money(totals.balance)}원", style = small, textAlign = TextAlign.End,
                                color = if (totals.balance.signum() == 0) AppColors.TextSecondary else AppColors.TextPrimary)
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp)
                }
            }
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
