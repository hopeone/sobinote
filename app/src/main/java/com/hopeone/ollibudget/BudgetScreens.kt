package com.hopeone.ollibudget

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import com.hopeone.ollibudget.ui.theme.BudgetStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hopeone.ollibudget.data.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.YearMonth
import java.text.NumberFormat
import java.util.Locale

// 홈 집계와 등록 유형 버튼에서 같은 수입·지출 강조색을 사용한다.
internal val IncomeBlue = Color(0xFF1565C0)
internal val ExpenseRed = Color(0xFFC62828)

internal fun money(amount: Number): String = NumberFormat.getIntegerInstance(Locale.KOREA).format(amount)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateField(
    day: Long, compact: Boolean = false,
    trigger: (@Composable (Boolean, () -> Unit) -> Unit)? = null, onChange: (Long) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (trigger != null) trigger(open) { open = true }
    else OutlinedButton(onClick = { open = true }, contentPadding = if (compact) CompactButtonPadding else ButtonDefaults.ContentPadding) { Text(LocalDate.ofEpochDay(day).toString()) }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = day * 86_400_000)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = {
                state.selectedDateMillis?.let { onChange(Math.floorDiv(it, 86_400_000L)) }
                open = false
            }) { Text("선택") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("취소") } }
        ) { DatePicker(state) }
    }
}

@Composable
internal fun <T> Choice(label: String, values: List<T>, selected: T, title: (T) -> String, compact: Boolean = false, change: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, contentPadding = if (compact) CompactButtonPadding else ButtonDefaults.ContentPadding) { Text("$label · ${title(selected)}") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            values.forEach { value ->
                DropdownMenuItem(text = { Text(title(value)) }, onClick = { change(value); open = false })
            }
        }
    }
}

@Composable
internal fun Home(
    entries: List<BudgetEntry>, categories: List<Category>, methods: List<PaymentMethod>,
    edit: (Long) -> Unit,
    selected: HomeSummary = HomeSummary.BALANCE,
    choose: ((HomeSummary) -> Unit)? = null,
    onToday: (LocalDate) -> Unit = {}
) {
    var selectedMonth by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var monthPicker by rememberSaveable { mutableStateOf(false) }
    val month = YearMonth.parse(selectedMonth)
    val totals = remember(entries, month) { monthTotals(entries, month) }
    val matched = entries.filter {
        YearMonth.from(LocalDate.ofEpochDay(it.day)) == month &&
            (it.description.contains(query.trim(), true) || it.memo.contains(query.trim(), true))
    }.sortedWith(compareByDescending<BudgetEntry> { it.day }.thenByDescending { it.savedAt }.thenByDescending { it.id })
    val visible = matched.filter { selected.includes(it.type) }
    // 월 이동과 집계는 목록 밖에 고정한다. 좁은 화면에서도 검색·오늘을 유지한다.
    val palette = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { selectedMonth = month.minusMonths(1).toString() }) {
                Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_budget_back), stringResource(R.string.home_prev))
            }
            TextButton(onClick = { monthPicker = true }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
                Text(stringResource(R.string.home_month, month.year, month.monthValue),
                    color = palette.onSurface, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            IconButton(onClick = { selectedMonth = month.plusMonths(1).toString() }) {
                Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_budget_back), stringResource(R.string.home_next),
                    Modifier.rotate(180f))
            }
            TextButton(onClick = {
                val today = LocalDate.now()
                selectedMonth = YearMonth.from(today).toString()
                onToday(today)
            }, modifier = Modifier.width(48.dp), contentPadding = PaddingValues(0.dp)) {
                Text(stringResource(R.string.home_today))
            }
            BudgetIconButton(R.drawable.ic_budget_search, R.string.home_search, palette.primary) { searchOpen = true }
        }
        if (monthPicker) {
            var year by rememberSaveable { mutableIntStateOf(month.year) }
            var monthNumber by rememberSaveable { mutableIntStateOf(month.monthValue) }
            AlertDialog(
                onDismissRequest = { monthPicker = false },
                title = { Text("월 선택") },
                text = {
                    Column {
                        Row {
                            TextButton(onClick = { year-- }) { Text("이전 해") }
                            Text("$year 년", Modifier.padding(top = 12.dp))
                            TextButton(onClick = { year++ }) { Text("다음 해") }
                        }
                        Choice("월", (1..12).toList(), monthNumber, { "$it 월" }) { monthNumber = it }
                    }
                },
                confirmButton = { TextButton(onClick = {
                    selectedMonth = YearMonth.of(year, monthNumber).toString()
                    monthPicker = false
                }) { Text("선택") } },
                dismissButton = { TextButton(onClick = { monthPicker = false }) { Text("취소") } }
            )
        }
        // 네 열의 간격과 금액 크기. 긴 숫자는 축소 한계에서 여러 줄로 전부 표시한다.
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            HomeSummary.entries.forEach { summary ->
                val tint = when (summary) {
                    HomeSummary.INCOME -> homeAmountColor(false)
                    HomeSummary.EXPENSE -> homeAmountColor(true)
                    HomeSummary.BALANCE -> palette.onSurface
                    HomeSummary.SALES -> palette.primary
                }
                val active = choose != null && selected == summary
                val action = if (choose == null) Modifier else Modifier.selectable(active, role = Role.Tab) { choose(summary) }
                Column(Modifier.weight(1f).then(action).heightIn(min = 48.dp)
                    .background(if (active) palette.primaryContainer else Color.Transparent).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(summary.label, color = tint, style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(R.string.entry_amount_won, money(summary.amount(totals))),
                        Modifier.fillMaxWidth(), color = tint, textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Bold, lineHeight = 18.sp,
                        autoSize = TextAutoSize.StepBased(12.sp, 16.sp, 0.5.sp))
                }
            }
        }
        HorizontalDivider()
        key(month, query, selected) {
            EntryList(visible, categories, methods, if (selected == HomeSummary.BALANCE) null else edit,
                flatHome = true, dailyRows = matched, salesOnly = selected == HomeSummary.SALES)
        }
    }
    if (searchOpen) {
        var draft by rememberSaveable { mutableStateOf(query) }
        AlertDialog(
            onDismissRequest = { searchOpen = false },
            title = { Text(stringResource(R.string.home_search)) },
            text = { OutlinedTextField(draft, { draft = it }, singleLine = true, label = { Text(stringResource(R.string.home_search)) }) },
            confirmButton = { TextButton(onClick = { query = draft.trim(); searchOpen = false }) { Text(stringResource(R.string.home_search_apply)) } },
            dismissButton = { TextButton(onClick = { query = ""; searchOpen = false }) { Text(stringResource(R.string.home_search_clear)) } }
        )
    }
}

@Composable
internal fun homeAmountColor(expense: Boolean): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (expense) {
        if (dark) Color(0xFFFF8585) else ExpenseRed
    } else if (dark) Color(0xFF80BCFF) else IncomeBlue
}

@Composable
internal fun EntryList(
    entries: List<BudgetEntry>, categories: List<Category>, methods: List<PaymentMethod>,
    edit: ((Long) -> Unit)?,
    flatHome: Boolean = false,
    dailyRows: List<BudgetEntry> = entries, salesOnly: Boolean = false,
    calendar: Boolean = false,
    header: @Composable () -> Unit = {}
) {
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    val methodNames = remember(methods) { methods.associate { it.id to it.name } }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    val byDay = remember(dailyRows) { dailyRows.groupBy { it.day } }
    LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
        if (!flatHome || calendar) item(key = "filters", contentType = "filters") { header() }
        if (entries.isEmpty()) item(key = "empty") {
            Text(stringResource(R.string.budget_empty), Modifier.padding(vertical = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        entries.groupBy { it.day }.forEach { (day, dayEntries) ->
            if (!calendar) item(key = "day-$day") {
                // 검색 중에는 표시된 거래만 합산하며 매출은 제외한다.
                if (flatHome) {
                    val date = LocalDate.ofEpochDay(day)
                    val totals = monthTotals(byDay[day].orEmpty(), YearMonth.from(date))
                    Column(Modifier.fillMaxWidth().padding(top = 8.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer).padding(6.dp)) {
                        Text(date.format(homeDayFormatter), style = MaterialTheme.typography.labelLarge)
                        SummaryAmounts(totals, if (salesOnly) listOf(HomeSummary.SALES) else HomeSummary.entries.take(3))
                    }
                } else
                Row(Modifier.padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(LocalDate.ofEpochDay(day).format(dayFormatter), style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary)
                    HorizontalDivider(Modifier.padding(start = BudgetStyle.gap).weight(1f))
                }
            }
            items(dayEntries, key = { it.id }) { entry ->
                // 날짜 아래의 거래 행에서 카테고리·내용·금액 열 비율과 행 여백을 조정한다.
                val method = methodNames[entry.paymentMethodId]
                val details = paymentDetails(method, entry.savedAt)
                val expense = entry.type == TransactionType.PURCHASE.code
                val photos = receiptNames(entry.receiptName)
                val category = categoryNames[entry.categoryId] ?: stringResource(R.string.entry_unclassified)
                val rowAction = if (edit != null) Modifier.clickable(role = Role.Button) { edit(entry.id) } else Modifier
                // 긴 금액은 행 아래 전체 폭으로 옮겨 내용과 사진 영역을 확보한다.
                val rowStyle = if (flatHome) Modifier.then(rowAction).heightIn(min = 48.dp).padding(vertical = 5.dp)
                    else Modifier.padding(bottom = 6.dp).clip(BudgetStyle.card)
                        .background(MaterialTheme.colorScheme.surface).then(rowAction).padding(12.dp)
                BoxWithConstraints(Modifier.fillMaxWidth().then(rowStyle), contentAlignment = Alignment.CenterStart) {
                    val sign = when (entry.type) {
                        TransactionType.SALES.code -> "+"
                        TransactionType.PURCHASE.code -> "-"
                        TransactionType.DAILY_SALES.code -> if (calendar) "매출 " else ""
                        else -> ""
                    }
                    val amount = sign + money(entry.amount)
                    val inlineWidth = maxWidth * 0.40f
                    val stacked = !fitsAmount(amount, inlineWidth - 12.dp) ||
                        maxWidth < 280.dp * LocalDensity.current.fontScale
                    val amountWidth = if (stacked) maxWidth else inlineWidth
                    val amountView: @Composable () -> Unit = {
                        Box(Modifier.width(amountWidth)) {
                            CompositionLocalProvider(LocalContentColor provides
                                if (entry.type == TransactionType.DAILY_SALES.code) MaterialTheme.colorScheme.primary else if (flatHome) homeAmountColor(expense) else MaterialTheme.colorScheme.onSurface) {
                                BudgetAmount(amount, amountWidth - 12.dp, BudgetStyle.entryMax)
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(category, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Column(Modifier.weight(2f)) {
                                if (entry.description.isNotBlank()) Text(entry.description, style = MaterialTheme.typography.titleMedium)
                                if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (expense && (!flatHome || photos.isNotEmpty())) Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                                photos.firstOrNull()?.let { name ->
                                    ReceiptThumbnail(name) { viewing = entry.receiptName }
                                }
                            }
                            if (!stacked) amountView()
                        }
                        if (stacked) amountView()
                    }
                }
                if (flatHome) HorizontalDivider(thickness = 0.5.dp)
            }
        }
    }
    viewing?.let { ReceiptViewer(receiptNames(it)) { viewing = null } }
}

private val homeDayFormatter = DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREA)
private val dayFormatter = DateTimeFormatter.ofPattern("yyyy년 M월 d일 EEEE", Locale.KOREA)

// 최소 글씨 크기에서 한 줄을 초과하면 숫자를 생략하지 않고 여러 줄로 표시한다.
@Composable
private fun fitsAmount(value: String, width: Dp): Boolean {
    val style = MaterialTheme.typography.titleMedium.copy(fontSize = BudgetStyle.amountMin, fontWeight = FontWeight.Bold)
    val measured = rememberTextMeasurer().measure(stringResource(R.string.entry_amount_won, value), style, softWrap = false)
    return measured.size.width <= with(LocalDensity.current) { width.roundToPx() }
}

@Composable
private fun BudgetAmount(value: String, width: Dp, maximum: TextUnit) {
    val single = fitsAmount(value, width)
    Text(
        stringResource(R.string.entry_amount_won, value), Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        textAlign = TextAlign.End, fontSize = BudgetStyle.amountMin,
        lineHeight = if (single) maximum * 1.25f else 19.sp,
        autoSize = if (single) TextAutoSize.StepBased(BudgetStyle.amountMin, maximum, 0.5.sp) else null,
        maxLines = if (single) 1 else Int.MAX_VALUE
    )
}

private val saveTimeFormatter = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREA)

internal fun paymentDetails(name: String?, savedAt: Long?, zone: ZoneId = ZoneId.systemDefault()): String =
    listOfNotNull(name, savedAt?.let { Instant.ofEpochMilli(it).atZone(zone).format(saveTimeFormatter) }).joinToString(" ")


@Composable
internal fun SummaryAmounts(totals: MonthTotals, fields: List<HomeSummary> = HomeSummary.entries) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
        fields.forEach { field ->
            val tint = when (field) {
                HomeSummary.INCOME -> homeAmountColor(false)
                HomeSummary.EXPENSE -> homeAmountColor(true)
                HomeSummary.BALANCE -> MaterialTheme.colorScheme.onSurface
                HomeSummary.SALES -> MaterialTheme.colorScheme.primary
            }
            Text("${field.label} ${money(field.amount(totals))}원", color = tint,
                style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End)
        }
    }
}
