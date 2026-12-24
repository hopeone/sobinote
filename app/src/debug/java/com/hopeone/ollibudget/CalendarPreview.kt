package com.hopeone.ollibudget

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.hopeone.ollibudget.data.BudgetEntry
import com.hopeone.ollibudget.data.TransactionType
import com.hopeone.ollibudget.ui.theme.OlliBudgetTheme
import java.time.YearMonth

// 실제 사용자 데이터 없이 긴 금액과 여섯 주가 있는 달을 좁은 화면에서 점검한다.
@Preview(widthDp = 320, heightDp = 560)
@Composable
private fun CalendarPreview() {
    val month = YearMonth.of(2023, 12)
    val day = month.atDay(1).toEpochDay()
    val rows = listOf(
        BudgetEntry(1, TransactionType.SALES.code, day, "입금", 123456789),
        BudgetEntry(2, TransactionType.PURCHASE.code, day, "재료", 987654321)
    )
    OlliBudgetTheme(darkTheme = false) {
        Surface {
            Column { CalendarScreen(rows, emptyList(), emptyList(), month, {}, {}, {}, true) { _, _ -> } }
        }
    }
}

@Preview(widthDp = 384, heightDp = 680)
@Composable
private fun AnnualPreview() {
    OlliBudgetTheme(darkTheme = true) {
        Surface {
            Column { AnnualScreen(emptyList(), {}) {} }
        }
    }
}

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun CategoryPreview() {
    val month = YearMonth.of(2026, 12)
    val type = TransactionType.PURCHASE
    val names = listOf("식자재", "육류", "공과금", "양념", "야채", "소모품", "계란")
    val categories = names.mapIndexed { i, name ->
        com.hopeone.ollibudget.data.Category(i + 1L, type.code, name)
    }
    val rows = categories.map { BudgetEntry(it.id, type.code, month.atDay(2).toEpochDay(),
        it.name, 420000L / it.id, categoryId = it.id) }
    OlliBudgetTheme {
        Surface { Column { CategoryAnalysis(rows, categories, emptyList(), month) {} } }
    }
}
