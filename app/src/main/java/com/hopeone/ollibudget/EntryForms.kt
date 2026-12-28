package com.hopeone.ollibudget

import com.hopeone.ollibudget.data.Category
import com.hopeone.ollibudget.data.PaymentMethod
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
// 신규 수입·지출만 금액을 먼저 표시한다. 수정과 매출은 기존 순서를 유지한다.
private val cashFields = listOf(
    EntryField.DATE, EntryField.AMOUNT, EntryField.DESCRIPTION, EntryField.PAYMENT,
    EntryField.CATEGORY, EntryField.VENDOR, EntryField.MEMO, EntryField.RECEIPT
)
private val incomeForm = EntryForm(cashFields, fields, requiresDescription = false)
private val expenseForm = EntryForm(cashFields, fields, requiresDescription = true)
// 매출 수정 시 기존 거래처와 영수증은 유지한다.
private val salesForm = EntryForm(fields - EntryField.VENDOR - EntryField.RECEIPT, fields, requiresDescription = false)

internal fun entryForm(type: TransactionType): EntryForm = when (type) {
    TransactionType.SALES -> incomeForm
    TransactionType.PURCHASE -> expenseForm
    TransactionType.DAILY_SALES -> salesForm
}

// 개별 신규 등록과 ‘저장 후 계속’에만 적용한다. 매출은 기존 마지막 거래수단을 사용한다.
internal data class EntryDefaults(val categoryId: Long?, val paymentId: Long?)

internal fun entryDefaults(
    type: TransactionType, categories: List<Category>, methods: List<PaymentMethod>
): EntryDefaults? {
    val (category, method) = when (type) {
        TransactionType.SALES -> "카드사 정산" to "현금"
        TransactionType.PURCHASE -> "양념" to "카드"
        TransactionType.DAILY_SALES -> return null
    }
    // Room의 position, id 순서를 유지한다. 이름의 앞뒤와 중간 공백은 무시한다.
    fun String.compact() = filterNot { it.isWhitespace() }
    val activeCategories = categories.filter { it.active && it.type == type.code }
    val activeMethods = methods.filter { it.active && it.type == type.code }
    return EntryDefaults(
        (activeCategories.firstOrNull { it.name.compact() == category.compact() } ?: activeCategories.firstOrNull())?.id,
        (activeMethods.firstOrNull { it.name.compact() == method.compact() } ?: activeMethods.firstOrNull())?.id
    )
}
