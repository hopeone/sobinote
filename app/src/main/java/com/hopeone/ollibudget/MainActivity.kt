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
    var newType by rememberSaveable { mutableStateOf(TransactionType.PURCHASE) }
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
            if ((tab == 0 || tab == 1) && currentId == null) ExtendedFloatingActionButton(
                modifier = Modifier.testTag("add-entry"),
                onClick = {
                    if (!model.busy.value && model.paymentDefaults.value != null) {
                        newType = TransactionType.PURCHASE
                        edit(0L)
                    }
                }, text = { Text("거래 추가") }, icon = { Text("+") }
            )
        }
    ) { padding ->
        // 등록·수정에서는 입력 폼만 안쪽 여백을 두고 선택 패널은 화면 양 끝까지 펼친다.
        val contentPadding = if (currentId == null || currentId == -1L) 16.dp else 0.dp
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).padding(horizontal = contentPadding)) {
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
                        // 새 거래의 유형별 초안을 등록 화면 안에서 따로 보관한다.
                        val drafts = rememberSaveableStateHolder()
                        drafts.SaveableStateProvider(type.name) {
                            EntryEditor(
                                entry, type, defaults, categories, methods, vendors, model,
                                busy, editorResult?.takeIf { it.session == editorSession },
                                { row, keepOpen -> model.save(row, editorSession, keepOpen) },
                                { entry?.let { model.delete(it, close) } }, close, cancel, title,
                                openBatch = if (currentId == 0L && type == TransactionType.SALES) ({
                                    if (!model.busy.value && model.editorResult.value == null) editingId = -1L
                                }) else null,
                                selectType = if (currentId == 0L) ({ newType = it }) else null
                            )
                        }
                    }
                    else -> TextButton(onClick = close) { Text("돌아가기") }
                }
            } else stateHolder.SaveableStateProvider(tab) {
                if (tab != 0) Text(tabs[tab], style = MaterialTheme.typography.headlineSmall)
                when (tab) {
                    0 -> Home(entries, categories, methods, edit, onToday = {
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
    error?.let { message ->
        AlertDialog(
            onDismissRequest = model::clearError,
            text = { Text(message) },
            confirmButton = { TextButton(onClick = model::clearError) { Text("확인") } }
        )
    }
}
