package com.hopeone.ollibudget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.hopeone.ollibudget.data.TransactionType
import java.util.UUID
import com.hopeone.ollibudget.ui.theme.OlliBudgetTheme

private val tabs = listOf("홈", "거래내역", "영수증", "통계", "설정")
private val tabIcons = listOf("⌂", "≡", "▤", "▥", "⚙")

// 단일 화면 진입점이다. 종료·재실행 후 거래는 Room에서 읽고 탭 이동은 이 파일에서 관리한다.
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model = ViewModelProvider(this)[BudgetViewModel::class.java]
        setContent {
            val darkTheme by model.darkTheme.collectAsState()
            OlliBudgetTheme(darkTheme = darkTheme) { BudgetApp(model) }
        }
    }
}

@Composable
private fun BudgetApp(model: BudgetViewModel) {
    // 홈의 오늘 동작만 거래내역 달력에 전달한다. 탭을 다시 열어도 사용자가 고른 날짜는 유지한다.
    var todayRequest by rememberSaveable { mutableIntStateOf(0) }
    var requestedDay by rememberSaveable { mutableLongStateOf(java.time.LocalDate.now().toEpochDay()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var summary by rememberSaveable { mutableStateOf(HomeSummary.INCOME) }
    var newType by rememberSaveable { mutableStateOf(TransactionType.SALES) }
    var choosingType by rememberSaveable { mutableStateOf(false) }
    var editorSession by rememberSaveable { mutableStateOf("") }
    val defaults by model.paymentDefaults.collectAsState()
    val editorResult by model.editorResult.collectAsState()
    val entries by model.entries.collectAsState()
    val categories by model.categories.collectAsState()
    val methods by model.paymentMethods.collectAsState()
    val vendors by model.vendors.collectAsState()
    val busy by model.busy.collectAsState()
    val error by model.error.collectAsState()
    val stateHolder = rememberSaveableStateHolder()
    val close = { editingId = null }
    val cancel = { if (!model.busy.value && model.editorResult.value == null) close() }
    val edit: (Long) -> Unit = {
        editorSession = UUID.randomUUID().toString()
        editingId = it
    }
    val startEntry: (TransactionType) -> Unit = { type ->
        newType = type
        choosingType = false
        edit(0L)
    }
    val currentId = editingId
    BackHandler(enabled = currentId != null || tab != 0) {
        if (currentId == null) tab = 0 else cancel()
    }
    Scaffold(
        bottomBar = {
            if (currentId == null) NavigationBar {
                tabs.forEachIndexed { index, title ->
                    NavigationBarItem(
                        selected = index == tab, onClick = { tab = index },
                        icon = { Text(tabIcons[index]) }, label = { Text(title) }
                    )
                }
            }
        },
        floatingActionButton = {
            // 합계는 조회 전용이므로 홈에서 등록 진입점을 표시하지 않는다.
            val canAddEntry = tab == 1 || (tab == 0 && summary.newType != null)
            if (canAddEntry && currentId == null) ExtendedFloatingActionButton(
                modifier = Modifier.testTag("add-entry"),
                onClick = {
                    if (!model.busy.value && model.paymentDefaults.value != null) {
                        if (tab == 1) choosingType = true
                        else summary.newType?.let(startEntry)
                    }
                }, text = { Text("거래 추가") }, icon = { Text("+") }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).padding(horizontal = 16.dp)) {
            if (currentId != null) {
                val entry = entries.firstOrNull { it.id == currentId }
                val type = entry?.let { row -> TransactionType.entries.firstOrNull { it.code == row.type } } ?: newType
                // 입력 유형별 제목은 strings.xml의 등록·수정 제목을 사용한다.
                val title = when (currentId) {
                    0L -> stringResource(R.string.entry_register_title, type.label)
                    -1L -> stringResource(R.string.entry_batch_title)
                    else -> stringResource(R.string.entry_edit_title, type.label)
                }
                when {
                    currentId == -1L -> {
                        Text(title, style = MaterialTheme.typography.headlineSmall)
                        BatchEditor(categories, methods, newType, defaults.orEmpty(), busy, { model.saveBatch(it, close) }, close)
                    }
                    currentId == 0L || entry != null -> key(editorSession) {
                        EntryEditor(
                            entry, type, defaults, categories, methods, vendors, model,
                            busy, editorResult?.takeIf { it.session == editorSession },
                            { row, keepOpen -> model.save(row, editorSession, keepOpen) },
                            { entry?.let { model.delete(it, close) } }, close, cancel, title,
                            openBatch = if (currentId == 0L && type == TransactionType.SALES) ({
                                if (!model.busy.value && model.editorResult.value == null) editingId = -1L
                            }) else null
                        )
                    }
                    else -> TextButton(onClick = close) { Text("돌아가기") }
                }
            } else stateHolder.SaveableStateProvider(tab) {
                if (tab != 0) Text(tabs[tab], style = MaterialTheme.typography.headlineSmall)
                when (tab) {
                    0 -> Home(entries, categories, methods, summary, { summary = it }, edit, onToday = {
                        requestedDay = it.toEpochDay()
                        todayRequest++
                    }) { tab = 4 }
                    1 -> HistoryScreen(entries, categories, methods, edit, todayRequest, requestedDay)
                    2 -> Text("영수증 기능은 추후 제공됩니다.")
                    3 -> StatisticsScreen(entries, categories, methods, vendors)
                    4 -> SettingsScreen(model, categories, methods, vendors, busy)
                }
            }
        }
    }
    if (choosingType) AlertDialog(
        onDismissRequest = { choosingType = false },
        title = { Text(stringResource(R.string.entry_choose_type)) },
        text = { Column { TransactionType.entries.forEach { type ->
            TextButton(onClick = { startEntry(type) }) { Text(type.label) }
        } } },
        confirmButton = { TextButton(onClick = { choosingType = false }) { Text("취소") } }
    )
    error?.let { message ->
        AlertDialog(
            onDismissRequest = model::clearError,
            text = { Text(message) },
            confirmButton = { TextButton(onClick = model::clearError) { Text("확인") } }
        )
    }
}
