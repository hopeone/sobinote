package com.hopeone.ollibudget

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hopeone.ollibudget.data.*
import java.math.BigInteger
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal data class MonthTotals(
    val income: BigInteger = BigInteger.ZERO,
    val expense: BigInteger = BigInteger.ZERO,
    val sales: BigInteger = BigInteger.ZERO
) {
    // 당일 매출은 별도 통계에 사용하고 정산 입금과 중복 합산하지 않는다.
    val balance: BigInteger get() = income - expense
}

internal enum class HomeSummary(val label: String, val newType: TransactionType?) {
    INCOME("수입", TransactionType.SALES),
    EXPENSE("지출", TransactionType.PURCHASE),
    BALANCE("합계", null),
    SALES("매출", TransactionType.DAILY_SALES);

    fun includes(code: String): Boolean = when (this) {
        BALANCE -> code == TransactionType.SALES.code || code == TransactionType.PURCHASE.code
        else -> code == newType?.code
    }

    fun amount(totals: MonthTotals): BigInteger = when (this) {
        INCOME -> totals.income
        EXPENSE -> totals.expense
        BALANCE -> totals.balance
        SALES -> totals.sales
    }
}

internal fun defaultPaymentMethod(type: TransactionType, last: List<LastPaymentMethod>, methods: List<PaymentMethod>): Long? =
    last.firstOrNull { it.type == type.code }?.methodId?.takeIf { id ->
        methods.any { it.id == id && it.type == type.code && it.active }
    }

internal fun monthTotals(entries: List<BudgetEntry>, month: YearMonth): MonthTotals {
    val start = month.atDay(1).toEpochDay()
    val end = month.plusMonths(1).atDay(1).toEpochDay()
    var income = BigInteger.ZERO
    var expense = BigInteger.ZERO
    var sales = BigInteger.ZERO
    for (entry in entries) {
        if (entry.day !in start until end) continue
        when (entry.type) {
            TransactionType.SALES.code -> income += entry.amount.toBigInteger()
            TransactionType.PURCHASE.code -> expense += entry.amount.toBigInteger()
            TransactionType.DAILY_SALES.code -> sales += entry.amount.toBigInteger()
        }
    }
    return MonthTotals(income, expense, sales)
}

internal data class EditorSaveResult(val session: String, val keepOpen: Boolean)

class BudgetViewModel internal constructor(
    application: Application,
    private val database: BudgetDatabase
) : AndroidViewModel(application) {
    // 일반 앱은 기존 파일 DB를 열고 별도 실행 환경에서는 전달한 DB만 사용한다.
    constructor(application: Application) : this(application, BudgetDatabase.get(application))
    private val preferences = application.getSharedPreferences("budget_settings", 0)
    private val mutableDarkTheme = MutableStateFlow(preferences.getBoolean("dark_theme", false))
    val darkTheme = mutableDarkTheme.asStateFlow()

    fun setDarkTheme(dark: Boolean) {
        preferences.edit().putBoolean("dark_theme", dark).apply()
        mutableDarkTheme.value = dark
    }


    private val dao = database.budgetDao()
    val entries = dao.entries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val mutableError = MutableStateFlow<String?>(null)
    val error = mutableError.asStateFlow()
    private val mutableBusy = MutableStateFlow(false)
    val busy = mutableBusy.asStateFlow()

    val categories = dao.categories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val paymentMethods = dao.paymentMethods().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val vendors = dao.vendors().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val paymentDefaults = combine(dao.lastPaymentMethods(), dao.paymentMethods()) { last, methods ->
        TransactionType.entries.associateWith { defaultPaymentMethod(it, last, methods) }
    }.map<Map<TransactionType, Long?>, Map<TransactionType, Long?>?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val mutableEditorResult = MutableStateFlow<EditorSaveResult?>(null)
    internal val editorResult = mutableEditorResult.asStateFlow()

    internal fun acknowledgeSave(result: EditorSaveResult) {
        if (mutableEditorResult.value == result) mutableEditorResult.value = null
    }

    init { write({}) { database.removeLegacySamples(); dao.seedDefaults() } }

    fun saveCategories(rows: List<Category>, done: () -> Unit = {}) = write(done) { dao.saveCategories(rows) }
    fun savePaymentMethods(rows: List<PaymentMethod>, done: () -> Unit = {}) = write(done) { dao.savePaymentMethods(rows) }
    fun saveVendor(row: Vendor, done: () -> Unit = {}) = write(done) { dao.saveVendor(row) }
    fun saveBatch(rows: List<BudgetEntry>, done: () -> Unit) = write(done) { dao.createEntries(rows, System.currentTimeMillis()) }

    // 구성 변경 중에도 백업과 복원이 중복 실행되지 않도록 화면보다 오래 유지한다.
    private val running = MutableStateFlow(false)
    val backupRunning = running.asStateFlow()
    private val backupResult = MutableStateFlow<String?>(null)
    val backupMessage = backupResult.asStateFlow()
    fun clearBackupMessage() { backupResult.value = null }

    internal fun runBackup(task: suspend () -> String) {
        if (mutableBusy.value || !running.compareAndSet(false, true)) return
        mutableBusy.value = true
        viewModelScope.launch {
            try { backupResult.value = task() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { backupResult.value = backupFailure(e) }
            finally {
                mutableBusy.value = false
                running.value = false
            }
        }
    }

    fun clearError() { mutableError.value = null }

    internal fun save(entry: BudgetEntry, session: String, keepOpen: Boolean) {
        if (mutableEditorResult.value != null) return
        write({ mutableEditorResult.value = EditorSaveResult(session, keepOpen) }) {
            if (entry.id == 0L) dao.createEntries(listOf(entry), System.currentTimeMillis())
            else dao.updateAndRemember(entry)
        }
    }
    fun delete(entry: BudgetEntry, done: () -> Unit) = write(done) { dao.deleteEntry(entry) }

    private fun write(done: () -> Unit, action: suspend () -> Unit) {
        if (mutableBusy.value) return
        mutableBusy.value = true
        viewModelScope.launch {
            try {
                action()
                done()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableError.value = "저장 작업을 완료하지 못했습니다. 다시 시도해 주세요."
            } finally {
                mutableBusy.value = false
            }
        }
    }
}
