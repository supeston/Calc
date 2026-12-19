package dev.teffun.calc

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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
        assertEquals("0.3333333333", vm.state.value.formattedExpression)

        vm.onBackspace()
        assertFalse(vm.state.value.justEvaluated)
        assertFalse(vm.state.value.lastRoundedFlag)
        assertNull(vm.state.value.previousExpression)
        assertEquals("0.333333333", vm.state.value.formattedExpression)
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

    @Test
    fun swipeLeftOnDisplayAfterEqualsRemovesOnlyLastDigit() {
        val vm = newVm()
        vm.type("1123+451=")
        assertEquals("1\u202F574", vm.state.value.formattedExpression)

        composeRule.setContent {
            val state by vm.state.collectAsState()
            CalcTheme {
                ExpressiveDisplay(
                    state = state,
                    swipeToDelete = true,
                    onHistoryClick = {},
                    onSettingsClick = {},
                    onSwipeDelete = vm::onBackspace,
                    onCopyResult = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().performTouchInput { swipeLeft() }
        composeRule.waitForIdle()

        assertFalse(vm.state.value.justEvaluated)
        assertNull(vm.state.value.previousExpression)
        assertEquals("157", vm.state.value.formattedExpression)

        composeRule.onRoot().performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertEquals("15", vm.state.value.formattedExpression)
    }

    @Test
    fun displayMotionRemainsSmoothWhenPromotingEvaluatedResultOnBackspace() {
        val font = DisplayFont()
        val before = font.scene(DisplayContent("1\u202F574", "1\u202F123 + 451 =", "", false, false, true, 4))
        val after = font.scene(DisplayContent("157", "", "", false, false, false, 5))
        val motion = DisplayMotion(font, before, after)

        for (ms in 0..motion.duration step 8) {
            val sample = motion.at(ms.toFloat())
            assertTrue(sample.main.run.cells.all { it.visible in 0f..1f && it.gap >= 0 })
            assertTrue(sample.main.caret in 0f..1f)
        }
        assertEquals(after, motion.at(motion.duration.toFloat()))
    }
}
