package dev.teffun.calc

import android.graphics.Bitmap
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.ui.CalcViewModel
import dev.teffun.calc.ui.components.ExpressiveDisplay
import dev.teffun.calc.ui.theme.CalcTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "ru-rRU-w412dp-h915dp-420dpi")
class DisplayFramesTest {
    @get:Rule val rule = createComposeRule()

    @Test fun standard() = exercise(412)

    @Test fun transitions() = exercise(412, transitions = true)

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h780dp-420dpi")
    fun compact() = exercise(360)

    @Test fun highPowers() {
        val clock = rule.mainClock
        clock.autoAdvance = false
        val model = CalcViewModel(ApplicationProvider.getApplicationContext())
        "1575317".forEach(model::onDigit)
        model.onOperator('×')
        "10".forEach(model::onDigit)
        repeat(84) { model.onEquals() }
        var state by mutableStateOf(model.state.value)
        rule.setContent {
            CalcTheme {
                ExpressiveDisplay(state, true, {}, {}, model::onBackspace, {}, Modifier.height(268.dp))
            }
        }
        clock.advanceTimeByFrame()
        val digits = mutableListOf<Bitmap>()
        for (power in 90..99) {
            rule.runOnIdle {
                if (power == 99) {
                    model.onOperator('÷')
                    "10".forEach(model::onDigit)
                }
                model.onEquals()
                state = model.state.value
            }
            rule.waitForIdle()
            clock.advanceTimeByFrame()
            clock.advanceTimeByFrame()
            clock.advanceTimeBy(320)
            rule.waitForIdle()
            val exponent = "⁹" + "⁰¹²³⁴⁵⁶⁷⁸⁹"[power - 90]
            val op = if (power == 99) "÷" else "×"
            assertEquals("1.575317×10$exponent $op 10 =", state.previousExpression)
            rule.onRoot().captureRoboImage(filePath = "build/display-frames/powers/$power.png")
            // At 420dpi the two raised digits occupy x=852..884 on the history baseline.
            val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
            val tens = Bitmap.createBitmap(bitmap, 853, 230, 14, 27)
            val units = Bitmap.createBitmap(bitmap, 869, 230, 14, 27)
            if (power == 90) digits.add(tens)
            assertTrue("tens changed at $power", digits.first().sameAs(tens))
            assertTrue("repeated units at $power", digits.drop(1).none { it.sameAs(units) })
            digits.add(units)
        }
    }

    private fun exercise(width: Int, transitions: Boolean = false) {
        val clock = rule.mainClock
        clock.autoAdvance = false
        val model = CalcViewModel(ApplicationProvider.getApplicationContext())
        var state by mutableStateOf(model.state.value)
        rule.setContent {
            CalcTheme {
                ExpressiveDisplay(state, true, {}, {}, model::onBackspace, {}, Modifier.height(268.dp))
            }
        }
        clock.advanceTimeByFrame()
        val timesToCheck = if (transitions) listOf(0L, 40, 75, 80, 120, 140, 190, 240)
            else listOf(0L, 40, 80, 140, 240, 250, 320)
        fun sample(name: String, times: List<Long> = timesToCheck, still: Boolean = false) {
            val origin = clock.currentTime
            var first: Bitmap? = null
            var settled: Bitmap? = null
            val focusCase = name in listOf("partial", "focusTwo", "power64", "power91", "power94", "swap0")
            for (time in times) {
                val remaining = origin + time - clock.currentTime
                if (remaining > 0) clock.advanceTimeBy(remaining, ignoreFrameDuration = true)
                val elapsed = clock.currentTime - origin
                assertEquals(time, elapsed)
                rule.waitForIdle()
                rule.onRoot().captureRoboImage(filePath = "build/display-frames/$width/$name-$elapsed.png")
                if (still) {
                    val image = rule.onRoot().captureToImage().asAndroidBitmap()
                    val primary = Bitmap.createBitmap(image, 54, 305, image.width - 133, 218)
                    if (first == null) first = primary
                    assertTrue("$name moved at $time", primary.sameAs(first))
                }
                if (focusCase) {
                    val image = rule.onRoot().captureToImage().asAndroidBitmap()
                    // At 412dp / 420dpi exclude the changing slot and its blur halo.
                    val right = if (name.startsWith("power")) 950 else 905
                    val locked = Bitmap.createBitmap(image, 54, 305, right - 54, 218)
                    if (first == null) first = locked
                    assertTrue("$name shifted at $time", locked.sameAs(first))
                    if (time == 190L) settled = image
                    if (time == 240L) assertTrue("$name did not settle by 190ms", image.sameAs(settled))
                }
            }
        }
        fun update(action: CalcViewModel.() -> Unit) {
            rule.runOnIdle {
                model.action()
                state = model.state.value
            }
            rule.waitForIdle()
            clock.advanceTimeByFrame()
            clock.advanceTimeByFrame()
        }
        fun settle(action: CalcViewModel.() -> Unit) {
            update(action)
            clock.advanceTimeBy(340)
            rule.waitForIdle()
        }

        if (transitions) {
            fun CalcViewModel.type(input: String) = input.forEach {
                when (it) {
                    in '0'..'9' -> onDigit(it)
                    '.' -> onDecimal()
                    '(', ')' -> onParen(it)
                    '%' -> onPercent()
                    '=' -> onEquals()
                    else -> onOperator(it)
                }
            }
            fun runCase(name: String, before: String, input: String, still: Boolean = false) {
                settle { onClear(); type(before) }
                update { type(input) }
                sample(name, still = still)
            }
            runCase("plain", "42", "=", true)
            for ((i, op) in listOf("", "+0", "−0", "×1", "÷1").withIndex()) {
                if (op.isNotEmpty()) runCase("first$i", "42$op", "=")
                update { onEquals() }
                sample("noop$i", still = true)
            }
            settle { onClear(); type("14×48"); repeat(58) { onEquals() } }
            update { onEquals() }
            assertTrue(state.previewOutcome is EvalOutcome.Error)
            sample("overflow", still = true)
            runCase("promote", "14×48", "=")
            runCase("partial", "1569+5=", "=")
            runCase("focusTwo", "138+2=", "=")
            runCase("minus", "1598−12=", "=")
            runCase("grow", "12×10=", "=")
            runCase("shrink", "12000÷10=", "=")
            runCase("negative", "5−8", "=")
            runCase("flip", "13−8=", "=")
            runCase("positive", "−13+10=", "=")
            runCase("percent", "200−15", "%")
            update { onEquals() }
            sample("percentSolve")
            runCase("percentProduct", "200×15", "%")
            runCase("percentOnly", "50%", "=")
            update { onEquals() }
            sample("percentAgain", still = true)
            runCase("percentSubtract", "100−20%", "=")
            runCase("approx", "1÷", "3")
            runCase("editPreview", "1574+5", "0")
            runCase("enter", "12", "+")
            for ((i, op) in "−×÷".withIndex()) {
                update { onOperator(op) }
                sample("swap$i")
            }
            for ((i, op) in "+−×÷%".withIndex()) runCase("resume$i", "14×48=", op.toString())
            update { onEquals() }
            clock.advanceTimeBy(300)
            update { onBackspace() }
            sample("backspace")
            for ((i, ch) in "6.(".withIndex()) runCase("fresh$i", "14×48=", ch.toString())
            runCase("paren", "(12+3", ")")
            update { onBackspace() }
            sample("unparen")
            runCase("fold", "9".repeat(24), "9")
            update { onBackspace() }
            sample("unfold")
            runCase("scale", "123456789", "0")
            runCase("toSci", "184499573604.5×10=", "=")
            runCase("fromSci", "184499573604500÷10=", "=")
            settle { onClear(); type("15.753174×1000"); repeat(21) { onEquals() } }
            assertEquals("1.575317×10⁶⁴", state.formattedExpression)
            for (power in 64..97 step 3) {
                update { onEquals() }
                if (power in listOf(64, 91, 94)) sample("power$power")
                else clock.advanceTimeBy(300)
            }
            update { onClear() }
            sample("clearAll")
            settle { type("14×48=") }
            val entry = state.history.first()
            settle { type("86+7=") }
            update { onRestoreHistory(entry, true) }
            sample("restore")
            update { onRestoreHistory(entry, false) }
            sample("restoreExpression")
            settle { onClear(); type("14×48=") }
            repeat(5) {
                update { onEquals() }
                sample("burst$it", listOf(0, 40, 80))
            }
            update { onEquals() }
            sample("burstEnd")
            return
        }

        sample("idle", listOf(0, 740, 960, 1250, 1460))
        update { onDigit('1') }
        sample("digit")
        update { onBackspace() }
        sample("last")
        settle { onDigit('1') }
        settle { onDigit('4') }
        update { onOperator('×') }
        sample("operator", listOf(0, 40, 80, 140, 250, 750, 950, 1250))
        update { onOperator('+') }
        sample("swap")
        settle { onOperator('×'); onDigit('4'); onDigit('8') }
        assertEquals("672", (state.previewOutcome as EvalOutcome.Value).formatted)
        update { onEquals() }
        sample("solve")
        assertEquals("14 × 48 =", state.previousExpression)
        update { onEquals() }
        assertEquals("672 × 48 =", state.previousExpression)
        sample("repeat")
        repeat(6) { index ->
            update { onEquals() }
            sample("spam$index", listOf(0, 40))
        }
        update { onEquals() }
        sample("huge")
        repeat(3) { index ->
            update { onEquals() }
            sample("scientific$index", listOf(0, 40, 80, 160))
        }
        assertTrue(state.formattedExpression.contains("×10"))
        assertTrue(state.lastRoundedFlag)
        update { onClear() }
        sample("clear")
        settle { repeat(6) { onDigit('4') } }
        update { onDigit('4') }
        sample("group")
        update { onBackspace() }
        sample("erase")
        update { onBackspace() }
        clock.advanceTimeBy(32)
        update { onDigit('7') }
        sample("reverse")
        settle { onClear(); onDigit('1'); onOperator('÷'); onDigit('3') }
        update { onEquals() }
        sample("third")
        settle { onClear(); repeat(24) { onDigit('9') } }
        update { onDigit('9') }
        sample("wrap", listOf(0, 32, 64, 112, 192))
        settle { repeat(39) { onDigit('9') } }
        sample("long", listOf(0))
        update { onEquals() }
        assertTrue(state.lastRoundedFlag)
        sample("longResult", listOf(0, 80, 320))
        settle { onClear(); onDigit('2'); onOperator('÷'); onDigit('0') }
        sample("error", listOf(0))
        settle { onClear(); onDigit('1'); onOperator('+'); onDigit('2') }
        update { onEquals() }
        clock.advanceTimeBy(48)
        update { onEquals() }
        sample("interrupt")
        settle { onClear(); onDigit('1'); onOperator('÷'); onDigit('7') }
        update { onEquals() }
        clock.advanceTimeBy(48)
        update { onOperator('×') }
        sample("continue")
        settle { onClear(); repeat(16) { onDigit('4'); onOperator('+'); onDigit('7'); onOperator('×') } }
        sample("many", listOf(0))
        update { onEquals() }
        assertTrue(state.previousExpression!!.endsWith("7 ="))
        sample("manySolve", listOf(0, 16, 32, 48, 64, 80, 144, 320))
        settle { onClear(); repeat(16) { onDigit('4'); onOperator('+'); onDigit('7'); onOperator('×') } }
        update { onClear() }
        sample("clearLong", listOf(0, 48, 96, 160))
        settle { onOperator('−'); onDigit('1'); onOperator('÷'); onDigit('3'); repeat(10) { onDigit('0') } }
        update { onEquals() }
        sample("tiny", listOf(0, 48, 80, 144, 320))
    }
}
