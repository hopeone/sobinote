package com.hopeone.ollibudget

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
    fun cardsAreReadOnlyAndHomeListShowsOnlyIncomeAndExpenses() {
        val day = LocalDate.now().toEpochDay()
        val entries = listOf(
            BudgetEntry(1L, TransactionType.SALES.code, day, "정산 입금", 100_000L),
            BudgetEntry(2L, TransactionType.PURCHASE.code, day, "양파 구입", 20_000L),
            BudgetEntry(3L, TransactionType.DAILY_SALES.code, day, "홀 판매", 200_000L),
            BudgetEntry(4L, TransactionType.SALES.code, day, "", 7_000L),
            BudgetEntry(5L, TransactionType.DAILY_SALES.code, day, "", 4_000L)
        )
        var editedId: Long? = null
        compose.setContent {
            OlliBudgetTheme {
                Home(entries, emptyList(), emptyList(), edit = { editedId = it })
            }
        }
        for (label in listOf("수입", "지출", "합계", "매출")) {
            compose.onNodeWithText(label).assertExists()
            compose.onNode(hasText(label) and hasClickAction()).assertDoesNotExist()
        }
        compose.onNodeWithText("87,000원").assertExists()
        compose.onNodeWithText("204,000원").assertExists()
        compose.onNodeWithText("정산 입금").assertExists()
        compose.onNodeWithText("7,000원").assertExists()
        compose.onNodeWithText("홀 판매").assertDoesNotExist()
        compose.onNode(hasText("양파 구입") and hasClickAction()).performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(2L, editedId) }
    }
}
