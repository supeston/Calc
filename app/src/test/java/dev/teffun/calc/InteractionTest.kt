package dev.teffun.calc

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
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
import dev.teffun.calc.engine.AnswerForm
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

    private fun pixels(tag: String) = rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap()

    private fun Bitmap.ink(left: Int = 0, right: Int = width, top: Int = 0, bottom: Int = height,
                           threshold: Int = 200): Rect {
        val bounds = Rect()
        for (y in top until bottom) for (x in left until right) {
            if (Color.red(getPixel(x, y)) >= threshold) bounds.union(x, y, x + 1, y + 1)
        }
        assertFalse("missing ink in $left..$right, $top..$bottom", bounds.isEmpty)
        return bounds
    }

    @Test fun mixedInkIsCenteredAndScalesAsOneUnit() {
        display("10/3")
        var fullHeight = 0
        for ((name, raw) in listOf("positive" to "10÷3", "negative" to "−10÷3",
            "grouped" to "12480.347", "long" to "−1234567890123.2462")) {
            rule.runOnIdle {
                vm.onEditExpression(raw)
                vm.onEquals()
                vm.onCycleAnswer()
            }
            rule.waitForIdle()
            capture("mixed-$name")
            val bitmap = pixels("main")
            val all = bitmap.ink()
            val mid = bitmap.height / 2
            val bar = bitmap.ink(left = all.right - 5, top = mid - 10, bottom = mid + 10)
            val barY = bar.centerY()
            var start = all.right - 1
            while (start > 0 && Color.red(bitmap.getPixel(start - 1, barY)) >= 200) start--
            val whole = bitmap.ink(right = start)
            val numerator = bitmap.ink(left = start, bottom = bar.top)
            val denominator = bitmap.ink(left = start, top = bar.bottom)
            assertEquals(name, whole.exactCenterY(), bar.exactCenterY(), 1.6f)
            for (part in listOf(numerator, denominator)) {
                assertEquals(name, (start + all.right) / 2f, part.exactCenterX(), 2f)
                assertEquals(name, 0.6f, part.height().toFloat() / whole.height(), 0.05f)
            }
            assertTrue(name, start - whole.right > whole.height() * 0.28f)
            assertTrue(name, all.left > rule.onNodeWithTag("answerBadge").fetchSemanticsNode().size.width)
            assertTrue(name, all.top > 0 && all.bottom < bitmap.height)
            if (name == "positive") fullHeight = whole.height()
            if (name == "grouped") assertEquals("12 480", (state.answer as AnswerForm.Mixed).whole)
            if (name == "long") assertTrue(whole.height() < fullHeight)
        }
    }

    @Test fun cyclingKeepsHistoryFixedAndFractionsOnlyStackForMixedNumbers() {
        display("10/3")
        rule.runOnIdle { vm.onEquals() }
        rule.waitForIdle()
        val upper = pixels("upper")
        val normal = pixels("main").ink().height()
        val clock = rule.mainClock
        clock.autoAdvance = false
        for (mode in listOf("mixed", "improper", "remainder", "full", "decimal")) {
            val before = pixels("main")
            rule.runOnIdle { vm.onCycleAnswer() }
            clock.advanceTimeBy(80)
            val mid = pixels("main")
            capture("cycle-$mode-mid")
            assertTrue(mode, upper.sameAs(pixels("upper")))
            clock.advanceTimeBy(320)
            val after = pixels("main")
            capture("cycle-$mode-end")
            assertTrue(mode, upper.sameAs(pixels("upper")))
            if (mode == "mixed" || mode == "improper") {
                assertFalse(mode, before.sameAs(mid))
                assertFalse(mode, mid.sameAs(after))
            }
            if (mode == "improper") {
                assertEquals("10/3", state.answer?.text)
                assertTrue(after.ink().height() < normal * 1.15f)
            }
            if (mode == "remainder") {
                val quotient = after.ink()
                val below = pixels("preview")
                val detail = below.ink(threshold = 130)
                assertEquals(normal.toFloat(), quotient.height().toFloat(), 1f)
                assertEquals(quotient.right.toFloat(), detail.right.toFloat(), 10f)
                assertTrue(detail.height() < quotient.height() / 2)
                assertTrue(detail.top > 0 && detail.bottom < below.height)
                assertTrue((detail.top until detail.bottom).all { y ->
                    (detail.left until detail.right).all { x -> Color.red(below.getPixel(x, y)) < 190 }
                })
            }
        }
        rule.runOnIdle { vm.onEditExpression("1÷3"); vm.onEquals(); vm.onCycleAnswer() }
        clock.advanceTimeBy(360)
        capture("proper")
        assertEquals("1/3", state.answer?.text)
        assertTrue(pixels("main").ink().height() < normal * 1.15f)
    }

    @Test fun alternateResultsAreReadOnlyAndSwipeDeletesFromDecimal() {
        display("10/3")
        val main = rule.onNodeWithTag("main")
        rule.runOnIdle { vm.onEquals() }
        rule.waitForIdle()
        val decimalHeight = pixels("main").ink().height()
        for (index in listOf(1, 3)) {
            rule.runOnIdle {
                vm.onEditExpression("10÷3")
                vm.onEquals()
                repeat(index) { vm.onCycleAnswer() }
            }
            rule.waitForIdle()
            val before = pixels("main")
            val selected = state
            main.performTouchInput {
                down(Offset(right - 22.dp.toPx(), centerY))
                advanceEventTime(240)
                moveBy(Offset(0f, -40.dp.toPx()))
                up()
            }
            assertEquals(selected.rawExpression, state.rawExpression)
            assertEquals(selected.cursor, state.cursor)
            assertEquals(index, state.answerIndex)
            assertTrue(before.sameAs(pixels("main")))
            assertTrue(copies.isEmpty())
            if (index == 3) {
                rule.onNodeWithTag("preview").performTouchInput { click() }
                assertEquals("3 остаток 1", copies.single())
            }
            rule.mainClock.autoAdvance = false
            main.performTouchInput { swipeLeft(260.dp.toPx(), 192.dp.toPx(), 90) }
            rule.mainClock.advanceTimeByFrame()
            capture("swipe-$index")
            val ink = pixels("main").ink()
            assertEquals(decimalHeight.toFloat(), ink.height().toFloat(), 1f)
            assertTrue(ink.width() > decimalHeight * 2)
            assertEquals("3.3", state.rawExpression)
            assertEquals(0, state.answerIndex)
            assertFalse(state.justEvaluated)
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
        }
    }

    @Test fun rapidPercentDragShowsEachDigitAndOnlyRestoresCaretOnRelease() {
        display("130-10%")
        val clock = rule.mainClock
        clock.autoAdvance = false
        val main = rule.onNodeWithTag("main")
        val font = DisplayFont()
        main.performTouchInput {
            down(Offset(right - 79.dp.toPx(), centerY))
        }
        for ((index, ticks) in listOf(1, 3, -1, -5, -8, -10, -20, -9, 0, 4).withIndex()) {
            main.performTouchInput {
                val dy = (ticks * 18 + ticks.compareTo(0)).dp.toPx()
                moveTo(Offset(right - 79.dp.toPx(), centerY - dy), delayMillis = if (index == 0) 240 else 16)
            }
            clock.advanceTimeBy(32)
            val percent = (10 + ticks).coerceAtLeast(0).toString()
            assertEquals("130−$percent%", state.rawExpression)
            val bitmap = pixels("main")
            val line = font.scene(DisplayContent(state.formattedExpression, "", "", false, false, false, 0)).main
            val layout = LineLayout(line, bitmap.width.toFloat(), 420f / 160f, font.paint.textSize)
            for (i in percent.indices) {
                val left = layout.caret(4 + i).x.toInt() + 12
                val right = layout.caret(5 + i).x.toInt() - 6
                assertTrue("missing digit $i at $ticks", bitmap.ink(left, right).height() > 90)
            }
            val x = layout.caret(state.cursor).x.toInt() + 3
            assertTrue("visible caret at $ticks", (0 until bitmap.height).none {
                Color.red(bitmap.getPixel(x, it)) >= 200
            })
            capture("drag-$ticks")
        }
        main.performTouchInput { up() }
        clock.advanceTimeBy(64)
        val released = pixels("main")
        val line = font.scene(DisplayContent(state.formattedExpression, "", "", false, false, false, 0)).main
        val layout = LineLayout(line, released.width.toFloat(), 420f / 160f, font.paint.textSize)
        val x = layout.caret(state.cursor).x.toInt() + 3
        assertTrue(released.ink(x, x + 1).height() > 90)
        capture("drag-released")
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
        assertEquals(listOf("3 1/3"), copies)
        capture("mixed-preview")
        repeat(2) { badge.performTouchInput { click() } }
        preview.performTouchInput { click() }
        assertEquals("3 остаток 1", copies.last())
        capture("remainder-preview")
        rule.runOnIdle { vm.onEquals() }
        val raw = state.rawExpression
        val main = rule.onNodeWithTag("main")
        for ((i, text) in listOf("3.33", "3 1/3", "10/3", "3 остаток 1", "3.3333333333").withIndex()) {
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
