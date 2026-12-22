package com.hopeone.ollibudget

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import java.time.format.DateTimeFormatter

// 밝은 바탕과 어두운 바탕에서 각각 읽기 쉬운 입출금 색상을 사용한다.
@Composable
private fun cashColor(expense: Boolean): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (expense) {
        if (dark) Color(0xFFFF8B78) else Color(0xFFD44332)
    } else if (dark) Color(0xFF80BAFF) else Color(0xFF166AC5)
}

// 가용 폭에 맞춰 한 줄 안에서 크기를 줄인다. 달력 안에서만 원 단위를 생략한다.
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
        maxLines = 1, softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 1.sp, maxFontSize = size.sp, stepSize = 0.5.sp)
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
    // 편집 화면을 닫으면 선택했던 일별 상세가 최신 Room 목록으로 다시 열린다.
    var selectedDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val today = LocalDate.now()
    val dates = remember(month) { calendarDays(month) }
    val rows = remember(entries, month) { cashEntries(entries, month.atDay(1), month.atEndOfMonth()) }
    val groups = remember(rows) { rows.groupBy { it.day } }
    fun select(date: LocalDate) {
        change(YearMonth.from(date))
        selectedDay = date.toEpochDay()
    }
    PeriodHeader(month, false, change, more)
    TotalsRow(remember(rows) { cashTotals(rows) })
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        weekdays.forEachIndexed { index, day ->
            Text(day.toString(), Modifier.weight(1f), color = weekdayColor(index),
                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(month) {
        var distance = 0f
        detectHorizontalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
            if (kotlin.math.abs(distance) > 48.dp.toPx()) change(month.plusMonths(if (distance < 0) 1 else -1))
        }) { _, dx -> distance += dx }
    }) {
        // 작은 창에서는 한 주의 최소 높이를 확보하고 세로 스크롤을 허용한다.
        val weekHeight = maxHeight / (dates.size / 7)
        key(month) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                dates.chunked(7).forEach { week ->
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        week.forEachIndexed { index, date ->
                            val current = YearMonth.from(date) == month
                            val active = date == today
                            val items = groups[date.toEpochDay()].orEmpty()
                            Column(Modifier.weight(1f).heightIn(min = weekHeight.coerceAtLeast(76.dp)).fillMaxHeight()
                                .border(0.25.dp, MaterialTheme.colorScheme.outlineVariant)
                                .alpha(if (current || active) 1f else 0.42f)
                                .semantics { contentDescription = date.toString(); selected = active }
                                .clickable { select(date) }) {
                                Text(date.dayOfMonth.toString(), Modifier.fillMaxWidth()
                                    .background(if (active) Color(0xFF41487B) else Color.Transparent)
                                    .padding(horizontal = 3.dp, vertical = 2.dp),
                                    color = if (active) Color.White else weekdayColor(index),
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
            }
        }
    }
    selectedDay?.let { day ->
        DaySheet(LocalDate.ofEpochDay(day), groups[day].orEmpty(), categories, methods,
            ::select, { selectedDay = null }, edit, canAdd) { add(day, it) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySheet(
    date: LocalDate, rows: List<BudgetEntry>, categories: List<Category>, methods: List<PaymentMethod>,
    move: (LocalDate) -> Unit, close: () -> Unit, edit: (Long) -> Unit,
    canAdd: Boolean, add: (TransactionType) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val totals = remember(rows) { cashTotals(rows) }
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    val methodNames = remember(methods) { methods.associate { it.id to it.name } }
    // 기본 절반 높이 대신 콘텐츠 높이를 70%로 열고 손잡이로 전체 높이를 전환한다.
    ModalBottomSheet(onDismissRequest = close, dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight(if (expanded) 1f else 0.70f).padding(horizontal = 12.dp)) {
            Box(Modifier.fillMaxWidth().clickable(onClickLabel = if (expanded) "축소" else "전체 확장") {
                expanded = !expanded
            }.pointerInput(Unit) {
                var drag = 0f
                detectVerticalDragGestures(onDragStart = { drag = 0f }, onDragEnd = {
                    if (drag < -20.dp.toPx()) expanded = true
                    if (drag > 32.dp.toPx()) close()
                }) { _, dy -> drag += dy }
            }, contentAlignment = Alignment.Center) { BottomSheetDefaults.DragHandle() }
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${date.dayOfMonth}일 ${weekdays[date.dayOfWeek.value % 7]}요일", fontWeight = FontWeight.Bold)
                    Text(date.format(DateTimeFormatter.ofPattern("yyyy.MM")), style = MaterialTheme.typography.labelSmall)
                }
                Box(Modifier.weight(1f).padding(end = 4.dp)) { Amount(totals.income, cashColor(false)) }
                Box(Modifier.weight(1f)) { Amount(totals.expense, cashColor(true)) }
            }
            HorizontalDivider()
            key(date) {
                LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                    if (rows.isEmpty()) item {
                        Text("등록된 거래가 없습니다.", Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            textAlign = TextAlign.Center)
                    }
                    items(rows, key = { it.id }) { row ->
                        Row(Modifier.fillMaxWidth().clickable { edit(row.id) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(categoryNames[row.categoryId] ?: "미분류", Modifier.weight(0.7f),
                                style = MaterialTheme.typography.bodySmall)
                            Column(Modifier.weight(1.2f).padding(horizontal = 6.dp)) {
                                Text(row.description)
                                val details = paymentDetails(methodNames[row.paymentMethodId], row.savedAt)
                                if (details.isNotBlank()) Text(details, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Box(Modifier.weight(1f)) {
                                Amount(row.amount, cashColor(row.type == TransactionType.PURCHASE.code))
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ move(date.minusDays(1)) }) { Icon(painterResource(R.drawable.ic_budget_back), "이전 날짜") }
                IconButton({ move(date.plusDays(1)) }) {
                    Icon(painterResource(R.drawable.ic_budget_back), "다음 날짜", Modifier.rotate(180f))
                }
                Spacer(Modifier.weight(1f))
                TextButton(close) { Text("닫기") }
                Button({ choosing = true }, enabled = canAdd, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text("거래 추가")
                }
            }
        }
    }
    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false }, title = { Text("거래 추가") },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(TransactionType.SALES, TransactionType.PURCHASE).forEach { type ->
                    TextButton({ choosing = false; add(type) }, enabled = canAdd) {
                        Text(type.label, color = cashColor(type == TransactionType.PURCHASE))
                    }
                }
            }
        },
        confirmButton = { TextButton({ choosing = false }) { Text("취소") } }
    )
}
