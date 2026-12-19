package dev.teffun.calc

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.EvalErrorReason
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.engine.RawGlyph
import dev.teffun.calc.engine.RoundingOption
import dev.teffun.calc.ui.CalcViewModel
import dev.teffun.calc.ui.components.DisplayContent
import dev.teffun.calc.ui.components.DisplayFont
import dev.teffun.calc.ui.components.DisplayMotion
import dev.teffun.calc.ui.components.scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal

class DisplayFormatTest {
    @Test fun formattingAndScientificRoundTrips() {
        for (sep in DecimalSeparator.entries) for (group in listOf(true, false)) {
            for (rounding in RoundingOption.entries) for (exp in -40..99) {
                val x = BigDecimal("-1.23456789").scaleByPowerOfTen(exp)
                val (label, rounded) = ExpressionEngine.formatNumber(x, sep, group, rounding)
                val restored = ExpressionEngine.rawFromDisplay(label)!!.replace('−', '-').toBigDecimal()
                assertEquals(label, x.compareTo(restored) != 0, rounded)
                assertEquals(exp >= 13 || exp < -8, "×10" in label)
                assertEquals(label, ExpressionEngine.formatNumber(restored, sep, group, rounding).first)
            }
        }
    }

    @Test fun operatorAndGroupBoundaries() {
        for (n in 1..64) {
            val digits = "4".repeat(n)
            for (op in "+−×÷") {
                val raw = "−$digits$op(−1.23456)"
                val glyphs = ExpressionEngine.buildDisplayGlyphs(
                    raw.mapIndexed { i, ch -> RawGlyph(i + 1L, ch) }, DecimalSeparator.COMMA, true
                )
                val grouped = digits.reversed().chunked(3).joinToString("\u202F").reversed()
                assertEquals("−$grouped $op (−1,23456)", glyphs.joinToString("") { it.char.toString() })
                assertEquals(glyphs.size, glyphs.distinctBy { it.id }.size)
            }
        }
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DisplayStressTest {
    @Test fun vmBackspaceAndOperatorSwap() {
        val vm = CalcViewModel(ApplicationProvider.getApplicationContext())
        repeat(5) {
            repeat(64) { i ->
                vm.onDigit('4')
                assertEquals("4".repeat(i + 1), vm.state.value.rawExpression)
                assertEquals(i / 3, vm.state.value.formattedExpression.count { it == '\u202F' })
            }
            vm.onDecimal()
            assertEquals(64, vm.state.value.tokens.size)
            repeat(64) { i ->
                vm.onBackspace()
                assertEquals("4".repeat(63 - i), vm.state.value.rawExpression)
            }
            assertEquals("", vm.state.value.formattedExpression)
            assertEquals(EvalOutcome.Empty, vm.state.value.previewOutcome)
            vm.onDigit('1')
            repeat(50) {
                for (op in "+×÷") {
                    vm.onOperator(op)
                    assertEquals("1 $op", vm.state.value.formattedExpression)
                }
            }
            vm.onClear()
        }
    }

    @Test fun previewEqualsAndRepeatedEqualsShareOneNumber() {
        val vm = CalcViewModel(ApplicationProvider.getApplicationContext())
        vm.onDigit('1'); vm.onDigit('4'); vm.onOperator('×'); vm.onDigit('4'); vm.onDigit('8')
        val first = vm.state.value.previewOutcome as EvalOutcome.Value
        vm.onEquals()
        assertEquals(first.formatted, vm.state.value.formattedExpression)
        assertEquals("14 × 48 =", vm.state.value.previousExpression)
        repeat(57) {
            val before = vm.state.value
            vm.onEquals()
            val state = vm.state.value
            assertEquals(before.formattedExpression + " × 48 =", state.previousExpression)
            val expected = ExpressionEngine.formatNumber(
                state.rawExpression.toBigDecimal(), DecimalSeparator.DOT, true, RoundingOption.SMART
            )
            assertEquals(expected.first, state.formattedExpression)
            assertEquals(expected.second, state.lastRoundedFlag)
            assertTrue(state.formattedExpression.length <= 17)
        }
        val result = vm.state.value
        vm.onEquals()
        assertEquals(EvalOutcome.Error(EvalErrorReason.TOO_LARGE), vm.state.value.previewOutcome)
        assertEquals(result.previousExpression, vm.state.value.previousExpression)
        assertEquals(result.formattedExpression, vm.state.value.formattedExpression)
        val entry = result.history.first()
        vm.onOperator('÷')
        vm.onDigit('2')
        assertEquals(result.formattedExpression + " ÷ 2", vm.state.value.formattedExpression)
        assertTrue(vm.state.value.previewOutcome is EvalOutcome.Value)
        vm.onRestoreHistory(entry, true)
        assertEquals(entry.result, vm.state.value.formattedExpression)
        vm.onBackspace()
        assertTrue(vm.state.value.isEmpty)
        assertFalse(vm.state.value.lastRoundedFlag)
        vm.onDigit('1'); vm.onOperator('÷'); vm.onDigit('3'); vm.onEquals()
        assertEquals("0.3333333333", vm.state.value.formattedExpression)
        assertTrue(vm.state.value.lastRoundedFlag)
        vm.onOperator('×'); vm.onDigit('3'); vm.onEquals()
        assertEquals("1", vm.state.value.formattedExpression)
        assertFalse(vm.state.value.lastRoundedFlag)
    }

    @Test fun interruptedStrokesStayOrdered() {
        val font = DisplayFont()
        fun scene(text: String) = font.scene(DisplayContent(text, "", "", false, false, false, 0))
        var frame = scene("")
        for (n in (1..64) + (63 downTo 0)) {
            val next = scene("4".repeat(n).reversed().chunked(3).joinToString("\u202F").reversed())
            val motion = DisplayMotion(font, frame, next)
            for (ms in 0..240 step 8) {
                val sample = motion.at(ms.toFloat())
                assertTrue(sample.main.run.cells.all { it.visible in 0f..1f && it.gap >= 0 })
                assertTrue(sample.pen in 0f..1f)
                assertEquals(1f, sample.main.caret)
            }
            assertEquals(next, motion.at(240f))
            frame = motion.at(48f)
        }
    }
}
