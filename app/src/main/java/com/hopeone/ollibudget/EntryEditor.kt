package com.hopeone.ollibudget

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import com.hopeone.ollibudget.ui.theme.AppColors
import androidx.compose.ui.graphics.SolidColor
import androidx.activity.compose.BackHandler

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hopeone.ollibudget.data.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// 입력창·버튼 내부 여백과 항목 사이 간격을 조정한다. 글자 크기와 색상은 기존 테마를 사용한다.
internal val CompactButtonPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
internal val CompactFieldHeight = 48.dp
private val CompactFieldPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
// 등록·수정의 선택 행과 직접 입력 행에 같은 항목명 너비를 적용한다.
internal val EntryLabelWidth = 84.dp
private val registrationDateFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd (E) HH:mm", Locale.KOREAN)
private val entryDateFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd(E) a h:mm", Locale.KOREAN)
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

// 장식 영역까지 입력창에 포함해 항목명과 빈 공간을 눌러도 입력할 수 있다.
@Composable
private fun EntryTextField(
    state: TextFieldState, label: String, modifier: Modifier, enabled: Boolean,
    numeric: Boolean = false, multiline: Boolean = false, nextFocus: FocusRequester? = null
) {
    val palette = MaterialTheme.colorScheme
    // 금액만 한 단계 크게 표시하고 같은 자릿수의 숫자 폭을 일정하게 유지한다.
    val valueStyle = if (numeric) MaterialTheme.typography.headlineMedium.copy(
        fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"
    ) else MaterialTheme.typography.bodyLarge
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        state = state, modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        enabled = enabled,
        textStyle = valueStyle.copy(
            textAlign = TextAlign.End, color = if (enabled) palette.onSurface else palette.onSurfaceVariant
        ),
        cursorBrush = SolidColor(palette.primary),
        lineLimits = if (multiline) TextFieldLineLimits.MultiLine() else TextFieldLineLimits.SingleLine,
        keyboardOptions = when {
            numeric -> KeyboardOptions(keyboardType = KeyboardType.Number)
            nextFocus != null -> KeyboardOptions(imeAction = ImeAction.Next)
            else -> KeyboardOptions.Default
        },
        onKeyboardAction = nextFocus?.let { target ->
            KeyboardActionHandler { target.requestFocus() }
        },
        inputTransformation = if (numeric) amountInput else null,
        outputTransformation = if (numeric) amountOutput else null,
        decorator = { input ->
            Row(Modifier.fillMaxWidth().heightIn(min = CompactFieldHeight).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.width(EntryLabelWidth), style = MaterialTheme.typography.bodyMedium,
                    color = if (focused) palette.primary else palette.onSurfaceVariant)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (numeric && state.text.isEmpty() && !focused) Text("0", style = valueStyle, color = palette.onSurfaceVariant)
                    Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { input() }
                }
                if (numeric) Text(stringResource(R.string.entry_won_unit), Modifier.padding(start = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = palette.onSurfaceVariant)
            }
        }
    )
    EntryDivider(focused)
}

@Composable
internal fun EntryEditor(
    entry: BudgetEntry?, type: TransactionType, defaults: Map<TransactionType, Long?>?,
    categories: List<Category>, methods: List<PaymentMethod>, vendors: List<Vendor>,
    model: BudgetViewModel, busy: Boolean, outcome: EditorSaveResult?,
    save: (BudgetEntry, Boolean) -> Unit, delete: () -> Unit, close: () -> Unit, cancel: () -> Unit, title: String, openBatch: (() -> Unit)?,
    selectType: ((TransactionType) -> Unit)? = null,
    initialDay: Long? = null,
    cashOnly: Boolean = false
) {
    val form = entryForm(type)
    val registering = entry == null
    // 날짜부터 메모까지 유형별로 제공하는 항목만 원래 양식 순서대로 표시한다.
    val fields = if (registering) form.registration else form.editing
    val formScroll = rememberScrollState()
    val amountFocus = remember { FocusRequester() }
    var pickerField by rememberSaveable { mutableStateOf<EntryPickerField?>(null) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var focusAfterPayment by rememberSaveable { mutableStateOf(false) }
    var day by rememberSaveable { mutableLongStateOf(entry?.day ?: initialDay ?: LocalDate.now().toEpochDay()) }
    val description = rememberTextFieldState(entry?.description.orEmpty())
    val amount = rememberTextFieldState(entry?.amount?.toString().orEmpty())
    val memo = rememberTextFieldState(entry?.memo.orEmpty())
    val preset = remember(entry, type, categories, methods) {
        if (registering) entryDefaults(type, categories, methods) else null
    }
    // 목록이 늦게 도착해도 기본값을 표시하되 직접 선택한 ‘미선택’은 덮어쓰지 않는다.
    var categoryChosen by rememberSaveable { mutableStateOf(false) }
    var paymentChosen by rememberSaveable { mutableStateOf(false) }
    var categoryId by rememberSaveable { mutableStateOf(entry?.categoryId) }
    // 기존 거래의 빈 거래수단도 그대로 보존한다.
    var paymentId by rememberSaveable { mutableStateOf(if (registering && preset == null) defaults?.get(type) else entry?.paymentMethodId) }
    var vendorId by rememberSaveable { mutableStateOf(entry?.vendorId) }
    val categoryRows = categories.filter { it.type == type.code && (it.active || it.id == entry?.categoryId) }
    val methodRows = methods.filter { it.type == type.code && (it.active || it.id == entry?.paymentMethodId) }
    val vendorRows = vendors.filter { it.active || it.id == vendorId }
    var attachment by rememberSaveable { mutableStateOf(entry?.receiptName) }
    var importing by remember { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var management by rememberSaveable { mutableStateOf<Int?>(null) }
    val descriptionFocus = remember { FocusRequester() }
    fun draft() = arrayListOf(day.toString(), categoryId?.toString(), paymentId?.toString(), vendorId?.toString(),
        description.text.toString(), amount.text.toString(), memo.text.toString(), attachment,
        categoryChosen.toString(), paymentChosen.toString())
    var baseline by rememberSaveable { mutableStateOf(draft()) }
    var pendingExit by rememberSaveable { mutableStateOf<Int?>(null) }

    fun requestExit(batch: Boolean = false) {
        if (busy || importing || outcome != null) return
        if (draft() != baseline) pendingExit = if (batch) 1 else 0
        else if (batch) openBatch?.invoke() else cancel()
    }

    BackHandler { if (pickerField != null) pickerField = null else requestExit() }
    LaunchedEffect(outcome) {
        if (outcome == null) return@LaunchedEffect
        if (outcome.keepOpen) {
            description.edit { replace(0, length, "") }
            amount.edit { replace(0, length, "") }
            memo.edit { replace(0, length, "") }
            attachment = null
            categoryId = null
            categoryChosen = false
            if (preset != null) paymentId = null
            paymentChosen = false
            vendorId = null
            focusAfterPayment = false
            focusManager.clearFocus()
            keyboard?.hide()
            pickerField = EntryPickerField.CATEGORY
            baseline = draft()
            model.acknowledgeSave(outcome)
            formScroll.scrollTo(0)
        } else {
            model.acknowledgeSave(outcome)
            close()
        }
    }
    LaunchedEffect(focusAfterPayment, pickerField, busy) {
        if (focusAfterPayment && pickerField == null && !busy) {
            // 선택 패널이 닫혀 입력란이 배치된 뒤 포커스를 옮긴다.
            withFrameNanos { }
            descriptionFocus.requestFocus()
            keyboard?.show()
            focusAfterPayment = false
        }
    }
    val value = amount.text.toString().toLongOrNull()
    val activeCategoryId = if (preset != null && (!categoryChosen ||
        categoryId != null && categoryRows.none { it.id == categoryId })) preset.categoryId
    else categoryId?.takeIf { id -> categoryRows.any { it.id == id } }
    val activePaymentId = if (preset != null && (!paymentChosen ||
        paymentId != null && methodRows.none { it.id == paymentId })) preset.paymentId
    else paymentId?.takeIf { id -> methodRows.any { it.id == id } }
    val canSave = defaults != null && !busy && outcome == null && !importing && (!form.requiresDescription || description.text.isNotBlank()) && value != null && value > 0
    fun submit(keepOpen: Boolean) {
        save(BudgetEntry(
            id = entry?.id ?: 0, type = type.code, day = day, description = description.text.toString().trim(),
            amount = checkNotNull(value), categoryId = activeCategoryId, paymentMethodId = activePaymentId,
            vendorId = vendorId, memo = memo.text.toString().trim(), receiptName = attachment, savedAt = entry?.savedAt
        ), keepOpen)
    }
    val actionsEnabled = !busy && !importing && outcome == null
    val closePickerOnFocus = Modifier.onFocusChanged { if (it.isFocused) pickerField = null }

    fun openPicker(field: EntryPickerField) {
        focusManager.clearFocus()
        keyboard?.hide()
        pickerField = if (pickerField == field) null else field
    }

    // 키패드 여백은 전체 폼에 한 번만 적용한다. 입력 영역만 스크롤하고 하단 버튼은 키패드 위에 고정한다.
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        // 패널 높이는 화면에 맞춰 조절해 작은 화면에서도 폼을 스크롤할 수 있다.
        val panelHeight = (maxHeight * 0.45f).coerceAtMost(320.dp)
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(formScroll).padding(horizontal = 16.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BudgetIconButton(R.drawable.ic_budget_back, R.string.entry_back) { requestExit() }
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall,
                        color = when (type) {
                            TransactionType.SALES -> homeAmountColor(false)
                            TransactionType.PURCHASE -> homeAmountColor(true)
                            TransactionType.DAILY_SALES -> MaterialTheme.colorScheme.primary
                        })
                    if (registering && openBatch != null) OutlinedButton(
                        onClick = { requestExit(batch = true) }, enabled = actionsEnabled,
                        contentPadding = CompactButtonPadding
                    ) { Text(stringResource(R.string.entry_batch_title)) }
                }
                if (entry != null || selectType != null) {
                    // 등록 유형 버튼의 간격과 강조색은 이 행에서 조정한다.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val options = if (cashOnly && registering) listOf(TransactionType.SALES, TransactionType.PURCHASE)
                            else TransactionType.entries
                        options.forEach { option ->
                            val accent = when (option) {
                                TransactionType.SALES -> homeAmountColor(false)
                                TransactionType.PURCHASE -> homeAmountColor(true)
                                TransactionType.DAILY_SALES -> MaterialTheme.colorScheme.primary
                            }
                            val selected = option == type
                            // 선택 배경은 흰 글씨와 대비되도록 어두운 테마에서도 같은 색을 사용한다.
                            val fill = if (!registering || !selected) Color.Transparent else when (option) {
                                TransactionType.SALES -> AppColors.Income
                                TransactionType.PURCHASE -> AppColors.Expense
                                else -> accent
                            }
                            val foreground = when {
                                registering && selected && option == TransactionType.DAILY_SALES -> MaterialTheme.colorScheme.onPrimary
                                registering && selected -> Color.White
                                selected -> accent
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            OutlinedButton(
                                onClick = {
                                    if (!selected) {
                                        focusManager.clearFocus()
                                        keyboard?.hide()
                                        selectType?.invoke(option)
                                    }
                                },
                                enabled = actionsEnabled && selectType != null,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp).semantics { this.selected = selected },
                                border = if (registering) null else BorderStroke(1.dp, if (selected) accent else MaterialTheme.colorScheme.outline),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = fill,
                                    contentColor = foreground,
                                    disabledContainerColor = fill,
                                    disabledContentColor = if (selected) foreground else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                contentPadding = CompactButtonPadding
                            ) {
                                if (registering && selected) Text("✓ ")
                                Text(if (cashOnly && registering) stringResource(R.string.entry_register_title, option.label)
                                    else option.label, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                // 각 유형의 필드 순서는 전용 폼 구성에서 결정한다.
                for (field in fields) key(field) {
                    // 수입·지출 신규 등록에서만 두 선택 항목을 같은 높이로 묶는다.
                    val paired = registering && type != TransactionType.DAILY_SALES
                    if (paired && field == EntryField.PAYMENT) {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (picker in listOf(EntryPickerField.PAYMENT, EntryPickerField.CATEGORY)) {
                                val payment = picker == EntryPickerField.PAYMENT
                                val value = if (payment) methodRows.firstOrNull { it.id == activePaymentId }?.name
                                    else categoryRows.firstOrNull { it.id == activeCategoryId }?.name
                                Surface(onClick = { openPicker(picker) }, enabled = actionsEnabled,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, if (pickerField == picker) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant)) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text(stringResource(if (payment) R.string.entry_payment else R.string.entry_category),
                                            style = MaterialTheme.typography.labelMedium)
                                        Row {
                                            Text(value ?: "미선택", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                            Text("▾")
                                        }
                                    }
                                }
                            }
                        }
                    } else if (!paired || field != EntryField.CATEGORY) when (field) {
                        EntryField.DATE -> DateField(day, trigger = { open, show ->
                            EntrySelectionRow(
                                stringResource(R.string.entry_date),
                                LocalDate.ofEpochDay(day).atTime(LocalTime.now()).format(
                                    if (registering) registrationDateFormatter else entryDateFormatter
                                ),
                                actionsEnabled, open
                            ) {
                                pickerField = null
                                focusManager.clearFocus()
                                keyboard?.hide()
                                show()
                            }
                        }) { day = it }
                        EntryField.CATEGORY -> EntrySelectionRow(
                            stringResource(R.string.entry_category),
                            categoryRows.firstOrNull { it.id == activeCategoryId }?.name.orEmpty(),
                            actionsEnabled, pickerField == EntryPickerField.CATEGORY, picker = true
                        ) { openPicker(EntryPickerField.CATEGORY) }
                        EntryField.PAYMENT -> EntrySelectionRow(
                            stringResource(R.string.entry_payment),
                            methodRows.firstOrNull { it.id == activePaymentId }?.name.orEmpty(),
                            actionsEnabled, pickerField == EntryPickerField.PAYMENT, picker = true
                        ) { openPicker(EntryPickerField.PAYMENT) }
                        EntryField.DESCRIPTION -> {
                            EntryTextField(
                                description, stringResource(R.string.entry_description),
                                closePickerOnFocus.focusRequester(descriptionFocus), enabled = !busy,
                                nextFocus = if (registering) amountFocus else null
                            )
                        }
                        EntryField.AMOUNT -> {
                            EntryTextField(
                                amount, stringResource(R.string.entry_amount),
                                closePickerOnFocus.focusRequester(amountFocus), enabled = !busy, numeric = true
                            )
                        }
                        EntryField.VENDOR -> EntrySelectionRow(
                            stringResource(R.string.entry_vendor),
                            vendorRows.firstOrNull { it.id == vendorId }?.name.orEmpty(),
                            actionsEnabled, pickerField == EntryPickerField.VENDOR, picker = true
                        ) { openPicker(EntryPickerField.VENDOR) }
                        EntryField.MEMO -> EntryTextField(
                            memo, stringResource(R.string.entry_memo),
                            closePickerOnFocus, enabled = !busy, multiline = true
                        )
                        EntryField.RECEIPT -> {
                            ReceiptAttachment(
                                attachment, enabled = !busy && !importing, loading = { importing = it },
                                showSaveNotice = type == TransactionType.PURCHASE
                            ) { attachment = it }
                        }
                    }
                }
            }
            // 키패드와 선택 패널 위에 한 줄로 고정한다. 수정에서는 기존 삭제 동작을 유지한다.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val action = Modifier.weight(1f).heightIn(min = CompactFieldHeight)
                val padding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                Button(enabled = canSave, onClick = { submit(false) }, modifier = action,
                    contentPadding = padding) { Text(stringResource(R.string.entry_save)) }
                if (registering) OutlinedButton(enabled = canSave, onClick = { submit(true) },
                    modifier = action, contentPadding = padding) { Text(stringResource(R.string.entry_save_and_continue), textAlign = TextAlign.Center) }
                TextButton(onClick = { requestExit() }, enabled = actionsEnabled, modifier = action,
                    contentPadding = padding) { Text(stringResource(R.string.entry_cancel)) }
                if (!registering) TextButton(onClick = { deleting = true }, enabled = actionsEnabled,
                    modifier = action, contentPadding = padding) { Text("삭제") }
            }
            // 관리 창을 닫으면 현재 입력값과 선택 패널을 그대로 다시 표시한다.
            if (management == null) pickerField?.let { field ->
                val (options, selected) = when (field) {
                    EntryPickerField.CATEGORY -> categoryRows.filter { it.active }.map { it.id to it.name } to activeCategoryId
                    EntryPickerField.PAYMENT -> methodRows.filter { it.active }.map { it.id to it.name } to activePaymentId
                    EntryPickerField.VENDOR -> vendorRows.filter { it.active }.map { it.id to it.name } to vendorId
                }
                EntrySelectionPanel(
                    field, options, selected, close = { pickerField = null },
                    manage = { management = field.managementSection },
                    modifier = Modifier.height(panelHeight)
                ) { id ->
                    pickerField = null
                    when (field) {
                        EntryPickerField.CATEGORY -> {
                            categoryChosen = preset != null
                            categoryId = id
                            if (registering && id != null) {
                                pickerField = EntryPickerField.PAYMENT
                            }
                        }
                        EntryPickerField.PAYMENT -> {
                            paymentChosen = preset != null
                            paymentId = id
                            focusAfterPayment = registering && id != null
                        }
                        EntryPickerField.VENDOR -> vendorId = id
                    }
                }
            }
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

