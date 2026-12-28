package com.hopeone.ollibudget

import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.WindowInsets
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import java.io.File

/** 실제 앱과 대화상자를 함께 찍는다. 앱 전용 캐시만 ADB로 읽는다. */
class DemoCapture {
    @get:Rule val ui = createEmptyComposeRule()

    @Test fun capture() {
        val test = InstrumentationRegistry.getInstrumentation()
        val context = test.targetContext
        check(context.packageName == "com.hopeone.ollibudget.demo")
        val intent = Intent(context, DemoActivity::class.java).apply {
            putExtra("date", InstrumentationRegistry.getArguments().getString("date"))
            putExtra("cash", InstrumentationRegistry.getArguments().getString("cash") == "true")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ActivityScenario.launch<DemoActivity>(intent).use { scenario ->
            scenario.onActivity { it.window.insetsController?.hide(WindowInsets.Type.systemBars()) }
            fun save(name: String) {
                ui.waitForIdle()
                if (name in listOf("income", "expense", "balance")) {
                    ui.onNodeWithText("매출").assertDoesNotExist()
                }
                SystemClock.sleep(550)
                scenario.onActivity { check(it.lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED) }
                val shot = checkNotNull(test.uiAutomation.takeScreenshot())
                // 검증용 네 화면만 Demo 전용 폴더에 저장해 adb pull로 비교한다.
                val folder = if (intent.getBooleanExtra("cash", false)) checkNotNull(context.getExternalFilesDir("cash"))
                    else context.cacheDir
                File(folder, "$name.png").outputStream().use {
                    check(shot.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                shot.recycle()
            }
            fun tab(index: Int) {
                val label = context.resources.getStringArray(R.array.budget_tabs)[index]
                ui.onAllNodesWithText(label).onLast().performClick()
            }
            if (intent.getBooleanExtra("cash", false)) {
                ui.waitUntil(10000) { ui.onAllNodesWithText("쿠팡이츠 정산", substring = true).fetchSemanticsNodes().isNotEmpty() }
                save("income")
                ui.onNodeWithText("지출").performClick()
                ui.onNodeWithText("양념 구입").assertIsDisplayed()
                save("expense")
                ui.onNodeWithText("합계").performClick()
                ui.onNodeWithText("정산 3건 ▼").assertIsDisplayed()
                save("balance")
                ui.onNodeWithText("정산 3건 ▼").performClick()
                ui.onNodeWithText("쿠팡이츠 정산").assertIsDisplayed()
                ui.onNodeWithText("정산 2건 ▼").performScrollTo().performClick()
                ui.onNodeWithText("정산 3건 ▲").performScrollTo().performClick()
                ui.onNodeWithText("정산 2건 ▲").assertExists()
                ui.onNodeWithTag("add-entry").performClick()
                val inputs = ui.onAllNodes(hasSetTextAction())
                inputs[0].assertIsNotFocused().performTextReplacement("13500")
                ui.onNodeWithText("지출 등록").performClick()
                inputs[0].assertIsNotFocused().performTextReplacement("24800")
                inputs[1].performTextReplacement("접시 구입")
                ui.onNodeWithText("수입 등록").performClick()
                check(inputs[0].fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text.replace(",", "") == "13500")
                ui.onNodeWithText("지출 등록").performClick()
                ui.onNodeWithText("접시 구입").assertExists()
                scenario.onActivity { it.window.insetsController?.hide(WindowInsets.Type.ime()) }
                save("register")
                return@use
            }
            ui.waitUntil(15000) { ui.onAllNodesWithTag("add-entry").fetchSemanticsNodes().isNotEmpty() }
            ui.waitUntil(10000) { ui.onAllNodesWithText("홀 카드 입금", substring = true).fetchSemanticsNodes().isNotEmpty() }
            save("main")
            tab(1)
            ui.onNodeWithText("거래내역").assertIsDisplayed()
            save("calendar")
            ui.onNodeWithText("거래내역").performClick()
            ui.onNodeWithText("달력으로").assertIsDisplayed()
            save("history")
            tab(3)
            save("statistics")
            tab(0)
            ui.onNodeWithTag("add-entry").performClick()
            ui.onNodeWithText(context.getString(R.string.entry_save)).assertIsDisplayed()
            // 저장 버튼을 누르지 않아 장부는 50건으로 유지된다.
            val fields = ui.onAllNodes(hasSetTextAction())
            fields[1].performTextReplacement("점심 단체 주문 정산")
            fields[0].performTextReplacement("168000")
            fields[2].performTextReplacement("주문 12건 입금 확인")
            scenario.onActivity { it.window.insetsController?.hide(WindowInsets.Type.ime()) }
            save("write")
        }
    }
}
