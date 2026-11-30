package com.hopeone.ollibudget

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hopeone.ollibudget.data.*
import java.time.LocalDate

// 입력창·버튼 내부 여백과 항목 사이 간격을 조정한다. 글자 크기와 색상은 기존 테마를 사용한다.
internal val CompactButtonPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
private val CompactFieldHeight = 48.dp
private val CompactFieldPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
private val EntrySpacing = 4.dp
internal val BudgetIconTouchSize = 48.dp

@Composable
internal fun BudgetIconButton(icon: Int, label: Int, tint: Color = LocalContentColor.current, action: () -> Unit) {
    IconButton(onClick = action, modifier = Modifier.size(BudgetIconTouchSize)) {
        Icon(painterResource(icon), stringResource(label), Modifier.size(24.dp), tint = tint)
    }
}

private val amountInput = InputTransformation {
    val input = asCharSequence().toString()
    for (index in input.indices.reversed()) {
        if (input[index] !in '0'..'9') delete(index, index + 1)
    }
    if (length > 0 && asCharSequence().toString().toLongOrNull() == null) revertAllChanges()
}

// 천 단위 콤마는 화면에만 추가하고 Compose가 커서와 선택 범위의 위치를 변환한다.
internal val amountOutput = OutputTransformation {
    for (position in (length - 3) downTo 1 step 3) insert(position, ",")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AmountField(state: TextFieldState, label: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedTextField(
        state = state, modifier = modifier.fillMaxWidth().heightIn(min = CompactFieldHeight), enabled = enabled,
        label = { Text(label) }, lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        inputTransformation = amountInput, outputTransformation = amountOutput,
        contentPadding = CompactFieldPadding
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EntryEditor(
    entry: BudgetEntry?, type: TransactionType, defaults: Map<TransactionType, Long?>?,
    categories: List<Category>, methods: List<PaymentMethod>, vendors: List<Vendor>,
    model: BudgetViewModel, busy: Boolean, outcome: EditorSaveResult?,
    save: (BudgetEntry, Boolean) -> Unit, delete: () -> Unit, close: () -> Unit, cancel: () -> Unit, title: String, openBatch: (() -> Unit)?
) {
    val form = entryForm(type)
    val fields = if (entry == null) form.registration else form.editing
    val showDescription = EntryField.DESCRIPTION in fields
    var day by rememberSaveable { mutableLongStateOf(entry?.day ?: LocalDate.now().toEpochDay()) }
    val description = rememberTextFieldState(entry?.description.orEmpty())
    val amount = rememberTextFieldState(entry?.amount?.toString().orEmpty())
    val memo = rememberTextFieldState(entry?.memo.orEmpty())
    var categoryId by rememberSaveable { mutableStateOf(entry?.categoryId) }
    var paymentId by rememberSaveable { mutableStateOf(if (entry != null) entry.paymentMethodId else defaults?.get(type)?.takeIf { EntryField.PAYMENT in fields }) }
    var vendorId by rememberSaveable { mutableStateOf(entry?.vendorId) }
    val categoryRows = categories.filter { it.type == type.code && (it.active || it.id == entry?.categoryId) }
    val methodRows = methods.filter { it.type == type.code && (it.active || it.id == entry?.paymentMethodId) }
    val vendorRows = vendors.filter { it.active || it.id == vendorId }
    var attachment by rememberSaveable { mutableStateOf(entry?.receiptName) }
    var importing by remember { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var management by rememberSaveable { mutableStateOf<Int?>(null) }
    val descriptionFocus = remember { FocusRequester() }
    var focusAfterSave by rememberSaveable { mutableStateOf(false) }
    fun draft() = arrayListOf(day.toString(), categoryId?.toString(), paymentId?.toString(), vendorId?.toString(),
        description.text.toString(), amount.text.toString(), memo.text.toString(), attachment)
    var baseline by rememberSaveable { mutableStateOf(draft()) }
    var pendingExit by rememberSaveable { mutableStateOf<Int?>(null) }

    fun requestExit(batch: Boolean = false) {
        if (busy || importing || outcome != null) return
        if (draft() != baseline) pendingExit = if (batch) 1 else 0
        else if (batch) openBatch?.invoke() else cancel()
    }

    BackHandler { requestExit() }
    LaunchedEffect(outcome) {
        if (outcome == null) return@LaunchedEffect
        if (outcome.keepOpen) {
            description.edit { replace(0, length, "") }
            amount.edit { replace(0, length, "") }
            memo.edit { replace(0, length, "") }
            attachment = null
            baseline = draft()
            model.acknowledgeSave(outcome)
            focusAfterSave = true
        } else {
            model.acknowledgeSave(outcome)
            close()
        }
    }
    LaunchedEffect(focusAfterSave, busy) {
        if (focusAfterSave && !busy) {
            descriptionFocus.requestFocus()
            focusAfterSave = false
        }
    }
    val value = amount.text.toString().toLongOrNull()
    val activeCategoryId = categoryId?.takeIf { id -> categoryRows.any { it.id == id } }
    val activePaymentId = paymentId?.takeIf { id -> methodRows.any { it.id == id } }
    val canSave = defaults != null && !busy && outcome == null && !importing && (!form.requiresDescription || description.text.isNotBlank()) && value != null && value > 0
    fun submit(keepOpen: Boolean) {
        save(BudgetEntry(
            id = entry?.id ?: 0, type = type.code, day = day, description = description.text.toString().trim(),
            amount = checkNotNull(value), categoryId = activeCategoryId, paymentMethodId = activePaymentId,
            vendorId = vendorId, memo = memo.text.toString().trim(), receiptName = attachment, savedAt = entry?.savedAt
        ), keepOpen)
    }
    val topFields = fields.filter { it == EntryField.DATE || it == EntryField.CATEGORY || it == EntryField.PAYMENT }
    val actionsEnabled = !busy && !importing && outcome == null

    // 글자가 큰 좁은 창에서는 같은 순서로 세로 배치해 버튼이 겹치지 않게 한다.
    val renderTopField: @Composable (EntryField, Modifier) -> Unit = { field, modifier ->
        when (field) {
            EntryField.DATE -> {
                val selectedDate = LocalDate.ofEpochDay(day)
                DateField(day, trigger = { open ->
                    EntryHeaderButton(
                        stringResource(R.string.entry_date),
                        stringResource(R.string.entry_short_date, selectedDate.monthValue, selectedDate.dayOfMonth),
                        modifier, actionsEnabled, open
                    )
                }) { day = it }
            }
            EntryField.CATEGORY -> EntryHeaderChoice(
                stringResource(R.string.entry_category), listOf(null) + categoryRows.map { it.id }, activeCategoryId,
                { id -> categoryRows.firstOrNull { it.id == id }?.name }, R.string.entry_manage_categories,
                modifier, actionsEnabled, onManage = { management = 0 }
            ) { categoryId = it }
            EntryField.PAYMENT -> EntryHeaderChoice(
                stringResource(R.string.entry_payment), listOf(null) + methodRows.map { it.id }, activePaymentId,
                { id -> methodRows.firstOrNull { it.id == id }?.name }, R.string.entry_manage_methods,
                modifier, actionsEnabled, onManage = { management = 1 }
            ) { paymentId = it }
            else -> Unit
        }
    }

    // 키패드 여백은 전체 폼에 한 번만 적용한다. 입력 영역만 스크롤하고 하단 버튼은 키패드 위에 고정한다.
    Column(
        Modifier.fillMaxSize().imePadding().padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(EntrySpacing)
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(EntrySpacing)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BudgetIconButton(R.drawable.ic_budget_back, R.string.entry_back) { requestExit() }
                Text(title, style = MaterialTheme.typography.headlineSmall)
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 244.dp * LocalDensity.current.fontScale) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EntrySpacing)) {
                        topFields.forEach { field -> key(field) { renderTopField(field, Modifier.weight(1f)) } }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(EntrySpacing)) {
                        topFields.forEach { field -> key(field) { renderTopField(field, Modifier.fillMaxWidth()) } }
                    }
                }
            }
            if (openBatch != null) TextButton(onClick = { requestExit(batch = true) }, enabled = !busy && outcome == null,
                contentPadding = CompactButtonPadding) { Text(stringResource(R.string.entry_batch_action)) }
            // 각 유형의 필드 순서는 전용 폼 구성에서 결정한다.
            for (field in fields.filterNot { it in topFields }) key(field) {
                when (field) {
                    EntryField.DATE, EntryField.CATEGORY, EntryField.PAYMENT -> Unit
                    EntryField.DESCRIPTION -> {
                        OutlinedTextField(
                            state = description, modifier = Modifier.fillMaxWidth().heightIn(min = CompactFieldHeight).focusRequester(descriptionFocus),
                            label = { Text(stringResource(R.string.entry_description)) }, lineLimits = TextFieldLineLimits.SingleLine,
                            enabled = !busy, contentPadding = CompactFieldPadding
                        )
                    }
                    EntryField.AMOUNT -> {
                        AmountField(amount, stringResource(R.string.entry_amount),
                            if (showDescription) Modifier else Modifier.focusRequester(descriptionFocus), enabled = !busy)
                    }
                    EntryField.VENDOR -> {
                        Choice("거래처", listOf(null) + vendorRows.map { it.id }, vendorId,
                            { id -> vendorRows.firstOrNull { it.id == id }?.name ?: "미선택" }, compact = true) { vendorId = it }
                    }
                    EntryField.MEMO -> {
                        OutlinedTextField(state = memo, modifier = Modifier.fillMaxWidth().heightIn(min = CompactFieldHeight), enabled = !busy,
                            label = { Text(stringResource(R.string.entry_memo)) }, contentPadding = CompactFieldPadding)
                    }
                    EntryField.RECEIPT -> {
                        ReceiptAttachment(
                            attachment, enabled = !busy && !importing, loading = { importing = it },
                            showSaveNotice = type == TransactionType.PURCHASE
                        ) { attachment = it }
                    }
                }
            }
        }
        // 하단 버튼의 간격과 내부 여백을 조정한다. 문구는 strings.xml에 있다.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(
                enabled = canSave, onClick = { submit(false) }, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
            ) { Text(stringResource(R.string.entry_save)) }
            if (entry == null) OutlinedButton(
                enabled = canSave, onClick = { submit(true) }, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
            ) { Text(stringResource(R.string.entry_save_and_continue)) }
            TextButton(
                onClick = { requestExit() }, enabled = !busy && !importing && outcome == null, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
            ) { Text(stringResource(R.string.entry_cancel)) }
            if (entry != null) TextButton(
                onClick = { deleting = true }, enabled = !busy && !importing && outcome == null, modifier = Modifier.weight(1f)
            ) { Text("삭제") }
        }
    }
    management?.let { section ->
        ManagementDialog(model, categories, methods, vendors, busy, section, type) { management = null }
    }
    pendingExit?.let { destination ->
        AlertDialog(
            onDismissRequest = { pendingExit = null },
            title = { Text(stringResource(R.string.entry_discard_title)) },
            confirmButton = { TextButton(onClick = {
                pendingExit = null
                if (destination == 1) openBatch?.invoke() else cancel()
            }) { Text(stringResource(R.string.entry_discard)) } },
            dismissButton = { TextButton(onClick = { pendingExit = null }) { Text(stringResource(R.string.entry_stay)) } }
        )
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("거래를 삭제하시겠습니까?") },
        confirmButton = { TextButton(onClick = { deleting = false; delete() }) { Text("삭제") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("취소") } }
    )
}


@Composable
private fun EntryHeaderButton(
    label: String, value: String, modifier: Modifier, enabled: Boolean, open: () -> Unit
) {
    OutlinedButton(
        onClick = open, modifier = modifier, enabled = enabled,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EntryHeaderChoice(
    label: String, values: List<Long?>, selected: Long?, title: (Long?) -> String?,
    manageLabel: Int, modifier: Modifier, enabled: Boolean, onManage: () -> Unit, select: (Long?) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val noSelection = stringResource(R.string.entry_no_selection)
    Box(modifier) {
        EntryHeaderButton(label, title(selected) ?: noSelection, Modifier.fillMaxWidth(), enabled) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            values.forEach { value ->
                DropdownMenuItem(text = { Text(title(value) ?: noSelection) }, onClick = { select(value); open = false })
            }
            // 선택 목록 끝에 관리 기능을 두고, 기존 관리 대화상자를 그대로 연다.
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(manageLabel)) },
                onClick = { open = false; onManage() }
            )
        }
    }
}
