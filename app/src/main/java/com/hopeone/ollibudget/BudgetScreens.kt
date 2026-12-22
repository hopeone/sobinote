package com.hopeone.ollibudget

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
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
    onToday: (LocalDate) -> Unit = {}, openSettings: () -> Unit = {}
) {
    var selectedMonth by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var monthPicker by rememberSaveable { mutableStateOf(false) }
    val month = YearMonth.parse(selectedMonth)
    val totals = remember(entries, month) { monthTotals(entries, month) }
    val visible = entries.filter {
        YearMonth.from(LocalDate.ofEpochDay(it.day)) == month &&
            HomeSummary.BALANCE.includes(it.type) &&
            (it.description.contains(query.trim(), true) || it.memo.contains(query.trim(), true))
    }.sortedWith(compareByDescending<BudgetEntry> { it.day }.thenByDescending { it.savedAt }.thenByDescending { it.id })
    key(month, query) {
        EntryList(visible, categories, methods, edit, colorAmounts = true) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // 월 이동 위 오른쪽의 아이콘은 골드 색상과 공통 터치 크기를 사용한다.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.home_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    BudgetIconButton(R.drawable.ic_budget_search, R.string.home_search, MaterialTheme.colorScheme.primary) { searchOpen = true }
                    BudgetIconButton(R.drawable.ic_budget_settings, R.string.home_settings, MaterialTheme.colorScheme.primary, openSettings)
                }
                // 기존 연월 행 안에 오늘 버튼을 두고, 좁은 화면에서는 오른쪽 정렬 여백을 줄인다.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val keepIconAlignment = maxWidth >= 354.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        val navigationPadding = PaddingValues(horizontal = 6.dp)
                        TextButton(onClick = { selectedMonth = month.minusMonths(1).toString() }, contentPadding = navigationPadding) {
                            Text("이전 달", maxLines = 1)
                        }
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { monthPicker = true }, modifier = Modifier.weight(1f, fill = false), contentPadding = navigationPadding) {
                                Text("${month.year}년 ${month.monthValue}월", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TextButton(onClick = {
                                val today = LocalDate.now()
                                selectedMonth = YearMonth.from(today).toString()
                                onToday(today)
                            }, contentPadding = navigationPadding) { Text(stringResource(R.string.home_today), maxLines = 1) }
                        }
                        TextButton(onClick = { selectedMonth = month.plusMonths(1).toString() }, contentPadding = navigationPadding) {
                            Text("다음 달", maxLines = 1)
                        }
                        if (keepIconAlignment) Spacer(Modifier.width(BudgetIconTouchSize))
                    }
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
                // 두 열의 실제 금액 영역을 기준으로 한 줄 표시 여부를 판단한다.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val width = (maxWidth - BudgetStyle.gap) / 2 - 24.dp
                    Column(verticalArrangement = Arrangement.spacedBy(BudgetStyle.gap)) {
                        HomeSummary.entries.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(BudgetStyle.gap)) {
                                pair.forEach { summary ->
                                    val colors = MaterialTheme.colorScheme
                                    val background = when (summary) {
                                        HomeSummary.INCOME -> IncomeBlue
                                        HomeSummary.EXPENSE -> ExpenseRed
                                        HomeSummary.BALANCE -> colors.surfaceContainer
                                        else -> colors.surface
                                    }
                                    val foreground = when (summary) {
                                        HomeSummary.INCOME, HomeSummary.EXPENSE -> Color.White
                                        HomeSummary.BALANCE -> colors.primary
                                        else -> colors.onSurface
                                    }
                                    Card(
                                        Modifier.weight(1f).fillMaxHeight(), shape = BudgetStyle.card,
                                        colors = CardDefaults.cardColors(background, foreground),
                                        border = if (summary == HomeSummary.BALANCE)
                                            androidx.compose.foundation.BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)) else null
                                    ) {
                                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                            Text(summary.label, style = MaterialTheme.typography.titleMedium)
                                            Spacer(Modifier.height(6.dp))
                                            BudgetAmount(money(summary.amount(totals)), width, BudgetStyle.summaryMax)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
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
internal fun EntryList(
    entries: List<BudgetEntry>, categories: List<Category>, methods: List<PaymentMethod>,
    edit: ((Long) -> Unit)?,
    colorAmounts: Boolean = false,
    header: @Composable () -> Unit = {}
) {
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    val methodNames = remember(methods) { methods.associate { it.id to it.name } }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
        item(key = "filters", contentType = "filters") { header() }
        if (entries.isEmpty()) item(key = "empty") {
            Text(stringResource(R.string.budget_empty), Modifier.padding(vertical = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        entries.groupBy { it.day }.forEach { (day, dayEntries) ->
            item(key = "day-$day") {
                // 날짜 제목과 구분선으로 거래 묶음을 구별한다.
                Row(Modifier.padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(LocalDate.ofEpochDay(day).format(dayFormatter), style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary)
                    HorizontalDivider(Modifier.padding(start = BudgetStyle.gap).weight(1f))
                }
            }
            items(dayEntries, key = { it.id }) { entry ->
                // 날짜 아래의 거래 행에서 카테고리·내용·금액 열 비율과 행 여백을 조정한다.
                val details = paymentDetails(methodNames[entry.paymentMethodId], entry.savedAt)
                val expense = entry.type == TransactionType.PURCHASE.code
                val photos = receiptNames(entry.receiptName)
                val category = categoryNames[entry.categoryId] ?: stringResource(R.string.entry_unclassified)
                val rowAction = if (edit != null) Modifier.clickable(role = Role.Button) { edit(entry.id) } else Modifier
                // 긴 금액은 행 아래 전체 폭으로 옮겨 내용과 사진 영역을 확보한다.
                BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 6.dp)
                    .clip(BudgetStyle.card).background(MaterialTheme.colorScheme.surface)
                    .then(rowAction).padding(12.dp)) {
                    val sign = when (entry.type) {
                        TransactionType.SALES.code -> "+"
                        TransactionType.PURCHASE.code -> "-"
                        else -> ""
                    }
                    val amount = sign + money(entry.amount)
                    val inlineWidth = maxWidth * 0.40f
                    val stacked = !fitsAmount(amount, inlineWidth - 12.dp) ||
                        maxWidth < 280.dp * LocalDensity.current.fontScale
                    val badge = if (!colorAmounts) Modifier else Modifier
                        .background(if (expense) ExpenseRed else IncomeBlue, RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                    val amountWidth = if (stacked) maxWidth else inlineWidth
                    val amountView: @Composable () -> Unit = {
                        Box(Modifier.width(amountWidth).then(badge)) {
                            CompositionLocalProvider(LocalContentColor provides
                                if (colorAmounts) Color.White else MaterialTheme.colorScheme.onSurface) {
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
                            if (expense) Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                                photos.firstOrNull()?.let { name ->
                                    ReceiptThumbnail(name, if (edit != null) ({ viewing = entry.receiptName }) else null)
                                }
                            }
                            if (!stacked) amountView()
                        }
                        if (stacked) amountView()
                    }
                }
            }
        }
    }
    viewing?.let { ReceiptViewer(receiptNames(it)) { viewing = null } }
}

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

