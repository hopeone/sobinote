package com.hopeone.ollibudget

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.hopeone.ollibudget.ui.theme.BudgetGold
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
import androidx.compose.ui.unit.dp
import com.hopeone.ollibudget.data.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.YearMonth
import java.text.NumberFormat
import java.util.Locale

internal fun money(amount: Number): String = NumberFormat.getIntegerInstance(Locale.KOREA).format(amount)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateField(day: Long, compact: Boolean = false, trigger: (@Composable (() -> Unit) -> Unit)? = null, onChange: (Long) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (trigger != null) trigger { open = true }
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
    activeSummary: HomeSummary, select: (HomeSummary) -> Unit, edit: (Long) -> Unit,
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
            activeSummary.includes(it.type) &&
            (it.description.contains(query.trim(), true) || it.memo.contains(query.trim(), true))
    }
    key(activeSummary, month, query) {
        EntryList(visible, categories, methods, edit.takeUnless { activeSummary == HomeSummary.BALANCE }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // 월 이동 위 오른쪽의 아이콘은 골드 색상과 공통 터치 크기를 사용한다.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.home_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    BudgetIconButton(R.drawable.ic_budget_search, R.string.home_search, BudgetGold) { searchOpen = true }
                    BudgetIconButton(R.drawable.ic_budget_settings, R.string.home_settings, BudgetGold, openSettings)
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
                // 카드 너비와 금액 글자 범위를 여기서 조정한다. 강조 색상은 테마에 있다.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    HomeSummary.entries.forEach { summary ->
                        Card(
                            onClick = { select(summary) },
                            modifier = Modifier.weight(1f).semantics { selected = summary == activeSummary },
                            border = BorderStroke(1.dp, if (summary == activeSummary) BudgetGold else Color.Transparent)
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(summary.label, maxLines = 1)
                                Text(
                                    stringResource(R.string.entry_amount_won, money(summary.amount(totals))),
                                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false,
                                    autoSize = TextAutoSize.StepBased(1.sp, 14.sp, 0.5.sp)
                                )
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
    header: @Composable () -> Unit = {}
) {
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    val methodNames = remember(methods) { methods.associate { it.id to it.name } }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
        item(key = "filters", contentType = "filters") { header() }
        if (entries.isEmpty()) item(key = "empty") {
            Text("거래 내역이 없습니다.", Modifier.padding(vertical = 12.dp))
        }
        entries.groupBy { it.day }.forEach { (day, dayEntries) ->
            item(key = "day-$day") {
                Text(LocalDate.ofEpochDay(day).toString(), Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleSmall)
            }
            items(dayEntries, key = { it.id }) { entry ->
                // 날짜 아래의 거래 행에서 카테고리·내용·금액 열 비율과 행 여백을 조정한다.
                val details = paymentDetails(methodNames[entry.paymentMethodId], entry.savedAt)
                val expense = entry.type == TransactionType.PURCHASE.code
                val photos = receiptNames(entry.receiptName)
                val category = categoryNames[entry.categoryId] ?: stringResource(R.string.entry_unclassified)
                val rowAction = if (edit != null) Modifier.clickable(role = Role.Button) { edit(entry.id) } else Modifier
                Row(
                    Modifier.fillMaxWidth().then(rowAction).padding(vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top
                ) {
                    Text(
                        category, Modifier.weight(2f),
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Column(Modifier.weight(4f)) {
                        if (entry.description.isNotBlank()) Text(entry.description, style = MaterialTheme.typography.bodyMedium)
                        if (details.isNotEmpty()) Text(
                            details, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (expense) Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                        photos.firstOrNull()?.let { name ->
                            ReceiptThumbnail(name, if (edit != null) ({ viewing = entry.receiptName }) else null)
                        }
                    }
                    EntryAmount(entry.amount, Modifier.weight(3f))
                }
            }
        }
    }
    viewing?.let { ReceiptViewer(receiptNames(it)) { viewing = null } }
}

@Composable
private fun EntryAmount(amount: Long, modifier: Modifier) {
    Text(
        stringResource(R.string.entry_amount_won, money(amount)), modifier, textAlign = TextAlign.End,
        maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(1.sp, 14.sp, 0.5.sp)
    )
}

private val saveTimeFormatter = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREA)

internal fun paymentDetails(name: String?, savedAt: Long?, zone: ZoneId = ZoneId.systemDefault()): String =
    listOfNotNull(name, savedAt?.let { Instant.ofEpochMilli(it).atZone(zone).format(saveTimeFormatter) }).joinToString(" ")

