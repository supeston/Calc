package dev.teffun.calc

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.EvalErrorReason
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.ui.CalcViewModel
import dev.teffun.calc.ui.components.DisplayContent
import dev.teffun.calc.ui.components.DisplayFont
import dev.teffun.calc.ui.components.DisplayMotion
import dev.teffun.calc.ui.components.ExpressiveDisplay
import dev.teffun.calc.ui.components.scene
import dev.teffun.calc.ui.theme.CalcTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PostEqualsBackspaceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun newVm(): CalcViewModel = CalcViewModel(ApplicationProvider.getApplicationContext())

    private fun CalcViewModel.type(text: String) {
        for (ch in text) {
            when {
                ch.isDigit() -> onDigit(ch)
                ch == '.' || ch == ',' -> onDecimal()
                ch == '+' -> onOperator(ExpressionEngine.OP_ADD)
                ch == '-' || ch == ExpressionEngine.OP_SUB -> onOperator(ExpressionEngine.OP_SUB)
                ch == '*' || ch == ExpressionEngine.OP_MUL -> onOperator(ExpressionEngine.OP_MUL)
                ch == '/' || ch == ExpressionEngine.OP_DIV -> onOperator(ExpressionEngine.OP_DIV)
                ch == '=' -> onEquals()
            }
        }
    }

    @Test
    fun backspaceAfterEqualsRemovesOneDigitAtATimeFromInteger() {
        val vm = newVm()
        vm.type("1123+451=")
        assertTrue(vm.state.value.justEvaluated)
        assertEquals("1\u202F123 + 451 =", vm.state.value.previousExpression)
        assertEquals("1\u202F574", vm.state.value.formattedExpression)
        val initialClearTick = vm.state.value.clearTick

        vm.onBackspace()
        assertFalse(vm.state.value.justEvaluated)
        assertNull(vm.state.value.previousExpression)
        assertNull(vm.state.value.resultPrefix)
        assertEquals("157", vm.state.value.rawExpression)
        assertEquals("157", vm.state.value.formattedExpression)
        assertEquals(initialClearTick, vm.state.value.clearTick)

        vm.onBackspace()
        assertEquals("15", vm.state.value.formattedExpression)

        vm.onBackspace()
        assertEquals("1", vm.state.value.formattedExpression)

        vm.onBackspace()
        assertTrue(vm.state.value.isEmpty)
        assertEquals("", vm.state.value.formattedExpression)
    }

    @Test
    fun continuingInputAndEqualsAfterPostEqualsBackspaceDropsStaleRepeatOp() {
        val vm = newVm()
        vm.type("1123+451=")
        vm.onBackspace()
        assertEquals("157", vm.state.value.rawExpression)

        vm.onEquals()
        assertEquals("157", vm.state.value.formattedExpression)

        vm.onBackspace()
        vm.type("9")
        assertEquals("159", vm.state.value.rawExpression)
    }

    @Test
    fun backspaceAfterEqualsWorksForDecimalAndCommaSeparator() {
        val vm = newVm()
        vm.type("10/4=")
        assertEquals("2.5", vm.state.value.formattedExpression)
        vm.onBackspace()
        assertFalse(vm.state.value.justEvaluated)
        assertNull(vm.state.value.previousExpression)
        assertEquals("2.", vm.state.value.formattedExpression)
        vm.onBackspace()
        assertEquals("2", vm.state.value.formattedExpression)
        vm.onBackspace()
        assertTrue(vm.state.value.isEmpty)

        vm.setDecimalSeparator(DecimalSeparator.COMMA)
        vm.type("10/4=")
        assertEquals("2,5", vm.state.value.formattedExpression)
        vm.onBackspace()
        assertEquals("2,", vm.state.value.formattedExpression)
        vm.onBackspace()
        assertEquals("2", vm.state.value.formattedExpression)
    }

    @Test
    fun backspaceAfterEqualsEditsDisplayedRoundedValueInsteadOfRawPrecision() {
        val vm = newVm()
        vm.type("1/3=")
        assertTrue(vm.state.value.lastRoundedFlag)
        assertEquals("0.33", vm.state.value.formattedExpression)

        vm.onBackspace()
        assertFalse(vm.state.value.justEvaluated)
        assertFalse(vm.state.value.lastRoundedFlag)
        assertNull(vm.state.value.previousExpression)
        assertEquals("0.3", vm.state.value.formattedExpression)
    }

    @Test
    fun autoRetainsPrecisionForChainingButBackspaceEditsTheDisplayedDigits() {
        val vm = newVm()
        vm.type("62/3=")
        assertEquals("20.67", vm.state.value.formattedExpression)
        assertTrue(vm.state.value.lastRoundedFlag)
        vm.type("*3=")
        assertEquals("62", vm.state.value.formattedExpression)
        assertFalse(vm.state.value.lastRoundedFlag)

        vm.type("62/3=")
        assertEquals("20.67", vm.state.value.formattedExpression)
        assertTrue(vm.state.value.lastRoundedFlag)
        vm.onBackspace()
        assertEquals("20.6", vm.state.value.rawExpression)
        assertEquals("20.6", vm.state.value.formattedExpression)
        assertFalse(vm.state.value.lastRoundedFlag)
        assertFalse(vm.state.value.justEvaluated)
        assertNull(vm.state.value.resultPrefix)
        assertNull(vm.state.value.previousExpression)
    }

    @Test
    fun backspaceAfterEqualsClearsSingleDigitResult() {
        val vm = newVm()
        vm.type("2+3=")
        assertEquals("5", vm.state.value.formattedExpression)
        vm.onBackspace()
        assertTrue(vm.state.value.isEmpty)
        assertNull(vm.state.value.previousExpression)
        assertFalse(vm.state.value.justEvaluated)
    }

    @Test
    fun backspaceAfterEqualsKeepsMinusUntilSecondBackspace() {
        val vm = newVm()
        vm.type("2-7=")
        assertEquals("−5", vm.state.value.formattedExpression)
        val minus = vm.state.value.tokens.first()
        vm.onBackspace()
        assertFalse(vm.state.value.justEvaluated)
        assertNull(vm.state.value.previousExpression)
        assertEquals("−", vm.state.value.formattedExpression)
        assertSame(minus, vm.state.value.tokens.single())
        vm.onBackspace()
        assertTrue(vm.state.value.isEmpty)
        assertEquals("", vm.state.value.formattedExpression)
    }

    @Test
    fun backspaceAfterEqualsClearsScientificNotationResult() {
        val vm = newVm()
        vm.type("10000000*10000000=")
        assertTrue("×10" in vm.state.value.formattedExpression)
        vm.onBackspace()
        assertTrue(vm.state.value.isEmpty)
        assertNull(vm.state.value.previousExpression)
        assertFalse(vm.state.value.justEvaluated)
    }

    @Test
    fun backspaceAfterEqualsClearsOverflowErrorState() {
        val vm = newVm()
        vm.type("14*48=")
        repeat(58) { vm.onEquals() }
        assertTrue(vm.state.value.justEvaluated)
        assertEquals(EvalOutcome.Error(EvalErrorReason.TOO_LARGE), vm.state.value.previewOutcome)

        vm.onBackspace()
        assertTrue(vm.state.value.isEmpty)
        assertEquals(EvalOutcome.Empty, vm.state.value.previewOutcome)
        assertNull(vm.state.value.previousExpression)
        assertFalse(vm.state.value.justEvaluated)
    }

    @Test
    fun longPressClearImmediatelyClearsEvaluatedResult() {
        val vm = newVm()
        vm.type("1123+451=")
        assertEquals("1\u202F574", vm.state.value.formattedExpression)
        vm.onClear()
        assertTrue(vm.state.value.isEmpty)
        assertNull(vm.state.value.previousExpression)
        assertFalse(vm.state.value.justEvaluated)
    }

    private fun showDisplay(vm: CalcViewModel) {
        composeRule.setContent {
            val state by vm.state.collectAsState()
            CalcTheme {
                ExpressiveDisplay(
                    state = state,
                    swipeToDelete = true,
                    onHistoryClick = {},
                    onSettingsClick = {},
                    onSwipeDelete = vm::onBackspace,
                    onCopyResult = {},
                    modifier = Modifier.height(268.dp)
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun shortSwipeAfterEqualsDeletesOneDigit() {
        val vm = newVm()
        vm.type("1123+451=")
        showDisplay(vm)
        composeRule.onRoot().performTouchInput {
            // Touch slop plus just over one 46 dp step.
            swipeLeft(startX = centerX, endX = centerX - 68.dp.toPx(), durationMillis = 80)
        }
        composeRule.waitForIdle()

        assertFalse(vm.state.value.justEvaluated)
        assertNull(vm.state.value.previousExpression)
        assertEquals("157", vm.state.value.formattedExpression)
    }

    @Test
    fun continuousSwipeAfterEqualsDeletesAtEachStepBeforeLift() {
        val vm = newVm()
        vm.type("123*123=")
        assertTrue(vm.state.value.justEvaluated)
        showDisplay(vm)
        val display = composeRule.onRoot()
        display.performTouchInput { down(Offset(right - 12.dp.toPx(), centerY)) }
        for ((distance, expected) in listOf(68 to "1512", 45 to "151", 46 to "15")) {
            display.performTouchInput {
                moveBy(Offset(-distance.dp.toPx(), 0f), delayMillis = 64)
            }
            composeRule.waitForIdle()
            assertFalse(vm.state.value.justEvaluated)
            assertEquals(expected, vm.state.value.rawExpression)
        }
        display.performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals("15", vm.state.value.formattedExpression)
    }

    @Test
    @Config(qualifiers = "ru-rRU-w412dp-h915dp-420dpi")
    fun firstBackspaceFrames() {
        val clock = composeRule.mainClock
        clock.autoAdvance = false
        val vm = newVm()
        showDisplay(vm)
        fun sample(input: String, result: String, remaining: String) {
            composeRule.runOnIdle {
                vm.onClear()
                vm.type(input)
            }
            clock.advanceTimeBy(320)
            composeRule.runOnIdle { vm.onEquals() }
            clock.advanceTimeBy(320)
            composeRule.waitForIdle()
            assertTrue(vm.state.value.justEvaluated)
            assertEquals(result, vm.state.value.formattedExpression)
            val prefix = vm.state.value.tokens.dropLast(1)
            composeRule.runOnIdle { vm.onBackspace() }
            clock.advanceTimeByFrame() // Recompose and launch the erase.
            clock.advanceTimeByFrame() // First animation frame, play time zero.
            val origin = clock.currentTime
            for (ms in listOf(0L, 16L, 32L, 60L, 100L, 180L)) {
                val delta = origin + ms - clock.currentTime
                if (delta > 0) clock.advanceTimeBy(delta, ignoreFrameDuration = true)
                composeRule.waitForIdle()
                assertEquals(ms, clock.currentTime - origin)
                composeRule.onRoot().captureRoboImage(
                    filePath = "build/display-frames/post-equals/${vm.state.value.rawExpression}-$ms.png"
                )
            }
            assertEquals(remaining, vm.state.value.formattedExpression)
            assertEquals(prefix, vm.state.value.tokens)
        }
        sample("123*123", "15\u202F129", "1\u202F512")
        sample("2-1012", "−1\u202F010", "−101")
        sample("100+23", "123", "12")
    }

    @Test
    fun displayMotionRemainsSmoothWhenPromotingEvaluatedResultOnBackspace() {
        checkErase("1\u202F574", "157")
        checkErase("15\u202F129", "1\u202F512")
        checkErase("−1\u202F010", "−101")
        checkErase("123", "12")
    }

    private fun checkErase(result: String, remaining: String) {
        val font = DisplayFont()
        val before = font.scene(DisplayContent(result, "$result =", "", false, false, true, 4, 7L))
        val after = font.scene(DisplayContent(remaining, "", "", false, false, false, 5, 7L))
        val motion = DisplayMotion(font, before, after)
        val editing = DisplayMotion(font, font.scene(DisplayContent(result, "", "", false, false, false, 4)), after)

        var historyOpacity = 1f
        var lastVisible = 1f
        var caret = 0f
        for (ms in 0..motion.duration) {
            val sample = motion.at(ms.toFloat())
            assertEquals(editing.at(ms.toFloat()).main.run, sample.main.run)
            assertEquals(before.main.y, sample.main.y)
            assertEquals(before.main.em, sample.main.em)
            assertEquals(1f, sample.main.opacity)
            for ((i, cell) in after.main.run.cells.withIndex()) {
                assertSame(cell.mark, sample.main.run.cells[i].mark)
                assertEquals(1f, sample.main.run.cells[i].visible)
            }
            val trailing = sample.main.run.cells.getOrNull(after.main.run.cells.size)
            if (trailing != null) assertSame(before.main.run.cells.last().mark, trailing.mark)
            val visible = trailing?.visible ?: 0f
            assertTrue(visible <= lastVisible)
            assertTrue(sample.main.caret >= caret)
            if (ms in 16..100) {
                assertTrue(visible > 0f && visible < 1f)
                assertTrue(sample.main.caret > 0f)
            }
            lastVisible = visible
            caret = sample.main.caret
            val opacity = if (sample.upper.run.cells.isEmpty()) 0f else sample.upper.opacity
            assertTrue(opacity <= historyOpacity)
            if (ms in 16..100) assertTrue(opacity > 0f && opacity < 1f)
            historyOpacity = opacity
            assertTrue(sample.main.run.cells.all { it.visible in 0f..1f && it.gap >= 0 })
            assertTrue(sample.main.caret in 0f..1f)
        }
        assertEquals(after, motion.at(motion.duration.toFloat()))
    }

    @Test
    fun interruptedEraseKeepsVisibleCellsButFreshInputStartsOver() {
        val font = DisplayFont()
        val before = font.scene(DisplayContent("123", "100 + 23 =", "", false, false, true, 4, 7L))
        val after = font.scene(DisplayContent("12", "", "", false, false, false, 5, 7L))
        val mid = DisplayMotion(font, before, after).at(32f)
        val next = font.scene(DisplayContent("1", "", "", false, false, false, 6, 7L))
        val second = DisplayMotion(font, mid, next)
        assertEquals(mid.main.run, second.at(0f).main.run)
        assertEquals(mid.upper.opacity, second.at(0f).upper.opacity)
        assertTrue(second.at(16f).upper.opacity < mid.upper.opacity)
        assertEquals(1f, second.at(16f).main.run.cells.first().visible)
        val fresh = font.scene(DisplayContent("1", "", "", false, false, false, 5, 11L))
        assertTrue(DisplayMotion(font, before, fresh).at(0f).main.run.cells.isEmpty())
    }
}
