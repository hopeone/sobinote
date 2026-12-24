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

// 세 유형 모두 거래 내용에서 키보드의 다음을 누르면 금액으로 이동한다.
private val fields = listOf(
    EntryField.DATE, EntryField.CATEGORY, EntryField.PAYMENT, EntryField.DESCRIPTION,
    EntryField.AMOUNT, EntryField.VENDOR, EntryField.MEMO, EntryField.RECEIPT
)
private val incomeForm = EntryForm(fields, fields, requiresDescription = false)
private val expenseForm = EntryForm(fields, fields, requiresDescription = true)
// 매출 수정 시 기존 거래처와 영수증은 유지한다.
private val salesForm = EntryForm(fields - EntryField.VENDOR - EntryField.RECEIPT, fields, requiresDescription = false)

internal fun entryForm(type: TransactionType): EntryForm = when (type) {
    TransactionType.SALES -> incomeForm
    TransactionType.PURCHASE -> expenseForm
    TransactionType.DAILY_SALES -> salesForm
}
