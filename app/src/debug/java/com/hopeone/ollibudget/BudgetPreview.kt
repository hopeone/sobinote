package com.hopeone.ollibudget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.hopeone.ollibudget.data.BudgetEntry
import com.hopeone.ollibudget.data.TransactionType
import com.hopeone.ollibudget.ui.theme.BudgetStyle
import com.hopeone.ollibudget.ui.theme.OlliBudgetTheme
import java.time.LocalDate

// 디버그 미리보기 전용 예시로 실제 저장소를 사용하지 않는다.
@Preview(widthDp = 390, heightDp = 820)
@Composable
private fun DarkHomePreview() = SampleHome(true)

@Preview(widthDp = 320, heightDp = 800, fontScale = 1.15f)
@Composable
private fun LightHomePreview() = SampleHome(false)

@Composable
private fun SampleHome(dark: Boolean) {
    val day = LocalDate.now().toEpochDay()
    val entries = listOf(
        BudgetEntry(1L, TransactionType.SALES.code, day, "정산 입금", 12_350_000L),
        BudgetEntry(2L, TransactionType.PURCHASE.code, day, "식재료 구입", 85_000L),
        BudgetEntry(3L, TransactionType.DAILY_SALES.code, day, "", if (dark) 15_800_000L else Long.MAX_VALUE)
    )
    OlliBudgetTheme(darkTheme = dark) {
        Scaffold(bottomBar = { BudgetNavigation(0) {} }) { padding ->
            Box(Modifier.padding(padding).padding(horizontal = BudgetStyle.margin)) {
                Home(entries, emptyList(), emptyList(), edit = {})
            }
        }
    }
}
