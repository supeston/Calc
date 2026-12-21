package dev.teffun.calc

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.ui.CalcApp
import dev.teffun.calc.ui.components.DisplayActions
import dev.teffun.calc.ui.components.DisplayContent
import dev.teffun.calc.ui.components.DisplayFont
import dev.teffun.calc.ui.components.ExpressiveDisplay
import dev.teffun.calc.ui.components.LineLayout
import dev.teffun.calc.ui.components.StepsContent
import dev.teffun.calc.ui.components.scene
import dev.teffun.calc.ui.theme.CalcTheme
import dev.teffun.calc.ui.theme.CalcPalette
import dev.teffun.calc.data.CalcSettings
import androidx.compose.material3.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "ru-rRU-w360dp-h780dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InteractionTest {
    @get:Rule val rule = createComposeRule()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    @get:Rule val storage = TestStorage()
    private val vm by lazy { storage.model(app) }
    private val state get() = vm.state.value

    private var copies = mutableListOf<String>()
    private var steps = 0
    private var ticks = 0
    private fun display(raw: String) {
        assertTrue(vm.onPaste(raw))
        rule.setContent {
            val current by vm.state.collectAsState()
            CalcTheme {
                ExpressiveDisplay(current, current.settings.swipeToDelete, {}, {},
                    vm::onBackspace, { copies.add(it) }, Modifier.height(268.dp),
                    DisplayActions(vm::onMoveCursor, vm::onScrub, vm::onUndo,
                        vm::onCycleAnswer, { steps++ }, tick = { ticks++ }))
            }
        }
        rule.waitForIdle()
    }

    private fun capture(name: String) {
        rule.onRoot().captureRoboImage("build/display-frames/new/$name.png")
    }

    @Test fun sharedGeometryResolvesEveryWrappedBoundary() {
        val font = DisplayFont()
        for (length in listOf(1, 9, 24, 25, 48, 64)) {
            val raw = "9".repeat(length).reversed().chunked(3).joinToString(" ").reversed()
            val line = font.scene(DisplayContent(raw, "", "", false, false, false, 0)).main
            for (width in listOf(280f, 320f, 372f)) {
                val geometry = LineLayout(line, width, 1f, font.paint.textSize)
                for (i in 0..length) {
                    val caret = geometry.caret(i)
                    assertEquals("$length / $width / $i", i, geometry.hit(caret).first)
                    assertTrue(caret.x in 0f..width && caret.y in 34f..116f)
                }
            }
        }
    }

    @Test fun heldAndQuickDragsLockTheirAxisUntilLift() {
        display("15+20")
        val main = rule.onNodeWithTag("main")
        main.performTouchInput { click(Offset(right - 45.dp.toPx(), centerY)) }
        assertEquals(4, state.cursor)
        rule.runOnIdle { vm.onDigit('3') }
        assertEquals("15+230", state.rawExpression)
        capture("insert")
        main.performTouchInput {
            down(Offset(right - 26.dp.toPx(), centerY))
            advanceEventTime(220)
            moveBy(Offset(-160.dp.toPx(), 0f))
            up()
        }
        assertTrue(state.cursor in 0..2)
        assertEquals("15+230", state.rawExpression)
        capture("cursor")
        main.performTouchInput {
            down(Offset(right - 25.dp.toPx(), centerY))
            advanceEventTime(220)
            moveBy(Offset(0f, -19.dp.toPx()))
            moveBy(Offset(-68.dp.toPx(), -19.dp.toPx()))
            up()
        }
        assertEquals("15+232", state.rawExpression)
        assertEquals("247", (state.previewOutcome as EvalOutcome.Value).formatted)
        capture("scrub")
        main.performTouchInput { swipeRight(40.dp.toPx(), 108.dp.toPx(), 90) }
        assertEquals("15+230", state.rawExpression)
        rule.runOnIdle { vm.onMoveCursor(6) }
        main.performTouchInput { swipeLeft(260.dp.toPx(), 192.dp.toPx(), 90) }
        assertEquals("15+23", state.rawExpression)
        rule.runOnIdle { vm.onClear(); vm.setSwipeToDelete(false) }
        main.performTouchInput { swipeRight(40.dp.toPx(), 108.dp.toPx(), 90) }
        assertEquals("15+23", state.rawExpression)
        main.performTouchInput { swipeLeft(260.dp.toPx(), 155.dp.toPx(), 90) }
        assertEquals("15+23", state.rawExpression)
        assertTrue(copies.isEmpty())
        assertTrue(ticks >= 6)
    }

    @Test fun copyingAndCyclingNeverChangeTheOperandOrTriggerSteps() {
        display("10/3")
        val badge = rule.onNodeWithTag("answerBadge")
        val preview = rule.onNodeWithTag("preview")
        badge.performTouchInput { click() }
        preview.performTouchInput { click() }
        assertEquals(listOf("3.(3)"), copies)
        rule.runOnIdle { vm.onEquals() }
        val raw = state.rawExpression
        val main = rule.onNodeWithTag("main")
        for ((i, text) in listOf("3.33", "3.(3)", "3 1/3", "10/3", "3 ост. 1", "3.3333333333").withIndex()) {
            assertEquals(text, state.answer?.text)
            main.performTouchInput { click() }
            assertEquals(text, copies.last())
            capture("answer-$i")
            badge.performTouchInput { click() }
            assertEquals(raw, state.rawExpression)
            assertEquals(0, steps)
        }
        assertEquals("3.33", state.answer?.text)
        rule.onNodeWithTag("upper").performTouchInput { click() }
        assertEquals(1, steps)
        rule.runOnIdle { vm.setShowSteps(false); vm.setLiveAnswers(false) }
        rule.onNodeWithTag("upper").performTouchInput { click() }
        assertEquals(1, steps)
        badge.assertDoesNotExist()
        main.performTouchInput { swipeLeft(260.dp.toPx(), 192.dp.toPx(), 85) }
        assertEquals("3.3", state.rawExpression)
        assertEquals(7, copies.size)
    }

    @Test fun appClipboardAndStepsFromResultAndHistory() {
        val clipboard = app.getSystemService(ClipboardManager::class.java)!!
        clipboard.setPrimaryClip(ClipData.newPlainText("example", "200 - 15% = ?"))
        rule.setContent { CalcApp(vm) }
        rule.onNodeWithText("Вставить").assertIsDisplayed()
        capture("paste")
        rule.onNodeWithText("Вставить").performClick()
        assertEquals("200−15%", state.rawExpression)
        rule.onNodeWithTag("answerBadge").performTouchInput { click() }
        assertEquals("-30", clipboard.primaryClip!!.getItemAt(0).text.toString())
        rule.onNodeWithContentDescription("Равно").performClick()
        assertEquals("170", state.formattedExpression)
        capture("discount")
        rule.onNodeWithTag("upper").performTouchInput { click() }
        rule.onNodeWithText("200 × 0.15 = 30").assertIsDisplayed()
        rule.onNodeWithText("Вернуть в строку ввода").performClick()
        assertFalse(state.justEvaluated)
        assertEquals("200−15%", state.rawExpression)
        rule.onNodeWithContentDescription("История").performClick()
        rule.onNode(hasText("200 − 15%") and hasClickAction()).performClick()
        rule.onNodeWithText("200 − 30 = 170").assertIsDisplayed()
    }

    @Test fun keypadAndOptionalControlsRemainIndependent() {
        rule.setContent { CalcApp(vm) }
        val labels = listOf("Открывающая скобка", "Закрывающая скобка", "Процент", "Разделить",
            "7", "8", "9", "Умножить", "4", "5", "6", "Вычесть", "1", "2", "3", app.getString(R.string.cd_add),
            "0", "Десятичный разделитель", "Стереть, удержание — очистить всё", "Равно")
        val bounds = labels.map {
            rule.onNodeWithContentDescription(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        for (row in bounds.chunked(4)) {
            assertEquals(1, row.map { it.top }.distinct().size)
            assertTrue(row.zipWithNext().all { (a, b) -> a.right < b.left })
        }
        assertEquals(5, bounds.map { it.top }.distinct().size)
        rule.onNodeWithContentDescription("Настройки").performClick()
        rule.onNode(hasScrollAction()).performScrollToIndex(2)
        rule.onNodeWithText("Живой ответ").performClick()
        rule.onNodeWithText("По действиям").performClick()
        rule.onNodeWithText("Подбор числа").performClick()
        capture("optional-off")
        assertFalse(state.settings.liveAnswers)
        assertFalse(state.settings.showSteps)
        assertFalse(state.settings.numberScrubbing)
        rule.onNodeWithContentDescription("Назад").performClick()
        rule.runOnIdle { vm.onPaste("15+20") }
        val main = rule.onNodeWithTag("main")
        main.performTouchInput {
            down(Offset(right - 25.dp.toPx(), centerY))
            advanceEventTime(220)
            moveBy(Offset(0f, -40.dp.toPx()))
            up()
        }
        assertEquals("15+20", state.rawExpression)
        main.performTouchInput { click(Offset(right - 45.dp.toPx(), centerY)) }
        assertEquals(4, state.cursor)
    }

    @Test fun cursorAndFormatChangesPassThroughIntermediateFrames() {
        display("17/5")
        val clock = rule.mainClock
        clock.autoAdvance = false
        val main = rule.onNodeWithTag("main")
        fun motion(name: String, action: () -> Unit) {
            val before = main.captureToImage().asAndroidBitmap()
            rule.runOnIdle(action)
            clock.advanceTimeBy(80)
            capture("$name-mid")
            val mid = main.captureToImage().asAndroidBitmap()
            clock.advanceTimeBy(320)
            val after = main.captureToImage().asAndroidBitmap()
            capture("$name-end")
            assertFalse("$name did not start", before.sameAs(mid))
            assertFalse("$name snapped to its destination", mid.sameAs(after))
        }
        motion("glide") { vm.onMoveCursor(1) }
        motion("middle") { vm.onDigit('3') }
        motion("undo") { vm.onUndo() }
        rule.runOnIdle { vm.onEquals() }
        clock.advanceTimeBy(320)
        motion("fraction") { vm.onCycleAnswer() }
        assertEquals("3 2/5", state.answer?.text)
    }

    @Test fun fractionalDiscountOffersCopyAndFormatsSeparately() {
        display("6490-25%")
        val badge = rule.onNodeWithTag("answerBadge")
        badge.performTouchInput { click() }
        assertEquals(listOf("−1 622.5"), copies)
        assertEquals(0, state.answerIndex)
        badge.performTouchInput { click() }
        assertEquals("4867 1/2", state.answer?.text)
        assertEquals(1, copies.size)
    }

    @Test fun renderBreakdown() {
        rule.setContent {
            CalcTheme {
                Surface(color = CalcPalette.DisplaySurface, contentColor = CalcPalette.TextPrimary) {
                    StepsContent("12480+(3.5−1.2)×8÷4%", CalcSettings()) {}
                }
            }
        }
        rule.onNodeWithText("12 480 + 460 = 12 940").assertIsDisplayed()
        capture("steps")
    }
}
