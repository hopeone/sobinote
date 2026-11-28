package com.hopeone.ollibudget

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.unit.dp
import com.hopeone.ollibudget.data.*
import java.time.LocalDate

@Composable
internal fun BatchEditor(
    categories: List<Category>,
    methods: List<PaymentMethod>,
    initialType: TransactionType,
    defaults: Map<TransactionType, Long?>,
    busy: Boolean,
    save: (List<BudgetEntry>) -> Unit,
    close: () -> Unit
) {
    var type by rememberSaveable {
        mutableStateOf(if (initialType == TransactionType.DAILY_SALES) initialType else TransactionType.SALES)
    }
    var day by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var methodId by rememberSaveable { mutableStateOf(defaults[type]) }
    val amountStates = rememberSaveableStateHolder()
    val rows = categories.filter { it.active && it.type == type.code }
    val paymentOptions = methods.filter { it.active && it.type == type.code }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice("거래 유형", listOf(TransactionType.SALES, TransactionType.DAILY_SALES), type, { it.label }) {
            type = it
            methodId = defaults[it]
        }
        DateField(day) { day = it }
        Choice("거래수단", listOf(null) + paymentOptions.map { it.id }, methodId,
            { id -> paymentOptions.firstOrNull { it.id == id }?.name ?: "미선택" }) { methodId = it }
        if (rows.isEmpty()) Text("설정에서 이 유형의 카테고리를 추가해 주세요.")
        amountStates.SaveableStateProvider(type.code) {
            val fields = rows.map { category -> key(category.id) { rememberTextFieldState() } }
            val entries = rows.zip(fields).mapNotNull { (category, field) ->
                field.text.toString().toLongOrNull()?.takeIf { it > 0L }?.let { amount ->
                    BudgetEntry(type = type.code, day = day, description = category.name, amount = amount,
                        categoryId = category.id, paymentMethodId = methodId)
                }
            }
            rows.zip(fields).forEach { (category, state) -> AmountField(state, "${category.name} 금액") }
            Row {
                Button(onClick = { save(entries) }, enabled = !busy && entries.isNotEmpty()) { Text("일괄 저장") }
                TextButton(onClick = close, enabled = !busy) { Text("취소") }
            }
        }
    }
}
