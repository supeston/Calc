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
import dev.teffun.calc.ui.components.GlyphFocus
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
    @Test fun opticalHandoffHasOnlySoftOverlap() {
        assertEquals(1f, GlyphFocus(0f).outgoing)
        assertEquals(0f, GlyphFocus(0f).incoming)
        assertEquals(0f, GlyphFocus(1f).outgoing)
        assertEquals(1f, GlyphFocus(1f).incoming)
        var last = GlyphFocus(0f)
        for (i in 1..1000) {
            val focus = GlyphFocus(i / 1000f)
            assertTrue(focus.outgoing in 0f..last.outgoing)
            assertTrue(focus.incoming in last.incoming..1f)
            if (i <= 320) assertEquals(0f, focus.incoming)
            if (i >= 420) assertEquals(0f, focus.outgoing)
            if (i in 321..419) {
                assertTrue(focus.outgoing < 0.15f && focus.incoming < 0.15f)
            }
            assertTrue(focus.incoming + focus.outgoing > 0f)
            last = focus
        }
    }

    @Test fun interruptedFocusDoesNotBringBackSharpContours() {
        val font = DisplayFont()
        fun result(text: String) = font.scene(DisplayContent(text, "", "", false, false, true, 0))
        val first = DisplayMotion(font, result("140"), result("142"))
        val interrupted = first.at(32f)
        val level = interrupted.main.run.cells.last().focus!!.outgoing
        val next = DisplayMotion(font, interrupted, result("152"), rapid = true)
        for (ms in 1 until next.duration) {
            val cells = next.at(ms.toFloat()).main.run.cells
            val continued = cells.last().focus!!
            assertTrue(continued.outgoing <= level)
            assertTrue(minOf(continued.outgoing, continued.incoming) < 0.15f)
            assertEquals(null, cells.first().focus)
        }
        val replace = DisplayMotion(font, interrupted, result("144"), rapid = true)
        assertTrue(replace.at(1f).main.run.cells.last().focus!!.outgoing <= level)
    }

    @Test fun placeValuesAndHistorySurviveRepeatedEquals() {
        val font = DisplayFont()
        fun result(text: String, history: String) =
            font.scene(DisplayContent(text, history, "", false, false, true, 0))
        for (suffix in listOf(" + 5 =", " − 12 =", " × 48 =", " ÷ 2 =", " − 15% =")) {
            val before = result("1 574", "1 569$suffix")
            val after = result("1 579", "1 574$suffix")
            val motion = DisplayMotion(font, before, after)
            assertEquals(180, motion.duration)
            for (ms in 1 until motion.duration) {
                val frame = motion.at(ms.toFloat())
                assertEquals(before.main.y, frame.main.y)
                assertEquals(before.main.em, frame.main.em)
                assertEquals(0f, frame.main.caret)
                assertEquals(before.main.run.cells.take(3), frame.main.run.cells.take(3))
                assertEquals(before.upper.run.cells.drop(4), frame.upper.run.cells.drop(4))
                val last = frame.main.run.cells.last()
                assertEquals("4", last.previous?.text)
                assertEquals("9", last.mark.text)
                assertEquals(GlyphFocus(ms / 180f), last.focus)
                assertEquals(last.focus, frame.upper.run.cells[3].focus)
                assertEquals(before.upper.y, frame.upper.y)
            }
            val rapid = DisplayMotion(font, before, after, rapid = true)
            assertEquals(104, rapid.duration)
            for (ms in 1 until rapid.duration) {
                val frame = rapid.at(ms.toFloat())
                val cells = frame.main.run.cells + frame.upper.run.cells
                assertEquals(3, cells.count { it.focus != null })
                for (cell in cells) {
                    if (cell.previous == null) assertEquals(null, cell.focus)
                    else assertEquals(GlyphFocus(ms / 104f), cell.focus)
                }
            }
            assertEquals(after, rapid.at(104f))
        }
        val from = result("−12,34", "")
        val to = result("112,31", "")
        val decimal = DisplayMotion(font, from, to).at(60f).main.run.cells
        assertEquals(from.main.run.cells.drop(1).dropLast(1), decimal.drop(2).dropLast(1))
        assertEquals(GlyphFocus(60f / 180f), decimal.last().focus)
        assertEquals(font.mark('4').advance, font.mark('1').advance)
        val grow = DisplayMotion(font, result("120", ""), result("1 200", "")).at(60f)
        assertTrue(grow.main.run.cells.take(3).all { it.previous == null && it.visible == 1f })
        assertTrue(grow.main.run.cells.last().visible in 0.01f..0.99f)
    }

    @Test fun scientificSlotsAreSeparateFromTheMantissaAndTheOperator() {
        val font = DisplayFont()
        fun result(exp: String) = font.scene(DisplayContent(
            "1.575317×10$exp", "1.575317×10$exp × 1 000 =", "", false, true, true, 0
        ))
        for ((i, digit) in "⁰¹²³⁴⁵⁶⁷⁸⁹".withIndex()) {
            assertEquals(i.toString(), font.mark(digit).glyph)
            assertEquals(font.mark('⁹').advance, font.mark(digit).advance)
            assertEquals(font.mark('⁹').baseline, font.mark(digit).baseline)
        }
        val before = result("⁹¹")
        val after = result("⁹⁴")
        val motion = DisplayMotion(font, before, after)
        for (ms in 1 until motion.duration) {
            val frame = motion.at(ms.toFloat())
            assertEquals(1f, frame.main.approx)
            for (line in listOf(frame.main, frame.upper)) {
                val changed = line.run.cells.single { it.previous != null }
                assertEquals("¹", changed.previous?.text)
                assertEquals("⁴", changed.mark.text)
                assertTrue(line.run.cells.all { it.visible == 1f })
            }
        }
        val plain = font.scene(DisplayContent("123", "", "", false, false, true, 0))
        val boundary = DisplayMotion(font, plain, before).at(40f).main
        assertEquals(plain.main.run, boundary.outgoing?.run)
        assertEquals(before.main.run, boundary.run)
    }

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
        assertEquals("0.33", vm.state.value.formattedExpression)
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
