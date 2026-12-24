package com.hopeone.ollibudget

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.painterResource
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex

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
    var selectedSection by rememberSaveable { mutableIntStateOf(3) }
    var selectedType by rememberSaveable { mutableStateOf(TransactionType.SALES) }
    val section = fixedSection ?: selectedSection
    val type = fixedType ?: selectedType
    var editId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    val labels = listOf("카테고리", "거래수단", "거래처", "앱 설정")
    val categoryRows = categories.filter { it.active && it.type == type.code }
    val methodRows = methods.filter { it.active && it.type == type.code }
    val vendorRows = vendors.filter { it.active }
    val original = when (section) {
        0 -> categoryRows.map { Option(it.id, it.name) }
        1 -> methodRows.map { Option(it.id, it.name) }
        else -> vendorRows.map { Option(it.id, it.name) }
    }
    // 정렬 중에는 Room의 이전 순서가 다시 와도 이 화면의 작업 목록을 유지한다.
    var pending by remember(section, type) { mutableStateOf<List<Option>?>(null) }
    var saved by remember(section, type) { mutableStateOf(false) }
    val options = pending ?: original
    val ordering = pending != null
    val sameItems = original.map { it.id }.toSet() == options.map { it.id }.toSet()
    LaunchedEffect(saved, original) {
        // 쓰기 성공과 새 순서 수신이 모두 확인된 뒤에만 Room 목록으로 전환한다.
        if (saved && (!sameItems || original.map { it.id } == options.map { it.id })) {
            pending = null
            saved = false
        }
    }
    fun move(index: Int, delta: Int) {
        val order = pending?.toMutableList() ?: return
        if (saved || delta == 0 || index !in order.indices || index + delta !in order.indices) return
        order.add(index + delta, order.removeAt(index))
        pending = order
    }
    fun commitOrder() {
        if (!sameItems || saved) return
        val positions = options.mapIndexed { position, option -> option.id to position }.toMap()
        if (section == 0) model.saveCategories(categoryRows.map { it.copy(position = positions.getValue(it.id)) }) { saved = true }
        if (section == 1) model.savePaymentMethods(methodRows.map { it.copy(position = positions.getValue(it.id)) }) { saved = true }
    }
    if (section == 3) {
        AppSettings(model) { selectedSection = it }
        return
    }
    if (fixedSection == null) {
        BackHandler { selectedSection = 3 }
        TextButton({ selectedSection = 3 }) {
            Icon(painterResource(R.drawable.ic_budget_back), null)
            Text("${labels[section]} 관리")
        }
    }
    if (!ordering && section != 2 && fixedType == null) Choice("거래 유형", TransactionType.entries, type, { it.label }) { selectedType = it }
    BackHandler(enabled = ordering) { if (!busy && !saved) pending = null }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (ordering) {
            Button(::commitOrder, enabled = !busy && !saved && sameItems) { Text("완료") }
            TextButton({ pending = null }, enabled = !busy && !saved) { Text("취소") }
        } else {
            Button({ editId = 0L }, enabled = !busy) { Text("${labels[section]} 추가") }
            if (section != 2) TextButton({ pending = original }, enabled = !busy && original.size > 1) { Text("순서 변경") }
        }
    }
    if (!sameItems) Text("목록이 변경되었습니다. 취소한 뒤 다시 정렬해 주세요.")
    key(section, type) {
        ManagementRows(options, allowDrag = ordering, busy = busy || saved, onMove = ::move,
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

// 오프셋은 현재 슬롯의 시작점 기준 픽셀이다. 이웃 행의 절반을 넘을 때만 이동한다.
internal data class OrderDrag(val index: Int, val offset: Float = 0f) {
    fun advance(distance: Float, heightAt: (Int) -> Int?): OrderDrag {
        var next = index
        var remaining = offset + distance
        val direction = if (remaining > 0f) 1 else -1
        while (true) {
            val height = heightAt(next + direction) ?: break
            if (height <= 0 || remaining * direction <= height / 2f) break
            next += direction
            // 행마다 글자 줄 수가 달라도 손가락과 잡은 지점 사이의 거리를 보존한다.
            remaining -= direction * height
        }
        return OrderDrag(next, remaining)
    }
}

@Composable
private fun ManagementRows(
    options: List<Option>, allowDrag: Boolean, busy: Boolean,
    onMove: (Int, Int) -> Unit, edit: (Long) -> Unit, delete: (Long) -> Unit
) {
    val listState = rememberLazyListState()
    var draggedId by remember { mutableStateOf<Long?>(null) }
    var drag by remember { mutableStateOf(OrderDrag(0)) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    var startY by remember { mutableFloatStateOf(0f) }
    var grabY by remember { mutableFloatStateOf(0f) }
    val handleSize = 48.dp
    val edge = with(LocalDensity.current) { handleSize.toPx() }
    val move by rememberUpdatedState(onMove)

    fun updateDrag() {
        val visible = listState.layoutInfo.visibleItemsInfo
        val row = visible.firstOrNull { it.key == draggedId } ?: return
        // 이전 이동이 아직 배치되지 않았다면 다음 프레임에 최신 손가락 위치로 재계산한다.
        if (row.index != drag.index) return
        val distance = fingerY - grabY - row.offset - drag.offset
        val next = drag.advance(distance) { index -> visible.firstOrNull { it.index == index }?.size }
        if (next.index != drag.index) {
            // 첫 행의 키가 바뀔 때 LazyColumn이 해당 키를 따라 스크롤하지 않도록 한다.
            listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
            move(drag.index, next.index - drag.index)
        }
        drag = next
    }
    LaunchedEffect(draggedId, edge, allowDrag, busy) {
        if (!allowDrag || busy) draggedId = null
        while (draggedId != null) {
            withFrameNanos { }
            if (draggedId == null) break
            val bounds = listState.layoutInfo
            val step = when {
                // 첫 행이나 끝 행의 손잡이를 누른 채 멈춘 동안에는 스크롤하지 않는다.
                fingerY < startY && fingerY < bounds.viewportStartOffset + edge -> -edge / 6
                fingerY > startY && fingerY > bounds.viewportEndOffset - edge -> edge / 6
                else -> 0f
            }
            if (step != 0f) listState.scrollBy(step)
            // 실제 배치 좌표에는 소비된 스크롤만 반영되므로 끝에서도 보정량이 누적되지 않는다.
            updateDrag()
        }
    }
    if (allowDrag && options.size > 1) {
        Text(stringResource(R.string.management_drag_hint), style = MaterialTheme.typography.bodySmall)
    }
    val dragModifier = if (!allowDrag || busy || options.size < 2) Modifier else Modifier.pointerInput(edge) {
        detectDragGesturesAfterLongPress(
            onDragStart = { start ->
                if (start.x >= size.width - edge) {
                    val item = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                        start.y >= it.offset && start.y < it.offset + it.size
                    }
                    if (item != null) {
                        drag = OrderDrag(item.index)
                        startY = start.y
                        fingerY = start.y
                        grabY = start.y - item.offset
                        draggedId = item.key as? Long
                    }
                }
            },
            onDrag = { change, _ ->
                if (draggedId != null) {
                    change.consume()
                    fingerY = change.position.y
                    updateDrag()
                }
            },
            onDragCancel = { draggedId = null },
            onDragEnd = { draggedId = null }
        )
    }
    LazyColumn(modifier = dragModifier, state = listState, userScrollEnabled = draggedId == null) {
        items(options, key = { it.id }) { option ->
            val index = options.indexOf(option)
            val dragging = draggedId != null
            val highlighted = draggedId == option.id
            Column(Modifier.fillMaxWidth().zIndex(if (highlighted) 1f else 0f)
                .graphicsLayer { translationY = if (highlighted) drag.offset else 0f }) {
                Row(
                    Modifier.fillMaxWidth().background(
                        if (highlighted) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent
                    ).padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(option.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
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
                    } else {
                        TextButton(onClick = { edit(option.id) }, enabled = !busy && !dragging) { Text("수정") }
                        TextButton(onClick = { delete(option.id) }, enabled = !busy && !dragging) { Text("삭제") }
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun AppSettings(model: BudgetViewModel, manage: (Int) -> Unit) {
    var drive by rememberSaveable { mutableStateOf<Boolean?>(null) }
    drive?.let { restore ->
        DriveSyncScreen(model, restore) { drive = null }
        return
    }
    val context = LocalContext.current
    val dark by model.darkTheme.collectAsState()
    val version = remember(context) { installedVersion(context) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        SettingsHeading("기본 설정")
        SettingsItem("카테고리 관리", R.drawable.ic_budget_categories) { manage(0) }
        SettingsItem("거래수단 관리", R.drawable.ic_budget_receipt) { manage(1) }
        SettingsItem("거래처 관리", R.drawable.ic_budget_vendor) { manage(2) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_budget_settings), null, Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Choice("테마", listOf(true, false), dark, { if (it) "차콜·골드" else "아이보리·골드" }, change = model::setDarkTheme)
        }
        SettingsItem("알림 설정", R.drawable.ic_budget_bell) {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
        SettingsHeading("백업 및 복원")
        SettingsItem(stringResource(R.string.drive_backup_now), R.drawable.ic_budget_backup) { drive = false }
        SettingsItem(stringResource(R.string.drive_restore), R.drawable.ic_budget_restore) { drive = true }
        SettingsHeading("앱 정보")
        Text("소비노트", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("현재 버전")
            Text("v$version")
        }
        UpdateCheck()
    }
}

@Composable
private fun SettingsHeading(title: String) {
    HorizontalDivider(Modifier.padding(vertical = 10.dp))
    Text(title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
}

@Composable
internal fun SettingsItem(title: String, icon: Int, enabled: Boolean = true, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = click).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, Modifier.padding(start = 12.dp))
    }
}
