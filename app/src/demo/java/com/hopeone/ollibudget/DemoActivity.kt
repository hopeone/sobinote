package com.hopeone.ollibudget

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import com.hopeone.ollibudget.data.*
import com.hopeone.ollibudget.ui.theme.OlliBudgetTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 촬영 세션 안에서만 DB를 유지한다. 화면 회전 시에는 기존 메모리 장부를 재사용한다. */
private class DemoStore(context: android.content.Context) : ViewModel() {
    val db = Room.inMemoryDatabaseBuilder(context, BudgetDatabase::class.java).build()
    override fun onCleared() = db.close()
}

class DemoActivity : ComponentActivity() {
    private val store by viewModels<DemoStore> {
        viewModelFactory { initializer { DemoStore(applicationContext) } }
    }
    private val model by viewModels<BudgetViewModel> {
        viewModelFactory { initializer { BudgetViewModel(application, store.db) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        check(packageName == "com.hopeone.ollibudget.demo")
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val zone = ZoneId.of("Asia/Seoul")
        val date = intent.getStringExtra("date")?.let { LocalDate.parse(it) } ?: LocalDate.now(zone)
        lifecycleScope.launch {
            val dao = store.db.budgetDao()
            if (dao.entries().first().isEmpty()) seed(dao, date, zone, intent.getBooleanExtra("cash", false))
            setContent { OlliBudgetTheme(darkTheme = false) { BudgetApp(model, allowSettings = false) } }
        }
    }
}

// 지출 분류는 기본 카테고리의 순서에 맞춘다. 금액은 전부 원 단위다.
private val expenses = listOf(
    "쪽파와 양파" to 38500L, "한우 불고기용" to 156000L, "달걀 두 판" to 16800L,
    "국간장과 들기름" to 47200L, "쌀 20kg" to 62700L, "전기 요금" to 184600L,
    "매장 임대료" to 850000L, "포장 용기" to 35400L, "환풍기 청소" to 95000L,
    "대파와 깻잎" to 21400L, "돼지 앞다리살" to 89300L, "달걀 세 판" to 24600L,
    "고춧가루" to 43000L, "두부와 콩나물" to 28600L, "수도 요금" to 54200L,
)

// 열 번의 3일 묶음마다 정산 2건, 지출 1~2건, 매출 1~2건을 배치한다.
private suspend fun seed(dao: BudgetDao, date: LocalDate, zone: ZoneId, cash: Boolean) {
    dao.seedDefaults()
    val categories = dao.categories().first()
    val methods = dao.paymentMethods().first()
    val rows = mutableListOf<BudgetEntry>()
    fun add(offset: Int, type: TransactionType, category: Int, method: Int, amount: Long, memo: String) {
        val day = date.minusDays(offset.toLong())
        val group = categories.single { it.type == type.code && it.position == category }
        val payment = methods.single { it.type == type.code && it.position == method }
        val hour = when (type) {
            TransactionType.SALES -> 9
            TransactionType.PURCHASE -> 11
            TransactionType.DAILY_SALES -> 20
        }
        rows += BudgetEntry(
            id = rows.size + 1L, type = type.code, day = day.toEpochDay(), description = memo,
            amount = amount, categoryId = group.id, paymentMethodId = payment.id,
            savedAt = day.atTime(hour, (17 * rows.size + 8) % 60).atZone(zone).toInstant().toEpochMilli()
        )
    }
    if (cash) {
        // UI 검증 전용 5일 장부. 첫날과 둘째 날의 정산 그룹을 독립적으로 확인한다.
        val income = listOf(0, 1, 2, 0, 1, 4, 2, 4, 0, 4)
        val offsets = listOf(0, 0, 0, 1, 1, 2, 2, 3, 4, 4)
        val purchases = listOf("식자재 구입", "양념 구입", "국물 그릇", "배달비", "수도 요금",
            "대파 한 단", "닭고기", "달걀", "고춧가루", "포장 용기")
        val groups = listOf(4, 3, 7, 8, 5, 0, 1, 2, 3, 7)
        income.forEachIndexed { i, category ->
            val title = categories.single { it.type == TransactionType.SALES.code && it.position == category }.name
            add(offsets[i], TransactionType.SALES, category, if (category == 4) 1 else 2,
                38120L + (i * 47123L % 170000), title)
            add(i / 2, TransactionType.PURCHASE, groups[i], i % 3, 8300L + (i * 12900L % 64000), purchases[i])
        }
        check(rows.size == 20 && rows.count { it.type == TransactionType.SALES.code } == 10)
    } else {
        expenses.forEachIndexed { i, (memo, amount) ->
            add(i * 2, TransactionType.PURCHASE, i % 9, if (i in 5..6) 2 else i % 3, amount, memo)
        }
        repeat(10) { i ->
            val offset = i * 3
            add(offset, TransactionType.SALES, 0, 2, 321400L + i * 17230 % 119000, if (i % 2 == 0) "홀 카드 입금" else "단체 주문 입금")
            add(offset + 1, TransactionType.SALES, 1 + i % 3, 2, 92300L + i * 25970 % 87000, if (i % 2 == 0) "점심 배달 입금" else "저녁 배달 입금")
            add(offset + 2, TransactionType.DAILY_SALES, 0, 0, 287000L + i * 31000 % 155000, "점심·저녁 홀 매출")
            if (i % 2 == 0) add(offset, TransactionType.DAILY_SALES, 1, 1, 63000L + i * 4500, "포장 주문")
        }
        check(rows.size == 50 && rows.map { it.day }.distinct().size == 30)
    }
    dao.insertEntries(rows)
    val saved = dao.entries().first()
    check(saved.toSet() == rows.toSet())
    saved.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.day)) }.forEach { (month, entries) ->
        fun total(type: TransactionType) = entries.filter { it.type == type.code }.sumOf { it.amount }
        val totals = monthTotals(entries, month)
        check(totals.balance == (total(TransactionType.SALES) - total(TransactionType.PURCHASE)).toBigInteger())
        check(totals.sales == total(TransactionType.DAILY_SALES).toBigInteger())
    }
}
