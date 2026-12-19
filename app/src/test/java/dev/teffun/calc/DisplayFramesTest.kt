package dev.teffun.calc

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h780dp-420dpi")
    fun compact() = exercise(360)

    private fun exercise(width: Int) {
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
        fun sample(name: String, times: List<Long> = listOf(0, 40, 80, 140, 250, 320)) {
            val origin = clock.currentTime
            for (time in times) {
                val remaining = origin + time - clock.currentTime
                if (remaining > 0) clock.advanceTimeBy(remaining)
                val elapsed = clock.currentTime - origin
                rule.waitForIdle()
                rule.onRoot().captureRoboImage(filePath = "build/display-frames/$width/$name-$elapsed.png")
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
