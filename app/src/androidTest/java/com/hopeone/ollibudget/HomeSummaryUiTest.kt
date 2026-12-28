package com.hopeone.ollibudget

import androidx.compose.ui.test.*
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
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
    fun narrowLightHomeKeepsFullAmountAndSalesBadge() {
        val entry = BudgetEntry(1L, TransactionType.DAILY_SALES.code, LocalDate.now().toEpochDay(), "", Long.MAX_VALUE)
        compose.setContent {
            OlliBudgetTheme(darkTheme = false) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(288.dp)) {
                    Home(listOf(entry), emptyList(), emptyList(), edit = {}, selected = HomeSummary.SALES)
                }
            }
        }
        fun bounds(label: String) = compose.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
        check(bounds("수입").top == bounds("지출").top && bounds("수입").left < bounds("지출").left)
        check(bounds("합계").top > bounds("매출").top && bounds("합계").top == bounds("수입").top)
        check(bounds("지출").left < bounds("합계").left)
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithText("9,223,372,036,854,775,807원").performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult
        ) { it(results) }
        check(!results.single().hasVisualOverflow)
    }

    @Test
    fun navigationPreservesOrderAndSelection() {
        val selected = androidx.compose.runtime.mutableIntStateOf(0)
        compose.setContent { OlliBudgetTheme { BudgetNavigation(selected.intValue) { selected.intValue = it } } }
        var left = -1f
        for (label in listOf("홈", "달력", "월별", "분석", "설정")) {
            val node = compose.onNodeWithText(label)
            val next = node.fetchSemanticsNode().boundsInRoot.left
            check(next > left)
            left = next
            node.performClick().assertIsSelected()
        }
    }

    @Test
    fun summaryStaysFixedWhenScrolling() {
        val day = LocalDate.now().toEpochDay()
        val rows = (1L..50L).map { BudgetEntry(it, TransactionType.PURCHASE.code, day, "거래 $it", 100L) }
        compose.setContent { OlliBudgetTheme { Home(rows, emptyList(), emptyList(), edit = {}) } }
        val top = compose.onNodeWithText("수입").fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithContentDescription("합계 -5,000원").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(48)
        check(compose.onNodeWithText("수입").assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top == top)
        compose.onNodeWithContentDescription("이전 달").performClick()
        compose.onNodeWithText("거래 내역이 없습니다.").assertIsDisplayed()
        compose.onNodeWithContentDescription("다음 달").performClick()
        compose.onNodeWithContentDescription("합계 -5,000원").assertIsDisplayed()
    }

    @Test
    fun balanceIsReadOnlyAndSalesStaySeparate() {
        val day = LocalDate.now().toEpochDay()
        val entries = listOf(
            BudgetEntry(1L, TransactionType.SALES.code, day, "정산 입금", 100_000L),
            BudgetEntry(2L, TransactionType.PURCHASE.code, day, "양파 구입", 20_000L),
            BudgetEntry(3L, TransactionType.DAILY_SALES.code, day, "홀 판매", 200_000L),
            BudgetEntry(4L, TransactionType.SALES.code, day, "", 7_000L),
            BudgetEntry(5L, TransactionType.DAILY_SALES.code, day, "", 4_000L)
        )
        val selected = androidx.compose.runtime.mutableStateOf(HomeSummary.BALANCE)
        var editedId: Long? = null
        compose.setContent {
            OlliBudgetTheme {
                Home(entries, emptyList(), emptyList(), edit = { editedId = it },
                    selected = selected.value, choose = { selected.value = it })
            }
        }
        for (label in listOf("수입", "지출", "합계")) {
            compose.onNodeWithText(label).assertExists()
            compose.onNode(hasText(label) and hasClickAction()).assertExists()
        }
        compose.onNodeWithContentDescription("합계 87,000원").assertExists()
        compose.onNodeWithText("매출").assertDoesNotExist()
        compose.onNodeWithText("204,000원").assertDoesNotExist()
        compose.onNodeWithText("정산 입금").assertExists()
        compose.onNodeWithText("+7,000원").performScrollTo().assertExists()
        compose.onNodeWithText("-20,000원").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("홀 판매").assertDoesNotExist()
        compose.onNode(hasText("양파 구입") and hasClickAction()).assertDoesNotExist()
        compose.runOnIdle { org.junit.Assert.assertNull(editedId) }
        // 홈 배지를 숨긴 상태에서도 매출 화면 자체의 집계와 수정 기능은 유지한다.
        compose.runOnIdle { selected.value = HomeSummary.SALES }
        compose.onNodeWithText("매출 204,000원").assertExists()
        compose.onNodeWithText("양파 구입").assertDoesNotExist()
        compose.onNodeWithText("홀 판매").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(3L, editedId) }
    }
}
