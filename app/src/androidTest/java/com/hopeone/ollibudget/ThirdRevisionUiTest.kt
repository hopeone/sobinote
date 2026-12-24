package com.hopeone.ollibudget

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import android.graphics.Bitmap
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hopeone.ollibudget.data.BudgetDatabase
import com.hopeone.ollibudget.data.BudgetEntry
import com.hopeone.ollibudget.data.Category
import com.hopeone.ollibudget.data.PaymentMethod
import com.hopeone.ollibudget.data.Vendor
import com.hopeone.ollibudget.data.TransactionType
import com.hopeone.ollibudget.ui.theme.OlliBudgetTheme
import java.io.File
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThirdRevisionUiTest {
    @get:Rule val compose = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun groupingKeepsCaretAtEndAndSupportsMiddleEditAndBackspace() {
        val state = TextFieldState()
        compose.setContent { OlliBudgetTheme { AmountField(state, "금액") } }
        val field = compose.onNode(hasSetTextAction())
        for (number in listOf("8", "0", "0", "0", "5")) field.performTextInput(number)
        field.assertTextContains("80,005")
        compose.runOnIdle {
            assertEquals("80005", state.text.toString())
            assertEquals(5, state.selection.end)
        }
        field.performTextInputSelection(TextRange(1))
        field.performTextInput("7")
        field.assertTextContains("870,005")
        field.performKeyInput { pressKey(Key.Backspace) }
        field.assertTextContains("80,005")
        compose.runOnIdle { assertEquals("80005", state.text.toString()) }
    }

    @Test
    fun salesRegistrationContinuesWithoutDescriptionAndConfirmsDiscard() = checkRegistration(TransactionType.DAILY_SALES)

    @Test
    fun incomeRegistrationContinuesWithoutDescriptionAndConfirmsDiscard() = checkRegistration(TransactionType.SALES)

    @Test
    fun expenseRegistrationAdvancesToDescriptionThenAmountAndAllowsDirectEditing() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val model = BudgetViewModel(app)
        val type = TransactionType.PURCHASE
        compose.setContent {
            OlliBudgetTheme {
                EntryEditor(
                    null, type, emptyMap(), listOf(Category(1, type.code, "지출 분류")),
                    listOf(PaymentMethod(2, type.code, "지출 수단")), emptyList(),
                    model, busy = false, outcome = null, save = { _, _ -> }, delete = {},
                    close = {}, cancel = {}, title = "지출 등록", openBatch = null
                )
            }
        }
        compose.onNodeWithText("카테고리").performClick()
        compose.onNode(hasText("지출 분류") and isSelected()).performClick()
        compose.onNode(hasText("지출 수단") and isSelected()).performClick()
        val description = compose.onNode(hasSetTextAction() and hasText("거래 내용"))
        val amount = compose.onNode(hasSetTextAction() and hasText("금액"))
        description.assertIsFocused().assert(hasImeAction(androidx.compose.ui.text.input.ImeAction.Next))
        description.performTextInput("재료 구입")
        description.performImeAction()
        amount.assertIsFocused().performTextInput("12345")
        description.performScrollTo().performClick().assertIsFocused().assertTextContains("재료 구입")
        amount.performScrollTo().performClick().assertIsFocused().assertTextContains("12,345")
    }

    @Test
    fun incomePanelAdvancesToPaymentAndKeepsDraftWhileChoosingVendor() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val model = BudgetViewModel(context.applicationContext as Application)
        val type = TransactionType.SALES
        compose.setContent {
            OlliBudgetTheme {
                EntryEditor(
                    null, type, mapOf(type to 2L), listOf(
                        Category(1, type.code, "패널 테스트 분류"),
                        Category(4, TransactionType.PURCHASE.code, "지출 전용 분류")
                    ),
                    listOf(PaymentMethod(2, type.code, "패널 테스트 수단")), listOf(Vendor(3, "패널 테스트 거래처")),
                    model, busy = false, outcome = null, save = { _, _ -> }, delete = {},
                    close = {}, cancel = {}, title = "수입 등록", openBatch = null
                )
            }
        }
        compose.onNodeWithText("미선택").assertDoesNotExist()
        compose.onNodeWithText("패널 테스트 수단").assertExists()
        compose.onNodeWithText("카테고리").performClick()
        compose.onNodeWithText("지출 전용 분류").assertDoesNotExist()
        compose.onNode(hasText("패널 테스트 분류") and isSelected()).performClick()
        compose.onNode(hasText("패널 테스트 수단") and isSelected()).performClick()
        compose.onNodeWithText("패널 테스트 수단").assertExists()
        val amount = compose.onNode(hasSetTextAction() and hasText("금액"))
        compose.onNode(hasSetTextAction() and hasText("거래 내용")).assertIsFocused().performImeAction()
        amount.assertIsFocused().performTextInput("5000")
        compose.onNodeWithText("거래처").performScrollTo().performClick()
        compose.onNodeWithContentDescription("항목 편집").performClick()
        compose.onNodeWithText("거래처 관리").assertExists()
        compose.onNodeWithText("닫기").performClick()
        compose.onNodeWithText("패널 테스트 거래처").performClick()
        amount.assertTextContains("5,000")
        compose.onNodeWithText("패널 테스트 거래처").assertExists()
    }

    private fun checkRegistration(type: TransactionType) {
        val application = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val model = BudgetViewModel(application)
        var outcome by mutableStateOf<EditorSaveResult?>(null)
        var cancelled = false
        val rows = mutableListOf<BudgetEntry>()
        compose.setContent {
            OlliBudgetTheme {
                EntryEditor(
                    entry = null, type = type, defaults = emptyMap(),
                    categories = emptyList(), methods = emptyList(), vendors = emptyList(),
                    model = model, busy = false, outcome = outcome,
                    save = { entry, keepOpen -> rows.add(entry); outcome = EditorSaveResult("test", keepOpen) },
                    delete = {}, close = {}, cancel = { cancelled = true }, title = "${type.label} 등록", openBatch = null
                )
            }
        }
        compose.onNodeWithText("거래 내용").assertExists()
        if (type == TransactionType.DAILY_SALES) compose.onNodeWithText("사진 선택").assertDoesNotExist()
        val amount = compose.onNode(hasSetTextAction() and hasText("금액"))
        amount.performTextInput("9000")
        compose.onNodeWithText("저장 후 계속").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(9_000L, rows.single().amount)
            assertEquals("", rows.single().description)
            assertNull(rows.single().paymentMethodId)
            outcome = null
        }
        compose.onNodeWithContentDescription("닫기").performClick()
        amount.performScrollTo().performTextInput("500")
        compose.onNodeWithContentDescription("뒤로가기").performScrollTo().performClick()
        compose.onNodeWithText("입력 중인 거래에서 나가시겠습니까?").assertExists()
        compose.onNodeWithText("나가기").performClick()
        compose.runOnIdle { assertTrue(cancelled); assertEquals(1, rows.size) }
    }

    @Test
    fun expenseRegistrationKeepsDescriptionAndReceiptControls() = checkSave(TransactionType.PURCHASE, editing = false)

    @Test
    fun incomeEditPreservesExistingDescriptionAndReceipt() = checkSave(TransactionType.SALES, editing = true)

    @Test
    fun expenseEditPreservesExistingDescriptionAndReceipt() = checkSave(TransactionType.PURCHASE, editing = true)

    @Test
    fun salesEditPreservesExistingDescriptionAndReceipt() = checkSave(TransactionType.DAILY_SALES, editing = true)

    private fun checkSave(type: TransactionType, editing: Boolean) {
        val application = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val model = BudgetViewModel(application)
        val original = if (editing) BudgetEntry(
            id = 41L, type = type.code, day = LocalDate.now().toEpochDay(),
            description = "기존 거래 내용", amount = 1_000L, savedAt = 100L, receiptName = "legacy.jpg"
        ) else null
        var submitted: BudgetEntry? = null
        compose.setContent {
            OlliBudgetTheme(darkTheme = type != TransactionType.SALES) {
                EntryEditor(
                    original, type, emptyMap(), emptyList(), emptyList(), emptyList(), model,
                    busy = false, outcome = null, save = { row, _ -> submitted = row },
                    delete = {}, close = {}, cancel = {}, title = type.label, openBatch = null
                )
            }
        }
        val amount = compose.onNode(hasSetTextAction() and hasText("금액"))
        val description = compose.onNode(hasSetTextAction() and hasText("거래 내용"))
        // 스크롤 영역 밖의 행도 실제 배치 좌표와 터치 높이를 검사한다.
        val rows = listOf("날짜", "카테고리", "거래수단", "거래 내용", "금액", "거래처", "메모").map {
            compose.onNodeWithText(it).assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        }
        assertTrue(rows.zipWithNext().all { (before, after) -> before.top < after.top })
        if (!editing) {
            val save = compose.onNodeWithText("저장").getUnclippedBoundsInRoot()
            val more = compose.onNodeWithText("저장 후 계속").getUnclippedBoundsInRoot()
            assertTrue(save.left < more.left && save.top == more.top)
        }
        amount.performTextReplacement("2500")
        compose.onNodeWithText("취소").assertIsDisplayed()
        if (!editing) {
            compose.onNodeWithText("저장").assertIsDisplayed().assertIsNotEnabled()
            description.performScrollTo().performTextInput("테스트 지출")
        }
        compose.onNodeWithText("사진 선택").performScrollTo().assertExists()
        compose.onNodeWithText("촬영").assertExists()
        compose.onNodeWithText("저장").assertIsDisplayed().performClick()
        compose.runOnIdle {
            val saved = checkNotNull(submitted)
            assertEquals(type.code, saved.type)
            assertEquals(2_500L, saved.amount)
            assertEquals(original?.id ?: 0L, saved.id)
            assertEquals(original?.description ?: "테스트 지출", saved.description)
            assertEquals(original?.receiptName, saved.receiptName)
            assertEquals(original?.savedAt, saved.savedAt)
        }
    }

    @Test
    fun pickedPhotoIsLinkedWhenExpenseIsSaved() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.filesDir, "receipts").apply { mkdirs() }
        val source = File(directory, "test-picker-${UUID.randomUUID()}.png")
        val databaseName = "expense-picker-${UUID.randomUUID()}.db"
        fun openDatabase() = Room.databaseBuilder(context, BudgetDatabase::class.java, databaseName).build()
        var copiedName: String? = null
        try {
            val bitmap = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
            source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.receipts", source)
            val owner = object : ActivityResultRegistryOwner {
                override val activityResultRegistry = object : ActivityResultRegistry() {
                    override fun <I, O> onLaunch(
                        requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?
                    ) {
                        Handler(Looper.getMainLooper()).post {
                            dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(uri))
                        }
                    }
                }
            }
            val model = BudgetViewModel(context.applicationContext as Application)
            var saved by mutableStateOf<BudgetEntry?>(null)
            compose.setContent {
                OlliBudgetTheme {
                    val entry = saved
                    if (entry == null) CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                        EntryEditor(
                            null, TransactionType.PURCHASE, emptyMap(), emptyList(), emptyList(), emptyList(), model,
                            busy = false, outcome = null, save = { row, _ -> saved = row },
                            delete = {}, close = {}, cancel = {}, title = "지출 등록", openBatch = null
                        )
                    }
                }
            }
            compose.onNode(hasSetTextAction() and hasText("거래 내용")).performTextInput("첨부 저장 테스트")
            compose.onNode(hasSetTextAction() and hasText("금액")).performTextInput("5000")
            compose.onNodeWithText("사진 선택").performScrollTo().performClick()
            compose.waitUntil(5_000) { compose.onNodeWithText("첨부사진 1장", substring = true).isDisplayed() }
            compose.onNodeWithText("저장").assertIsDisplayed().performClick()
            val submitted = compose.runOnIdle { checkNotNull(saved) }
            copiedName = receiptNames(submitted.receiptName).single()
            assertTrue(File(directory, copiedName).isFile)
            val db = openDatabase()
            try {
                runBlocking { db.budgetDao().createEntries(listOf(submitted), 100L) }
            } finally { db.close() }
            val reopened = openDatabase()
            try {
                val stored = runBlocking { reopened.budgetDao().entries().first().single() }
                assertEquals(copiedName, stored.receiptName)
            } finally { reopened.close() }
        } finally {
            context.deleteDatabase(databaseName)
            source.delete()
            copiedName?.let { File(directory, it).delete() }
        }
    }

    @Test
    fun expenseThumbnailOpensPagerAfterDatabaseReopen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.filesDir, "receipts").apply { mkdirs() }
        val files = List(2) { File(directory, "test-${UUID.randomUUID()}.png") }
        val databaseName = "expense-attachments-${UUID.randomUUID()}.db"
        fun openDatabase() = Room.databaseBuilder(context, BudgetDatabase::class.java, databaseName).build()
        try {
            files.forEach { file ->
                val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
            val entry = BudgetEntry(id = 1, type = TransactionType.PURCHASE.code, day = LocalDate.now().toEpochDay(),
                description = "첨부 테스트 거래", amount = 1_000, receiptName = files.joinToString("|") { it.name })
            val db = openDatabase()
            try {
                runBlocking {
                    db.budgetDao().insertEntries(listOf(
                        entry,
                        entry.copy(id = 2L, description = "파일이 없는 첨부", receiptName = "missing.jpg"),
                        entry.copy(id = 3L, description = "첨부 없는 거래", receiptName = null)
                    ))
                }
            } finally { db.close() }
            val reopened = openDatabase()
            val entries = try { runBlocking { reopened.budgetDao().entries().first() } } finally { reopened.close() }
            var edited = false
            compose.setContent { OlliBudgetTheme { EntryList(entries, emptyList(), emptyList(), { edited = true }) } }
            val attachment = compose.onNodeWithContentDescription("영수증 원본 보기")
            compose.waitUntil(5_000) { attachment.isDisplayed() }
            compose.onAllNodesWithContentDescription("영수증 원본 보기").assertCountEquals(1)
            attachment.performTouchInput { click() }
            compose.onNodeWithText("1 / 2").assertExists()
            val original = compose.onAllNodesWithContentDescription("영수증 원본").onFirst()
            compose.waitUntil(5_000) { original.isDisplayed() }
            original.performTouchInput {
                val near = Offset(width * 0.12f, 0f)
                val far = Offset(width * 0.28f, 0f)
                pinch(center - near, center + near, center - far, center + far)
            }
            compose.onNodeWithText("1 / 2").assertExists()
            original.performTouchInput {
                val near = Offset(width * 0.08f, 0f)
                val far = Offset(width * 0.28f, 0f)
                pinch(center - far, center + far, center - near, center + near)
            }
            original.performTouchInput { swipeLeft() }
            compose.onNodeWithText("2 / 2").assertExists()
            compose.onNodeWithContentDescription("뒤로가기").performClick()
            attachment.assertExists()
            compose.runOnIdle { assertFalse(edited) }
        } finally {
            context.deleteDatabase(databaseName)
            files.forEach { it.delete() }
        }
    }
}
