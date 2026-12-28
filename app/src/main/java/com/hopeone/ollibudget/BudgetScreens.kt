package com.hopeone.ollibudget

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.hopeone.ollibudget.ui.theme.AppColors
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
    monthState: MutableState<String> = rememberSaveable { mutableStateOf(YearMonth.now().toString()) },
    onToday: (LocalDate) -> Unit = {}
) {
    var selectedMonth by monthState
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
        // 독립 매출 배지에는 긴 숫자를 위해 카드 전체 폭까지 허용한다.
        fun tab(field: HomeSummary) = if (choose == null) Modifier else
            Modifier.clip(BudgetStyle.card)
                .background(if (field != selected) Color.Transparent else when (field) {
                    HomeSummary.INCOME -> AppColors.Income
                    HomeSummary.EXPENSE -> AppColors.Expense
                    HomeSummary.BALANCE -> AppColors.TextPrimary
                    HomeSummary.SALES -> AppColors.PrimaryBrown
                }).selectable(selected == field, role = Role.Tab) { choose(field) }
        @Composable fun SummaryLabel(field: HomeSummary, color: Color) {
            Row {
                if (selected == field) Text("✓ ", color = color, style = MaterialTheme.typography.labelLarge)
                Text(field.label, color = color, style = MaterialTheme.typography.labelLarge)
            }
        }
        @Composable fun ink(field: HomeSummary) = if (selected == field) Color.White else summaryColor(field)
        Surface(Modifier.fillMaxWidth().padding(vertical = 6.dp), shape = BudgetStyle.card,
            color = palette.surface, shadowElevation = 1.dp) {
                Column(Modifier.padding(6.dp)) {
                val sales = HomeSummary.SALES
                Column(Modifier.align(Alignment.End).padding(end = 12.dp).then(tab(sales))
                    .heightIn(min = 48.dp), verticalArrangement = Arrangement.Center) {
                    Row(Modifier
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SummaryLabel(sales, ink(sales))
                        Text(stringResource(R.string.entry_amount_won, money(sales.amount(totals))),
                            style = MaterialTheme.typography.labelLarge, color = ink(sales))
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val fields = HomeSummary.entries.take(3)
                    // 최소 글씨로도 세 칸에 들어가지 않으면 숫자 중간을 끊지 않고 항목별로 한 행씩 쓴다.
                    val width = maxWidth / 3 - 6.dp
                    val narrow = fields.any { !fitsAmount(money(it.amount(totals)), width, 12.sp) }
                    if (narrow) {
                        Column {
                            fields.forEach { field ->
                                Row(Modifier.fillMaxWidth().then(tab(field)).heightIn(min = 48.dp)
                                    .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SummaryLabel(field, ink(field))
                                    Text(stringResource(R.string.entry_amount_won, money(field.amount(totals))),
                                        Modifier.weight(1f).padding(start = 8.dp), textAlign = TextAlign.End,
                                        fontWeight = FontWeight.Bold, color = ink(field))
                                }
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            fields.forEach { summary ->
                                val tint = ink(summary)
                                Column(Modifier.weight(1f).fillMaxHeight().then(tab(summary)).heightIn(min = 66.dp).padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    SummaryLabel(summary, ink(summary))
                                    Text(stringResource(R.string.entry_amount_won, money(summary.amount(totals))),
                                        Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 3.dp),
                                        color = tint, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
                                        lineHeight = 20.sp, maxLines = 1, autoSize = TextAutoSize.StepBased(12.sp, 17.sp, 0.5.sp))
                                }
                            }
                        }
                    }
                }
            }
        }
        key(month, query, selected) {
            EntryList(visible, categories, methods, if (selected == HomeSummary.BALANCE) null else edit,
                flatHome = true, balance = selected == HomeSummary.BALANCE, dailyRows = matched, salesOnly = selected == HomeSummary.SALES)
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
        if (dark) Color(0xFFFF8585) else AppColors.Expense
    } else if (dark) Color(0xFF83D1CC) else AppColors.Income
}

@Composable
internal fun EntryList(
    entries: List<BudgetEntry>, categories: List<Category>, methods: List<PaymentMethod>,
    edit: ((Long) -> Unit)?,
    flatHome: Boolean = false,
    dailyRows: List<BudgetEntry> = entries, salesOnly: Boolean = false,
    calendar: Boolean = false,
    balance: Boolean = false,
    header: @Composable () -> Unit = {}
) {
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    val methodNames = remember(methods) { methods.associate { it.id to it.name } }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    val byDay = remember(dailyRows) { dailyRows.groupBy { it.day } }
    // 홈은 추가 버튼 위까지 스크롤 영역을 제한해 중간 행의 금액도 가리지 않는다.
    val homeList = flatHome && !calendar
    LazyColumn(
        modifier = if (homeList) Modifier.padding(bottom = 72.dp) else Modifier,
        contentPadding = PaddingValues(bottom = if (homeList) 8.dp else 88.dp)
    ) {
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
                    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp, start = 4.dp, end = 4.dp)) {
                        if (balance) {
                            // 합계만 첫 줄에 날짜와 순금액을 두고, 아래에는 수입·지출의 이름과 금액을 함께 표시한다.
                            val total = money(totals.balance) + "원"
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(date.format(homeDayFormatter), style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold)
                                Text(if (totals.balance.signum() > 0) "+$total" else total,
                                    Modifier.weight(1f).padding(start = 8.dp).semantics { contentDescription = "합계 $total" },
                                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.End, color = dailyAmountColor(HomeSummary.BALANCE))
                            }
                            SummaryAmounts(totals, listOf(HomeSummary.INCOME, HomeSummary.EXPENSE), daily = true)
                        } else {
                            Text(date.format(if (salesOnly) salesDayFormatter else homeDayFormatter), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            SummaryAmounts(totals, if (salesOnly) listOf(HomeSummary.SALES) else HomeSummary.entries.take(3), amountsOnly = !salesOnly)
                        }
                    }
                } else
                Row(Modifier.padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(LocalDate.ofEpochDay(day).format(dayFormatter), style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary)
                    HorizontalDivider(Modifier.padding(start = BudgetStyle.gap).weight(1f))
                }
            }
            // 정산은 합계 탭에서만 묶는다. 원본 거래와 집계 대상은 변경하지 않는다.
            val settlements = if (balance) dayEntries.filter {
                it.type == TransactionType.SALES.code && categoryNames[it.categoryId]?.trimEnd()?.endsWith("정산") == true
            } else emptyList()
            val regular = if (settlements.isEmpty()) dayEntries else dayEntries - settlements.toSet()
            if (settlements.isNotEmpty()) item(key = "settlement-$day") {
                var expanded by rememberSaveable { mutableStateOf(false) }
                val bottom = if (regular.isEmpty()) 14.dp else 0.dp
                Column(Modifier.clip(RoundedCornerShape(14.dp, 14.dp, bottom, bottom))
                    .background(MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button,
                        onClickLabel = if (expanded) "정산 접기" else "정산 펼치기") { expanded = !expanded }
                        .heightIn(min = 52.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("정산 ${settlements.size}건 " + if (expanded) "▲" else "▼",
                            Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text("+${money(settlements.sumOf { it.amount.toBigInteger() })}원",
                            Modifier.weight(1.2f), color = homeAmountColor(false),
                            textAlign = TextAlign.End, fontWeight = FontWeight.Bold)
                    }
                    if (expanded) settlements.forEach { row ->
                        HorizontalDivider(thickness = 0.5.dp)
                        Row(Modifier.fillMaxWidth().padding(14.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(row.description.ifBlank { categoryNames[row.categoryId].orEmpty() }, fontWeight = FontWeight.Bold)
                                Text(paymentDetails(methodNames[row.paymentMethodId], row.savedAt),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Text("+${money(row.amount)}원", Modifier.weight(1f), textAlign = TextAlign.End,
                                color = homeAmountColor(false), fontWeight = FontWeight.Bold)
                        }
                    }
                    if (regular.isNotEmpty()) HorizontalDivider(thickness = 0.5.dp)
                }
            }
            items(regular, key = { it.id }) { entry ->
                // 날짜 아래의 거래 행에서 카테고리·내용·금액 열 비율과 행 여백을 조정한다.
                val method = methodNames[entry.paymentMethodId]
                val details = paymentDetails(method, entry.savedAt)
                val expense = entry.type == TransactionType.PURCHASE.code
                val photos = receiptNames(entry.receiptName)
                val category = categoryNames[entry.categoryId] ?: stringResource(R.string.entry_unclassified)
                val rowAction = if (edit != null) Modifier.clickable(role = Role.Button) { edit(entry.id) } else Modifier
                // 긴 금액은 행 아래 전체 폭으로 옮겨 내용과 사진 영역을 확보한다.
                // 첫 행과 마지막 행의 바깥 모서리만 둥글게 해 지연 로딩을 유지한다.
                val last = entry.id == regular.last().id
                val top = if (settlements.isEmpty() && entry.id == regular.first().id) 14.dp else 0.dp
                val bottom = if (last) 14.dp else 0.dp
                val rowStyle = if (flatHome) Modifier
                    .then(if (!calendar) Modifier.clip(RoundedCornerShape(top, top, bottom, bottom)) else Modifier)
                    .background(MaterialTheme.colorScheme.surface).then(rowAction)
                    .heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 10.dp)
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
                    val inlineWidth = maxWidth * (if (flatHome) 0.48f else 0.40f)
                    val stacked = !fitsAmount(amount, inlineWidth - 12.dp) ||
                        maxWidth < 220.dp * LocalDensity.current.fontScale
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
                            if (!flatHome) Text(entry.description.ifBlank { "" }, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Column(Modifier.weight(2f)) {
                            val home = flatHome && !calendar
                            Text(if (home) entry.description.ifBlank { category } else category,
                                style = if (home) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold)
                            val subtitle = when {
                                home && (entry.description.isBlank() || entry.description == category) -> details
                                home -> listOf(category, details).filter { it.isNotBlank() }.joinToString(" · ")
                                flatHome -> entrySubtitle(details, entry.description)
                                else -> details
                            }
                                if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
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
                if (flatHome && !last) HorizontalDivider(thickness = 0.5.dp)
            }
        }
    }
    viewing?.let { ReceiptViewer(receiptNames(it)) { viewing = null } }
}

// 조회 연월은 홈 상단에 유지하고 수입·지출·합계의 일자는 앞자리 0 없이 표시한다.
private val homeDayFormatter = DateTimeFormatter.ofPattern("d일 EEEE", Locale.KOREA)
private val salesDayFormatter = DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREA)
private val dayFormatter = DateTimeFormatter.ofPattern("yyyy년 M월 d일 EEEE", Locale.KOREA)

// 최소 글씨 크기에서 한 줄을 초과하면 숫자를 생략하지 않고 여러 줄로 표시한다.
@Composable
private fun fitsAmount(value: String, width: Dp, minimum: TextUnit = BudgetStyle.amountMin): Boolean {
    val style = MaterialTheme.typography.titleMedium.copy(fontSize = minimum, fontWeight = FontWeight.Bold)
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

// 거래수단·시각 또는 거래내용이 비어 있으면 구분점도 생략한다.
internal fun entrySubtitle(details: String, description: String): String =
    listOf(details, description).filter { it.isNotBlank() }.joinToString(" · ")

private val saveTimeFormatter = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREA)

internal fun paymentDetails(name: String?, savedAt: Long?, zone: ZoneId = ZoneId.systemDefault()): String =
    listOfNotNull(name, savedAt?.let { Instant.ofEpochMilli(it).atZone(zone).format(saveTimeFormatter) }).joinToString(" ")


@Composable
private fun dailyAmountColor(field: HomeSummary): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when (field) {
        HomeSummary.INCOME -> if (dark) Color(0xFF90CAF9) else Color(0xFF1565C0)
        HomeSummary.BALANCE -> if (dark) MaterialTheme.colorScheme.onSurface else Color.Black
        else -> summaryColor(field)
    }
}

@Composable
internal fun SummaryAmounts(
    totals: MonthTotals, fields: List<HomeSummary> = HomeSummary.entries,
    amountsOnly: Boolean = false, daily: Boolean = amountsOnly
) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
        fields.forEach { field ->
            val tint = if (daily) dailyAmountColor(field) else summaryColor(field)
            // 날짜 헤더에서도 화면 읽기 사용자는 각 금액의 종류를 들을 수 있다.
            val amount = money(field.amount(totals)) + "원"
            val label = "${field.label} $amount"
            Text(if (amountsOnly) amount else label,
                if (amountsOnly) Modifier.semantics { contentDescription = label } else Modifier, color = tint,
                style = if (daily && !amountsOnly) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.End)
        }
    }
}

@Composable
private fun summaryColor(field: HomeSummary) = when (field) {
    HomeSummary.INCOME -> homeAmountColor(false)
    HomeSummary.EXPENSE -> homeAmountColor(true)
    HomeSummary.BALANCE -> MaterialTheme.colorScheme.onSurface
    HomeSummary.SALES -> MaterialTheme.colorScheme.primary
}
