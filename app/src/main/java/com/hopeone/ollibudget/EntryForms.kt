package com.hopeone.ollibudget

import com.hopeone.ollibudget.data.TransactionType

internal enum class EntryField {
    DATE, CATEGORY, PAYMENT, DESCRIPTION, AMOUNT, VENDOR, MEMO, RECEIPT
}

internal data class EntryForm(
    val registration: List<EntryField>,
    val editing: List<EntryField>,
    val requiresDescription: Boolean
)

// 수입의 입력 순서와 필수 조건을 여기서 조정한다. 지출 및 매출 구성과 독립적으로 적용된다.
private val incomeRegistration = listOf(
    EntryField.DATE, EntryField.CATEGORY, EntryField.PAYMENT, EntryField.AMOUNT,
    EntryField.VENDOR, EntryField.MEMO, EntryField.RECEIPT
)
private val incomeEditing = listOf(
    EntryField.DATE, EntryField.CATEGORY, EntryField.PAYMENT, EntryField.DESCRIPTION,
    EntryField.AMOUNT, EntryField.VENDOR, EntryField.MEMO, EntryField.RECEIPT
)
private val incomeForm = EntryForm(incomeRegistration, incomeEditing, requiresDescription = false)

private val expenseFields = listOf(
    EntryField.DATE, EntryField.CATEGORY, EntryField.PAYMENT, EntryField.DESCRIPTION,
    EntryField.AMOUNT, EntryField.VENDOR, EntryField.MEMO, EntryField.RECEIPT
)
private val expenseForm = EntryForm(expenseFields, expenseFields, requiresDescription = true)

private val salesRegistration = listOf(
    EntryField.DATE, EntryField.CATEGORY, EntryField.AMOUNT, EntryField.MEMO
)
private val salesEditing = listOf(
    EntryField.DATE, EntryField.CATEGORY, EntryField.PAYMENT, EntryField.DESCRIPTION,
    EntryField.AMOUNT, EntryField.VENDOR, EntryField.MEMO, EntryField.RECEIPT
)
private val salesForm = EntryForm(salesRegistration, salesEditing, requiresDescription = false)

internal fun entryForm(type: TransactionType): EntryForm = when (type) {
    TransactionType.SALES -> incomeForm
    TransactionType.PURCHASE -> expenseForm
    TransactionType.DAILY_SALES -> salesForm
}
