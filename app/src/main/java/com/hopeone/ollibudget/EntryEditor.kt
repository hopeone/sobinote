package com.hopeone.ollibudget

import com.hopeone.ollibudget.ui.theme.registrationFieldBackground
import androidx.activity.compose.BackHandler
import com.hopeone.ollibudget.ui.theme.BudgetGold
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
private val CompactFieldHeight = 48.dp
private val CompactFieldPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
private val EntrySpacing = 4.dp
// 신규 등록 입력 영역의 공통 모서리 크기다.
internal val RegistrationFieldShape = RoundedCornerShape(10.dp)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryTextField(
    state: TextFieldState, label: String, modifier: Modifier, enabled: Boolean,
    numeric: Boolean = false, multiline: Boolean = false, shaded: Boolean = false
) {
    // 신규 등록 메모는 금액·선택 행과 같은 테마 음영을 쓴다.
    val background = if (shaded) MaterialTheme.colorScheme.registrationFieldBackground else Color.Transparent
    val shape = if (shaded) Modifier.clip(RegistrationFieldShape) else Modifier
    TextField(
        state = state, modifier = modifier.fillMaxWidth().heightIn(min = CompactFieldHeight).then(shape), enabled = enabled,
        label = { Text(label) },
        labelPosition = TextFieldLabelPosition.Attached(alwaysMinimize = shaded),
        lineLimits = if (multiline) TextFieldLineLimits.MultiLine() else TextFieldLineLimits.SingleLine,
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        inputTransformation = if (numeric) amountInput else null,
        outputTransformation = if (numeric) amountOutput else null,
        contentPadding = CompactFieldPadding,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = background, unfocusedContainerColor = background,
            disabledContainerColor = background, errorContainerColor = background,
            unfocusedIndicatorColor = if (shaded) Color.Transparent else MaterialTheme.colorScheme.onSurfaceVariant
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegistrationAmount(state: TextFieldState, modifier: Modifier, enabled: Boolean) {
    // 금액 카드의 모서리, 높이, 숫자 크기를 여기서 조정한다. 콤마는 기존 표시 변환을 사용한다.
    val palette = MaterialTheme.colorScheme
    Surface(shape = RegistrationFieldShape, color = palette.registrationFieldBackground) {
        TextField(
            state = state, modifier = modifier.fillMaxWidth().heightIn(min = 88.dp), enabled = enabled,
            label = { Text(stringResource(R.string.entry_amount)) },
            labelPosition = TextFieldLabelPosition.Attached(alwaysMinimize = true),
            placeholder = {
                Text("0", Modifier.fillMaxWidth(), textAlign = TextAlign.End)
            },
            suffix = { Text(stringResource(R.string.entry_won_unit)) },
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                textAlign = TextAlign.End, fontWeight = FontWeight.SemiBold
            ),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            inputTransformation = amountInput, outputTransformation = amountOutput,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent
            )
        )
    }
}

@Composable
internal fun EntryEditor(
    entry: BudgetEntry?, type: TransactionType, defaults: Map<TransactionType, Long?>?,
    categories: List<Category>, methods: List<PaymentMethod>, vendors: List<Vendor>,
    model: BudgetViewModel, busy: Boolean, outcome: EditorSaveResult?,
    save: (BudgetEntry, Boolean) -> Unit, delete: () -> Unit, close: () -> Unit, cancel: () -> Unit, title: String, openBatch: (() -> Unit)?,
    selectType: ((TransactionType) -> Unit)? = null
) {
    val form = entryForm(type)
    val registering = entry == null
    // 등록은 금액 카드부터 보여 주고, 유형별 나머지 항목의 순서는 유지한다.
    val fields = if (registering) listOf(EntryField.AMOUNT) + (form.registration - EntryField.AMOUNT) else form.editing
    val advanceIncomeFields = entry == null && type == TransactionType.SALES
    var pickerField by rememberSaveable { mutableStateOf<EntryPickerField?>(null) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var focusAfterPayment by rememberSaveable { mutableStateOf(false) }
    val showDescription = EntryField.DESCRIPTION in fields
    var day by rememberSaveable { mutableLongStateOf(entry?.day ?: LocalDate.now().toEpochDay()) }
    val description = rememberTextFieldState(entry?.description.orEmpty())
    val amount = rememberTextFieldState(entry?.amount?.toString().orEmpty())
    val memo = rememberTextFieldState(entry?.memo.orEmpty())
    var categoryId by rememberSaveable { mutableStateOf(entry?.categoryId) }
    // 신규 초안은 이전 거래수단을 불러오지 않고, 수정은 저장된 선택을 유지한다.
    var paymentId by rememberSaveable { mutableStateOf(entry?.paymentMethodId) }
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

    BackHandler { if (pickerField != null) pickerField = null else requestExit() }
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
    LaunchedEffect(focusAfterPayment, pickerField, busy) {
        if (focusAfterPayment && pickerField == null && !busy) {
            // 하단 패널이 사라진 뒤 금액 입력창에 포커스를 준다.
            withFrameNanos { }
            descriptionFocus.requestFocus()
            keyboard?.show()
            focusAfterPayment = false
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
    val actionsEnabled = !busy && !importing && outcome == null
    val closePickerOnFocus = Modifier.onFocusChanged { if (it.isFocused) pickerField = null }

    fun openPicker(field: EntryPickerField) {
        focusManager.clearFocus()
        keyboard?.hide()
        pickerField = if (pickerField == field) null else field
    }

    // 키패드 여백은 전체 폼에 한 번만 적용한다. 입력 영역만 스크롤하고 하단 버튼은 키패드 위에 고정한다.
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        // 패널 높이는 화면에 맞춰 조절해 작은 화면에서도 폼을 스크롤할 수 있다.
        val panelHeight = (maxHeight * 0.45f).coerceAtMost(320.dp)
        val stackedActions = registering && maxHeight >= 460.dp && !imeVisible && pickerField == null
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(EntrySpacing)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(EntrySpacing)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BudgetIconButton(R.drawable.ic_budget_back, R.string.entry_back) { requestExit() }
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    if (registering && openBatch != null) OutlinedButton(
                        onClick = { requestExit(batch = true) }, enabled = actionsEnabled,
                        contentPadding = CompactButtonPadding
                    ) { Text(stringResource(R.string.entry_batch_title)) }
                }
                if (entry != null || selectType != null) {
                    // 등록 유형 버튼의 간격과 강조색은 이 행에서 조정한다.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TransactionType.entries.forEach { option ->
                            val accent = when (option) {
                                TransactionType.SALES -> IncomeBlue
                                TransactionType.PURCHASE -> ExpenseRed
                                TransactionType.DAILY_SALES -> BudgetGold
                            }
                            val selected = option == type
                            // 신규 등록의 선택된 유형은 캡슐형 배경으로 강조한다.
                            val fill = if (registering && selected) accent else Color.Transparent
                            val foreground = when {
                                registering && selected && option == TransactionType.DAILY_SALES -> Color(0xFF181818)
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
                                modifier = Modifier.weight(1f).semantics { this.selected = selected },
                                border = if (registering) null else BorderStroke(1.dp, if (selected) accent else MaterialTheme.colorScheme.outline),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = fill,
                                    contentColor = foreground,
                                    disabledContainerColor = fill,
                                    disabledContentColor = if (selected) foreground else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                contentPadding = CompactButtonPadding
                            ) { Text(option.label, maxLines = 1) }
                        }
                    }
                }
                // 각 유형의 필드 순서는 전용 폼 구성에서 결정한다.
                for (field in fields) key(field) {
                    when (field) {
                        EntryField.DATE -> DateField(day, trigger = { open, show ->
                            EntrySelectionRow(
                                stringResource(R.string.entry_date),
                                LocalDate.ofEpochDay(day).atTime(LocalTime.now()).format(
                                    if (registering) registrationDateFormatter else entryDateFormatter
                                ),
                                actionsEnabled, open, shaded = registering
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
                            actionsEnabled, pickerField == EntryPickerField.CATEGORY,
                            shaded = registering, picker = registering
                        ) { openPicker(EntryPickerField.CATEGORY) }
                        EntryField.PAYMENT -> EntrySelectionRow(
                            stringResource(R.string.entry_payment),
                            methodRows.firstOrNull { it.id == activePaymentId }?.name.orEmpty(),
                            actionsEnabled, pickerField == EntryPickerField.PAYMENT,
                            shaded = registering, picker = registering
                        ) { openPicker(EntryPickerField.PAYMENT) }
                        EntryField.DESCRIPTION -> {
                            EntryTextField(
                                description, stringResource(R.string.entry_description),
                                closePickerOnFocus.focusRequester(descriptionFocus), enabled = !busy
                            )
                        }
                        EntryField.AMOUNT -> {
                            val focus = if (showDescription) Modifier else Modifier.focusRequester(descriptionFocus)
                            if (registering) RegistrationAmount(amount, closePickerOnFocus.then(focus), enabled = !busy)
                            else EntryTextField(
                                amount, stringResource(R.string.entry_amount),
                                closePickerOnFocus.then(focus), enabled = !busy, numeric = true
                            )
                        }
                        EntryField.VENDOR -> EntrySelectionRow(
                            stringResource(R.string.entry_vendor),
                            vendorRows.firstOrNull { it.id == vendorId }?.name.orEmpty(),
                            actionsEnabled, pickerField == EntryPickerField.VENDOR,
                            shaded = registering, picker = registering
                        ) { openPicker(EntryPickerField.VENDOR) }
                        EntryField.MEMO -> EntryTextField(
                            memo, stringResource(R.string.entry_memo),
                            closePickerOnFocus, enabled = !busy, multiline = true,
                            shaded = registering
                        )
                        EntryField.RECEIPT -> {
                            ReceiptAttachment(
                                attachment, enabled = !busy && !importing, loading = { importing = it },
                                showSaveNotice = type == TransactionType.PURCHASE, equalWidthActions = registering
                            ) { attachment = it }
                        }
                    }
                }
            }
            // 등록은 저장을 넓게, 계속하기는 오른쪽에, 취소는 다음 줄에 배치한다.
            // 화면이 낮아지면 버튼을 한 줄로 접어 키패드·선택 패널 위의 입력 공간을 남긴다.
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(
                        enabled = canSave, onClick = { submit(false) },
                        modifier = Modifier.weight(if (stackedActions) 2f else 1f),
                        shape = if (registering) RoundedCornerShape(10.dp) else ButtonDefaults.shape,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                    ) { Text(stringResource(R.string.entry_save)) }
                    if (registering) TextButton(
                        enabled = canSave, onClick = { submit(true) }, modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                    ) { Text(stringResource(R.string.entry_save_and_continue)) }
                    if (!stackedActions) TextButton(
                        onClick = { requestExit() }, enabled = actionsEnabled, modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                    ) { Text(stringResource(R.string.entry_cancel)) }
                    if (!registering) TextButton(
                        onClick = { deleting = true }, enabled = actionsEnabled, modifier = Modifier.weight(1f)
                    ) { Text("삭제") }
                }
                if (stackedActions) TextButton(
                    onClick = { requestExit() }, enabled = actionsEnabled, modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.entry_cancel)) }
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
                            categoryId = id
                            if (advanceIncomeFields) pickerField = EntryPickerField.PAYMENT
                        }
                        EntryPickerField.PAYMENT -> {
                            paymentId = id
                            focusAfterPayment = advanceIncomeFields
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

