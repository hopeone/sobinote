package com.hopeone.ollibudget

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hopeone.ollibudget.data.BudgetDatabase
import com.hopeone.ollibudget.data.BudgetEntry
import com.hopeone.ollibudget.data.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BudgetFoundationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun bottomNavigationDisplaysAllDestinations() {
        for (tab in listOf("홈", "거래내역", "영수증", "통계", "설정")) {
            compose.onNode(hasText(tab) and hasClickAction()).assertExists()
        }
        compose.onNode(hasText("영수증") and hasClickAction()).performClick().assertIsSelected()
        compose.onNodeWithText("영수증 기능은 추후 제공됩니다.").assertExists()
    }

    @Test
    fun addOpensExpenseEditorAndTypeButtonsSwitchTheForm() {
        compose.onNodeWithTag("add-entry").performClick()
        compose.onNodeWithText("지출 등록").assertExists()
        compose.onNodeWithText("지출").assertIsSelected()
        compose.onNodeWithText("수입").performClick().assertIsSelected()
        compose.onNodeWithText("수입 등록").assertExists()
        compose.onNodeWithText("매출").performClick().assertIsSelected()
        compose.onNodeWithText("매출 등록").assertExists()
    }

    @Test
    fun todayReturnsHomeMonthAndUpdatesPreviouslyOpenedCalendar() {
        val today = java.time.LocalDate.now()
        compose.onNode(hasText("거래내역") and hasClickAction()).performClick()
        compose.onNodeWithText("보기 · 일일").performClick()
        compose.onNodeWithText("달력").performClick()
        compose.onNodeWithText("이전 달").performClick()
        compose.onNode(hasText("홈") and hasClickAction()).performClick()
        compose.onNodeWithText("이전 달").performClick()
        compose.onNodeWithText("오늘").performClick()
        compose.onNodeWithText("${today.year}년 ${today.monthValue}월").assertExists()
        compose.onNode(hasText("거래내역") and hasClickAction()).performClick()
        compose.onNodeWithContentDescription(today.toString()).assertIsSelected()
    }

    @Test
    fun emptyDatabaseOpensAndCanBeQueried() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, BudgetDatabase::class.java).build()
        try {
            assertTrue(database.budgetDao().entries().first().isEmpty())
        } finally {
            database.close()
        }
    }
    @Test
    fun inactiveCategoryPreservesEntriesAndInvalidBatchRollsBack() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, BudgetDatabase::class.java).build()
        try {
            val dao = database.budgetDao()
            dao.seedDefaults()
            val category = dao.categories().first().first { it.type == TransactionType.SALES.code }
            val entry = BudgetEntry(type = category.type, day = 1, description = "정산", amount = 1_000, categoryId = category.id)
            dao.insertEntries(listOf(entry, entry.copy(description = "현금")))
            dao.saveCategories(listOf(category.copy(active = false)))
            assertEquals(2, dao.entries().first().size)
            assertTrue(dao.entries().first().all { it.categoryId == category.id })

            val failed = runCatching {
                dao.insertEntries(listOf(entry, entry.copy(categoryId = Long.MAX_VALUE)))
            }
            assertTrue(failed.isFailure)
            assertEquals(2, dao.entries().first().size)
        } finally {
            database.close()
        }
    }
}
