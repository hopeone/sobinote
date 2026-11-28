package com.hopeone.ollibudget

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hopeone.ollibudget.data.BudgetEntry
import com.hopeone.ollibudget.data.TransactionType
import com.hopeone.ollibudget.ui.theme.OlliBudgetTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeSummaryUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun cardsFilterTheSameMonthWithoutMixingSalesIntoBalance() {
        val day = LocalDate.now().toEpochDay()
        val entries = listOf(
            BudgetEntry(1L, TransactionType.SALES.code, day, "정산 입금", 100_000L),
            BudgetEntry(2L, TransactionType.PURCHASE.code, day, "양파 구입", 20_000L),
            BudgetEntry(3L, TransactionType.DAILY_SALES.code, day, "홀 판매", 200_000L),
            BudgetEntry(4L, TransactionType.SALES.code, day, "", 7_000L),
            BudgetEntry(5L, TransactionType.DAILY_SALES.code, day, "", 4_000L)
        )
        compose.setContent {
            OlliBudgetTheme {
                var selected by remember { mutableStateOf(HomeSummary.INCOME) }
                Home(entries, emptyList(), emptyList(), selected, { selected = it }, {})
            }
        }
        compose.onNode(hasText("수입") and hasClickAction()).assertIsSelected()
        compose.onNodeWithText("정산 입금").assertExists()
        compose.onNodeWithText("7,000원").assertExists()
        compose.onNodeWithText("홀 판매").assertDoesNotExist()
        compose.onNode(hasText("합계") and hasClickAction()).performClick().assertIsSelected()
        compose.onNodeWithText("87,000원").assertExists()
        compose.onNodeWithText("정산 입금").assertExists()
        compose.onNodeWithText("양파 구입").assertExists()
        compose.onNode(hasText("양파 구입") and hasClickAction()).assertDoesNotExist()
        compose.onNodeWithText("홀 판매").assertDoesNotExist()
        compose.onNode(hasText("매출") and hasClickAction()).performClick().assertIsSelected()
        compose.onNodeWithText("홀 판매").assertExists()
        compose.onNodeWithText("4,000원").assertExists()
        compose.onNode(hasText("홀 판매") and hasClickAction()).assertExists()
        compose.onNodeWithText("정산 입금").assertDoesNotExist()
        compose.onNode(hasText("지출") and hasClickAction()).performClick().assertIsSelected()
        compose.onNodeWithText("양파 구입").assertExists()
        compose.onNodeWithText("홀 판매").assertDoesNotExist()
    }
}
