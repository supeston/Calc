package dev.teffun.calc

import android.app.Application
import android.view.View
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import java.io.File
import org.robolectric.Shadows.shadowOf
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.data.HapticChannel
import dev.teffun.calc.data.HapticScope
import dev.teffun.calc.data.HistoryEntry
import dev.teffun.calc.data.SettingsStore
import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.engine.RoundingOption
import dev.teffun.calc.haptics.HapticEngine
import dev.teffun.calc.haptics.HapticRole
import org.junit.Rule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class EditingTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    @get:Rule val storage = TestStorage()
    private fun vm(text: String) = storage.model(app).apply { assertTrue(onPaste(text)) }

    @Test fun roundTripDiskSettingsHistoryAndChain() {
        val vm = vm("1/3")
        vm.onEquals()
        val entry = vm.state.value.history.first()
        assertEquals("0." + "3".repeat(34), entry.exactValue)
        val legacy = HistoryEntry(2L, "1 ÷ 3", "0.33", true, 0L)
        val prefs = CalcSettings(hapticScope = HapticScope.OPERATORS, hapticChannel = HapticChannel.SYSTEM,
            hapticStrength = 0.5f, decimalSeparator = DecimalSeparator.COMMA, roundingOption = RoundingOption.EIGHT,
            thousandsGrouping = false, swipeToDelete = false, liveAnswers = false,
            showSteps = false, numberScrubbing = false)
        val file = File(app.filesDir, "round-trip.preferences_pb")
        suspend fun <T> withStore(block: suspend (SettingsStore) -> T): T {
            val job = SupervisorJob()
            val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
            return try {
                block(SettingsStore(store))
            } finally {
                job.cancelAndJoin()
            }
        }
        val history = runBlocking {
            withTimeout(10000) {
                withStore { store ->
                    store.updateSettings { prefs }
                    store.saveHistory(listOf(entry, legacy))
                }
                assertTrue(file.isFile)
                withStore { reopened ->
                    assertEquals(prefs, reopened.settingsFlow.first())
                    reopened.historyFlow.first()
                }
            }
        }
        assertEquals(listOf(entry, legacy), history)
        for (item in history) {
            vm.onRestoreHistory(item, true)
            assertEquals(entry.exactValue, vm.state.value.rawExpression)
            vm.onOperator('×')
            vm.onDigit('3')
            vm.onEquals()
            assertEquals("1", vm.state.value.formattedExpression)
            assertEquals("(1 ÷ 3) × 3 =", vm.state.value.previousExpression)
        }
    }

    @Test fun exactPrefixSurvivesSuffixEditsAndUndo() {
        val vm = vm("1/3")
        vm.onEquals()
        vm.onCycleAnswer()
        assertEquals("1/3", vm.state.value.answer?.text)
        vm.onOperator('×')
        vm.onDigit('5')
        assertEquals("0.33 × 5", vm.state.value.formattedExpression)
        vm.onBackspace()
        vm.onDigit('3')
        assertEquals("1", (vm.state.value.previewOutcome as EvalOutcome.Value).formatted)
        vm.onMoveCursor(2)
        vm.onDigit('4')
        assertEquals("0.433×3", vm.state.value.rawExpression)
        assertNull(vm.state.value.resultPrefix)
        assertTrue(vm.onUndo())
        assertEquals(2, vm.state.value.cursor)
        vm.onEquals()
        assertEquals("1", vm.state.value.formattedExpression)
    }

    @Test fun clearDeleteUndoAndRepeatDoNotRestoreOldPreferences() {
        val vm = vm("2*-3")
        vm.onEquals()
        vm.onClear()
        vm.setSwipeToDelete(false)
        assertTrue(vm.onUndo())
        assertFalse(vm.state.value.settings.swipeToDelete)
        vm.onEquals()
        assertEquals("18", vm.state.value.formattedExpression)
        vm.onBackspace()
        assertEquals("1", vm.state.value.rawExpression)
        vm.onUndo()
        vm.onEquals()
        assertEquals("−54", vm.state.value.formattedExpression)
        vm.onClear()
        assertTrue(vm.onPaste("6 490 ₽ - 25 % = ?"))
        assertFalse(vm.onPaste("3"))
        assertEquals("−1 622.5", vm.state.value.liveAnswer?.delta)
        vm.setLiveAnswers(false)
        assertNull(vm.state.value.liveAnswer)
        vm.setNumberScrubbing(false)
        assertFalse(vm.onScrub(vm.state.value, 0, 1, true))
    }

    @Test fun allKeysUseTheCursorAndValidateBothSides() {
        val vm = vm("1234+2.5")
        vm.onMoveCursor(2)
        vm.onOperator('×')
        assertEquals("12×34+2.5", vm.state.value.rawExpression)
        vm.onOperator('÷')
        assertEquals("12÷34+2.5", vm.state.value.rawExpression)
        vm.onMoveCursor(7)
        vm.onDecimal()
        assertEquals("12÷34+2.5", vm.state.value.rawExpression)
        vm.onMoveCursor(2)
        vm.onPercent()
        assertEquals("12%÷34+2.5", vm.state.value.rawExpression)
        vm.onMoveCursor(0)
        vm.onBackspace()
        vm.onParen('(')
        vm.onMoveCursor(4)
        vm.onParen(')')
        assertEquals("(12%)÷34+2.5", vm.state.value.rawExpression)
        vm.onMoveCursor(2)
        vm.onBackspace()
        assertEquals("(2%)÷34+2.5", vm.state.value.rawExpression)
        vm.onUndo()
        assertEquals("(12%)÷34+2.5", vm.state.value.rawExpression)
    }

    @Test fun scrubCrossesZeroAndCarriesWithoutDrifting() {
        val vm = vm("100+9.9*2")
        val base = vm.state.value
        for ((i, ticks) in listOf(1, 2, 10, -100, 0, 1).withIndex()) {
            assertTrue(vm.onScrub(base, 5, ticks, i == 0))
            val n = (99 + ticks).toBigDecimal().movePointLeft(1).toPlainString().replace('-', '−')
            assertEquals("100+$n×2", vm.state.value.rawExpression)
            assertTrue(vm.state.value.previewOutcome is EvalOutcome.Value)
        }
        assertEquals("120", (vm.state.value.previewOutcome as EvalOutcome.Value).formatted)
        vm.onUndo()
        assertEquals(base.tokens, vm.state.value.tokens)
        val negative = vm("−2×3")
        negative.onScrub(negative.state.value, 1, 4, true)
        assertEquals("2×3", negative.state.value.rawExpression)
    }

    @Test fun percentScrubClampsAtZeroWithoutChangingOperatorOrUndo() {
        for (op in "+−×÷") {
            val vm = vm("130${op}10%")
            val start = vm.state.value
            assertTrue(vm.onScrub(start, 4, -28, true))
            assertEquals("130${op}0%", vm.state.value.rawExpression)
            assertFalse(vm.onScrub(start, 4, -65, false))
            assertTrue(vm.onScrub(start, 4, -9, false))
            assertEquals("130${op}1%", vm.state.value.rawExpression)
            assertTrue(vm.onUndo())
            assertEquals(start.tokens, vm.state.value.tokens)
        }
        val vm = vm("100-0.1%+2")
        assertTrue(vm.onScrub(vm.state.value, 6, -10, true))
        assertEquals("100−0.0%+2", vm.state.value.rawExpression)
    }

    @Test fun allKeysLeaveMixedAndRemainderUsingTheDecimalOperand() {
        val vm = vm("10/3")
        for (index in listOf(1, 3)) for (key in "0123456789.()+−×÷%=⌫C") {
            vm.onEditExpression("10÷3")
            vm.onEquals()
            val decimal = vm.state.value
            repeat(index) { vm.onCycleAnswer() }
            val selected = vm.state.value
            assertEquals(if (index == 1) "3 1/3" else "3 остаток 1", selected.answer?.text)
            assertFalse(vm.onMoveCursor(0))
            assertFalse(vm.onScrub(selected, 0, 3, true))
            when (key) {
                in '0'..'9' -> vm.onDigit(key)
                '.' -> vm.onDecimal()
                '(', ')' -> vm.onParen(key)
                '%' -> vm.onPercent()
                '=' -> vm.onEquals()
                '⌫' -> vm.onBackspace()
                'C' -> vm.onClear()
                else -> vm.onOperator(key)
            }
            val edited = vm.state.value
            assertEquals("key $key", 0, edited.answerIndex)
            when (key) {
                in "+−×÷%" -> {
                    assertEquals(decimal.rawExpression + key, edited.rawExpression)
                    assertEquals(decimal.resultPrefix, edited.resultPrefix)
                    assertEquals("3.33", edited.resultLabel)
                    if (key == '×') {
                        vm.onDigit('3')
                        vm.onEquals()
                        assertEquals("10", vm.state.value.formattedExpression)
                    }
                }
                '=' -> {
                    assertTrue(edited.justEvaluated)
                    assertEquals("1.11", edited.formattedExpression)
                }
                ')' -> {
                    assertTrue(edited.justEvaluated)
                    assertEquals(decimal.rawExpression, edited.rawExpression)
                    assertEquals("3.33", edited.answer?.text)
                }
                '⌫' -> assertEquals("3.3", edited.rawExpression)
                'C' -> assertTrue(edited.isEmpty)
                '.' -> assertEquals("0.", edited.rawExpression)
                else -> assertEquals(key.toString(), edited.rawExpression)
            }
        }
    }

    @Test fun interactionUsesTheTickPrimitiveAtControlStrength() {
        val vibrator = app.getSystemService(VibratorManager::class.java)!!.defaultVibrator
        val shadow = shadowOf(vibrator)
        val tick = VibrationEffect.Composition.PRIMITIVE_TICK
        shadow.setHasVibrator(true)
        shadow.setSupportedPrimitives(listOf(tick))
        HapticEngine(app).trigger(null, CalcSettings(hapticStrength = 0.75f), HapticRole.CONTROL)
        val primitive = shadow.primitiveSegmentsInPrimitiveEffects.single()
        assertEquals(tick, primitive.id)
        assertEquals(0.6f, primitive.scale, 0.001f)
    }

    @Test fun hapticsHonorEveryScopeIncludingInteractionTicks() {
        val engine = HapticEngine(app)
        var ticks = 0
        val view = object : View(app) {
            override fun performHapticFeedback(feedbackConstant: Int): Boolean {
                ticks++
                return true
            }
        }
        for ((scope, count) in mapOf(HapticScope.ALL to 7, HapticScope.OPERATORS to 3,
            HapticScope.EQUALS_ONLY to 1, HapticScope.OFF to 0)) {
            ticks = 0
            for (role in HapticRole.entries) {
                engine.trigger(view, CalcSettings(hapticScope = scope, hapticChannel = HapticChannel.SYSTEM), role)
            }
            assertEquals(scope.name, count, ticks)
        }
    }
}
