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
import java.time.YearMonth
import com.hopeone.ollibudget.ui.theme.OlliBudgetTheme

import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import com.hopeone.ollibudget.ui.theme.AppColors
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import com.hopeone.ollibudget.ui.theme.BudgetStyle

private val tabIcons = listOf(
    R.drawable.ic_budget_home, R.drawable.ic_budget_calendar, R.drawable.ic_budget_month,
    R.drawable.ic_budget_chart, R.drawable.ic_budget_settings
)

// 시스템 탐색 영역 위에 띄우고 선택된 탭만 골드 계열 캡슐로 표시한다.
@Composable
internal fun BudgetNavigation(tab: Int, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.navigationBarsPadding().padding(horizontal = BudgetStyle.margin, vertical = 8.dp),
        shape = CircleShape, color = colors.surface, shadowElevation = 3.dp
    ) {
        Row(Modifier.fillMaxWidth().selectableGroup().padding(4.dp)) {
            stringArrayResource(R.array.budget_tabs).forEachIndexed { index, title ->
                val active = index == tab
                Surface(
                    modifier = Modifier.weight(1f), shape = CircleShape,
                    color = colors.surface,
                    contentColor = if (active) colors.primary else colors.onSurfaceVariant
                ) {
                    Column(
                        Modifier.selectable(active, role = Role.Tab) { select(index) }
                            .heightIn(min = 56.dp).padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(painterResource(tabIcons[index]), null, Modifier
                            .background(if (active) colors.primaryContainer else colors.surface, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp).size(20.dp))
                        Text(title, maxLines = 1, style = MaterialTheme.typography.labelMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
    }
}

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
internal fun BudgetApp(model: BudgetViewModel, allowSettings: Boolean = true) {
    // 홈의 오늘 동작만 거래내역 달력에 전달한다. 탭을 다시 열어도 사용자가 고른 날짜는 유지한다.
    var todayRequest by rememberSaveable { mutableIntStateOf(0) }
    var requestedDay by rememberSaveable { mutableLongStateOf(java.time.LocalDate.now().toEpochDay()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // 통계에서 월을 열어도 탭별 저장 상태와 통계 목록 위치를 유지한다.
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var summary by rememberSaveable { mutableStateOf(HomeSummary.INCOME) }
    val homeMonth = rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var fromYear by rememberSaveable { mutableStateOf(false) }
    var legacy by rememberSaveable { mutableStateOf(false) }
    var initialDay by rememberSaveable { mutableStateOf<Long?>(null) }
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
    BackHandler(enabled = currentId != null || tab != 0 || fromYear) {
        when {
            currentId != null -> cancel()
            legacy -> legacy = false
            fromYear -> { tab = 2; fromYear = false }
            else -> tab = 0
        }
    }
    Scaffold(
        bottomBar = {
            if (currentId == null) BudgetNavigation(tab) {
                // 설정 탭을 차단하면 계정 연결 및 백업 화면도 생성되지 않는다.
                if ((!allowSettings && it == 4) || model.backupRunning.value) return@BudgetNavigation
                legacy = false
                fromYear = false
                tab = it
            }
        },
        floatingActionButton = {
            if ((tab == 0 || (tab == 1 && legacy)) && currentId == null) {
                val addEntry = {
                    if (!model.busy.value && model.paymentDefaults.value != null) {
                        newType = if (tab == 0) (summary.newType ?: TransactionType.SALES) else TransactionType.PURCHASE
                        initialDay = null
                        edit(0L)
                    }
                }
                // 홈만 둥근 사각형 버튼을 사용하고 거래내역의 기존 버튼은 유지한다.
                if (tab == 0) FloatingActionButton(
                    onClick = addEntry, modifier = Modifier.testTag("add-entry").size(52.dp),
                    shape = BudgetStyle.card, containerColor = AppColors.PrimaryBrown,
                    contentColor = AppColors.Surface
                ) {
                    Icon(painterResource(R.drawable.ic_budget_add), stringResource(R.string.budget_add))
                } else ExtendedFloatingActionButton(
                    modifier = Modifier.testTag("add-entry"), onClick = addEntry,
                    text = { Text(stringResource(R.string.budget_add)) },
                    icon = { Icon(painterResource(R.drawable.ic_budget_add), null) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    ) { padding ->
        // 등록·수정에서는 입력 폼만 안쪽 여백을 두고 선택 패널은 화면 양 끝까지 펼친다.
        val contentPadding = if ((currentId == null && (legacy || tab != 1)) || currentId == -1L) BudgetStyle.margin else 0.dp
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
                                openBatch = if (currentId == 0L && type != TransactionType.PURCHASE && initialDay == null) ({
                                    if (!model.busy.value && model.editorResult.value == null) editingId = -1L
                                }) else null,
                                selectType = if (currentId == 0L && initialDay == null &&
                                    (tab != 0 || type != TransactionType.DAILY_SALES)) ({ newType = it }) else null,
                                cashOnly = tab == 0,
                                initialDay = initialDay
                            )
                        }
                    }
                    else -> TextButton(onClick = close) { Text("돌아가기") }
                }
            } else stateHolder.SaveableStateProvider(tab) {
                if (legacy) TextButton(onClick = { legacy = false }) { Text(if (tab == 1) "달력으로" else "분석으로") }
                if (tab == 4) Text(stringArrayResource(R.array.budget_tabs)[tab], Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.headlineSmall)
                when (tab) {
                    0 -> Home(entries, categories, methods, edit, summary, { summary = it }, monthState = homeMonth, onToday = {
                        monthText = YearMonth.from(it).toString()
                        requestedDay = it.toEpochDay()
                        todayRequest++
                    })
                    1 -> if (legacy) HistoryScreen(entries, categories, methods, edit, todayRequest, requestedDay)
                    else CalendarScreen(entries, categories, methods, YearMonth.parse(monthText),
                        { monthText = it.toString() }, { legacy = true }, edit,
                        canAdd = !busy && defaults != null
                    ) { day, type ->
                        initialDay = day
                        newType = type
                        edit(0L)
                    }
                    2 -> AnnualScreen(entries, { tab = 3; legacy = true }) {
                        homeMonth.value = it.toString()
                        fromYear = true
                        tab = 0
                    }
                    3 -> StatisticsScreen(entries, categories, methods, vendors, legacy) { legacy = it }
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
