package com.hopeone.ollibudget

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.hopeone.ollibudget.data.*
import kotlinx.coroutines.delay
import kotlin.math.abs

private data class Option(val id: Long, val name: String)

@Composable
internal fun SettingsScreen(
    model: BudgetViewModel,
    categories: List<Category>,
    methods: List<PaymentMethod>,
    vendors: List<Vendor>,
    busy: Boolean,
    fixedSection: Int? = null,
    fixedType: TransactionType? = null
) {
    var selectedSection by rememberSaveable { mutableIntStateOf(0) }
    var selectedType by rememberSaveable { mutableStateOf(TransactionType.SALES) }
    val section = fixedSection ?: selectedSection
    val type = fixedType ?: selectedType
    var editId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    val labels = listOf("카테고리", "거래수단", "거래처", "앱 설정")
    val categoryRows = categories.filter { it.active && it.type == type.code }
    val methodRows = methods.filter { it.active && it.type == type.code }
    val vendorRows = vendors.filter { it.active }
    val options = when (section) {
        0 -> categoryRows.map { Option(it.id, it.name) }
        1 -> methodRows.map { Option(it.id, it.name) }
        else -> vendorRows.map { Option(it.id, it.name) }
    }
    fun move(index: Int, delta: Int) {
        if (delta == 0 || index !in options.indices || index + delta !in options.indices) return
        val order = options.toMutableList()
        order.add(index + delta, order.removeAt(index))
        val positions = order.mapIndexed { position, option -> option.id to position }.toMap()
        if (section == 0) model.saveCategories(categoryRows.map { it.copy(position = positions.getValue(it.id)) })
        if (section == 1) model.savePaymentMethods(methodRows.map { it.copy(position = positions.getValue(it.id)) })
    }
    if (fixedSection == null) Choice("관리", labels.indices.toList(), section, { labels[it] }) { selectedSection = it }
    if (section == 3) {
        AppSettings(model)
        return
    }
    if (section != 2 && fixedType == null) Choice("거래 유형", TransactionType.entries, type, { it.label }) { selectedType = it }
    Button(onClick = { editId = 0L }, enabled = !busy) { Text("${labels[section]} 추가") }
    key(section, type) {
        ManagementRows(options, allowDrag = section != 2, busy = busy, onMove = ::move,
            edit = { editId = it }, delete = { deleteId = it })
    }
    editId?.let { id ->
        var name by rememberSaveable(id) { mutableStateOf(options.firstOrNull { it.id == id }?.name.orEmpty()) }
        val valid = name.isNotBlank() && options.none { it.id != id && it.name.equals(name.trim(), true) }
        val done = { editId = null }
        AlertDialog(
            onDismissRequest = { if (!busy) done() },
            title = { Text("${labels[section]} ${if (id == 0L) "추가" else "수정"}") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("이름") }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = valid && !busy, onClick = {
                    val value = name.trim()
                    when (section) {
                        0 -> model.saveCategories(listOf(categoryRows.firstOrNull { it.id == id }?.copy(name = value)
                            ?: Category(type = type.code, name = value, position = (categoryRows.maxOfOrNull { it.position } ?: -1) + 1)), done)
                        1 -> model.savePaymentMethods(listOf(methodRows.firstOrNull { it.id == id }?.copy(name = value)
                            ?: PaymentMethod(type = type.code, name = value, position = (methodRows.maxOfOrNull { it.position } ?: -1) + 1)), done)
                        2 -> model.saveVendor(Vendor(id = id, name = value), done)
                    }
                }) { Text("저장") }
            },
            dismissButton = { TextButton(onClick = done, enabled = !busy) { Text("취소") } }
        )
    }
    deleteId?.let { id ->
        val done = { deleteId = null }
        AlertDialog(
            onDismissRequest = { if (!busy) done() },
            title = { Text("${labels[section]} 항목을 삭제하시겠습니까?") },
            text = { Text("이 항목을 사용한 기존 거래는 보존됩니다.") },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                when (section) {
                    0 -> categoryRows.firstOrNull { it.id == id }?.let { model.saveCategories(listOf(it.copy(active = false)), done) }
                    1 -> methodRows.firstOrNull { it.id == id }?.let { model.savePaymentMethods(listOf(it.copy(active = false)), done) }
                    2 -> vendorRows.firstOrNull { it.id == id }?.let { model.saveVendor(it.copy(active = false), done) }
                }
            }) { Text("삭제") } },
            dismissButton = { TextButton(onClick = done, enabled = !busy) { Text("취소") } }
        )
    }
}

@Composable
internal fun ManagementDialog(
    model: BudgetViewModel, categories: List<Category>, methods: List<PaymentMethod>, vendors: List<Vendor>,
    busy: Boolean, section: Int, type: TransactionType, close: () -> Unit
) {
    Dialog(onDismissRequest = { if (!busy) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.85f), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    // 거래처는 유형 공통이므로 수입·지출 접두어를 붙이지 않는다.
                    val title = when (section) {
                        0 -> "${type.label} ${stringResource(R.string.entry_manage_categories)}"
                        1 -> "${type.label} ${stringResource(R.string.entry_manage_methods)}"
                        else -> stringResource(R.string.entry_manage_vendors)
                    }
                    Text(title,
                        style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = close, enabled = !busy) { Text("닫기") }
                }
                SettingsScreen(model, categories, methods, vendors, busy, fixedSection = section, fixedType = type)
            }
        }
    }
}

@Composable
private fun ManagementRows(
    options: List<Option>, allowDrag: Boolean, busy: Boolean,
    onMove: (Int, Int) -> Unit, edit: (Long) -> Unit, delete: (Long) -> Unit
) {
    val listState = rememberLazyListState()
    var draggedId by remember { mutableStateOf<Long?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    // 손잡이 크기와 자동 스크롤이 시작되는 가장자리 폭이다.
    val handleSize = 44.dp
    val edge = with(LocalDensity.current) { handleSize.toPx() }
    val currentOptions by rememberUpdatedState(options)
    val move by rememberUpdatedState(onMove)
    val target by remember {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2f - dragY) }
        }
    }
    LaunchedEffect(draggedId, edge) {
        if (draggedId == null) return@LaunchedEffect
        while (true) {
            val bounds = listState.layoutInfo
            val step = when {
                dragY < bounds.viewportStartOffset + edge -> -edge / 5
                dragY > bounds.viewportEndOffset - edge -> edge / 5
                else -> 0f
            }
            if (step != 0f) listState.scrollBy(step)
            delay(16)
        }
    }
    if (allowDrag && options.size > 1) {
        Text(stringResource(R.string.management_drag_hint), style = MaterialTheme.typography.bodySmall)
    }
    val dragModifier = if (!allowDrag || busy || options.size < 2) Modifier else Modifier.pointerInput(edge) {
        detectDragGesturesAfterLongPress(
            onDragStart = { start ->
                if (start.x <= edge) {
                    val item = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                        start.y >= it.offset && start.y < it.offset + it.size
                    }
                    if (item != null) {
                        dragY = start.y
                        draggedId = item.key as? Long
                    }
                }
            },
            onDrag = { change, distance ->
                if (draggedId != null) {
                    change.consume()
                    dragY += distance.y
                }
            },
            onDragCancel = { draggedId = null },
            onDragEnd = {
                val id = draggedId
                val to = target?.index
                draggedId = null
                if (id != null && to != null) {
                    val from = currentOptions.indexOfFirst { it.id == id }
                    if (from >= 0) move(from, to - from)
                }
            }
        )
    }
    LazyColumn(modifier = dragModifier, state = listState, userScrollEnabled = draggedId == null) {
        items(options, key = { it.id }) { option ->
            val index = options.indexOf(option)
            val dragging = draggedId != null
            val highlighted = dragging && target?.key == option.id
            Row(
                Modifier.fillMaxWidth().background(
                    if (highlighted) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent
                ).padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (allowDrag) {
                    val moveUp = stringResource(R.string.management_move_up)
                    val moveDown = stringResource(R.string.management_move_down)
                    val dragLabel = stringResource(R.string.management_drag_label, option.name)
                    val actions = buildList {
                        if (!busy && index > 0) add(CustomAccessibilityAction(moveUp) { onMove(index, -1); true })
                        if (!busy && index < options.lastIndex) add(CustomAccessibilityAction(moveDown) { onMove(index, 1); true })
                    }
                    Box(
                        Modifier.size(handleSize).semantics {
                            contentDescription = dragLabel
                            customActions = actions
                        },
                        contentAlignment = Alignment.Center
                    ) { Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_budget_drag), null, tint = MaterialTheme.colorScheme.primary) }
                }
                Text(option.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { edit(option.id) }, enabled = !busy && !dragging) { Text("수정") }
                TextButton(onClick = { delete(option.id) }, enabled = !busy && !dragging) { Text("삭제") }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun AppSettings(model: BudgetViewModel) {
    var showDrive by rememberSaveable { mutableStateOf(false) }
    if (showDrive) {
        DriveSyncScreen(model) { showDrive = false }
        return
    }
    val context = LocalContext.current
    val dark by model.darkTheme.collectAsState()
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Choice("테마", listOf(true, false), dark, { if (it) "차콜·골드" else "화이트·인디고" }, change = model::setDarkTheme)
    OutlinedButton(onClick = {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }) { Text("알림 설정") }
    OutlinedButton(onClick = { showDrive = true }) { Text(stringResource(R.string.drive_sync_title)) }
    Text("앱 버전 ${version.orEmpty()}", Modifier.padding(vertical = 12.dp))
}
