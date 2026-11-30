package com.hopeone.ollibudget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hopeone.ollibudget.data.*
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HistoryScreen(
    entries: List<BudgetEntry>, categories: List<Category>, methods: List<PaymentMethod>, edit: (Long) -> Unit,
    todayRequest: Int = 0, requestedDay: Long = LocalDate.now().toEpochDay()
) {
    var view by rememberSaveable { mutableIntStateOf(0) }
    val initialDay = if (todayRequest == 0) LocalDate.now().toEpochDay() else requestedDay
    var day by rememberSaveable { mutableLongStateOf(initialDay) }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(LocalDate.ofEpochDay(initialDay)).toString()) }
    var appliedTodayRequest by rememberSaveable { mutableIntStateOf(todayRequest) }
    // 홈에서 새로 ‘오늘’을 누른 경우에만 기존 달력 선택을 현재 날짜로 갱신한다.
    LaunchedEffect(todayRequest) {
        if (appliedTodayRequest != todayRequest) {
            day = requestedDay
            monthText = YearMonth.from(LocalDate.ofEpochDay(requestedDay)).toString()
            appliedTodayRequest = todayRequest
        }
    }
    var type by rememberSaveable { mutableStateOf<TransactionType?>(null) }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var paymentId by rememberSaveable { mutableStateOf<Long?>(null) }
    val month = YearMonth.parse(monthText)
    val matched = entries.filter {
        (type == null || it.type == type?.code) &&
            (categoryId == null || it.categoryId == categoryId) &&
            (paymentId == null || it.paymentMethodId == paymentId)
    }
    val visible = when (view) {
        0, 1 -> matched.filter { it.day == day }
        else -> matched.filter { YearMonth.from(LocalDate.ofEpochDay(it.day)) == month }
    }

    EntryList(visible, categories, methods, edit) {
        Column {
            Choice("보기", listOf(0, 1, 2), view, { listOf("일일", "달력", "월별")[it] }) {
                view = it
                if (view == 1 && YearMonth.from(LocalDate.ofEpochDay(day)) != month) {
                    day = month.atDay(1).toEpochDay()
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice("유형", listOf(null) + TransactionType.entries, type, { it?.label ?: "전체" }) {
                    type = it; categoryId = null; paymentId = null
                }
                val availableCategories = categories.filter { type == null || it.type == type?.code }
                val availableMethods = methods.filter { type == null || it.type == type?.code }
                Choice("카테고리", listOf(null) + availableCategories.map { it.id }, categoryId, { id ->
                    availableCategories.firstOrNull { it.id == id }?.let { row ->
                        "${row.name}${if (row.active) "" else " (삭제됨)"}"
                    } ?: "전체"
                }) { categoryId = it }
                Choice("거래수단", listOf(null) + availableMethods.map { it.id }, paymentId, { id ->
                    availableMethods.firstOrNull { it.id == id }?.let { row ->
                        "${row.name}${if (row.active) "" else " (삭제됨)"}"
                    } ?: "전체"
                }) { paymentId = it }
            }
            if (view == 0) DateField(day) { day = it; monthText = YearMonth.from(LocalDate.ofEpochDay(it)).toString() }
            if (view != 0) {
                MonthStepper(month) {
                    monthText = it.toString()
                    if (view == 1) day = it.atDay(1).toEpochDay()
                }
            }
            if (view == 1) {
                val start = month.atDay(1).dayOfWeek.value % 7
                val activity = matched.mapTo(hashSetOf()) { it.day }
                Row(Modifier.fillMaxWidth()) {
                    listOf("일", "월", "화", "수", "목", "금", "토").forEach {
                        Text(it, Modifier.weight(1f), textAlign = TextAlign.Center)
                    }
                }
                for (week in 0 until (start + month.lengthOfMonth() + 6) / 7) {
                    Row(Modifier.fillMaxWidth()) {
                        for (column in 0..6) {
                            val number = week * 7 + column - start + 1
                            if (number !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f).height(44.dp))
                            else {
                                val date = month.atDay(number).toEpochDay()
                                TextButton(
                                    onClick = { day = date },
                                    modifier = Modifier.weight(1f).semantics {
                                        contentDescription = LocalDate.ofEpochDay(date).toString()
                                        selected = day == date
                                    },
                                    contentPadding = PaddingValues(0.dp),
                                    colors = if (day == date) ButtonDefaults.textButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ) else ButtonDefaults.textButtonColors()
                                ) { Text(if (date in activity) "$number•" else "$number", maxLines = 1) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MonthStepper(month: YearMonth, change: (YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { change(month.minusMonths(1)) }) { Text("이전 달") }
        Text("${month.year}년 ${month.monthValue}월", Modifier.padding(top = 12.dp))
        TextButton(onClick = { change(month.plusMonths(1)) }) { Text("다음 달") }
    }
}
