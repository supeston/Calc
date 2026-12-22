package dev.teffun.calc

import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.engine.AnswerForm
import dev.teffun.calc.engine.AnswerFormats
import dev.teffun.calc.engine.ClipboardText
import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.engine.RoundingOption
import dev.teffun.calc.ui.components.stepText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class AnswerFormatsTest {
    private fun formats(raw: String, separator: DecimalSeparator = DecimalSeparator.DOT) =
        AnswerFormats.forValue(ExpressionEngine.evaluateForCommit(raw, separator, false,
            RoundingOption.SMART).first as EvalOutcome.Value, separator, false) { "остаток $it" }

    @Test fun signedBinaryRepeatRetainsPrecedenceAndUnarySigns() {
        for ((raw, expected) in mapOf("2×−3" to "18", "12÷−2" to "3", "2×(−3)" to "18", "5+−3" to "−1",
            "5−−3" to "11", "1+2×−3" to "15", "−5×−2" to "−20")) {
            val (out, operation) = ExpressionEngine.evaluateForCommit(raw, DecimalSeparator.DOT,
                false, RoundingOption.SMART)
            val next = ExpressionEngine.applyRepeat((out as EvalOutcome.Value).value, operation!!,
                DecimalSeparator.DOT, false, RoundingOption.SMART)
            assertEquals(raw, expected, (next as EvalOutcome.Value).formatted)
        }
    }

    @Test fun fractionsAndRemainderWithoutPeriodicNotation() {
        assertEquals(listOf("0.33", "1/3", "0.3333333333"),
            formats("1÷3")!!.forms.map { it.text })
        assertEquals(listOf("3.33", "3 1/3", "10/3", "3 остаток 1", "3.3333333333"),
            formats("10÷3")!!.forms.map { it.text })
        assertEquals(listOf("0.375", "3/8"), formats("3÷8")!!.forms.map { it.text })
        assertEquals("3/8", formats("3÷8")!!.hint)
        assertEquals(listOf("3.4", "3 2/5", "17/5", "3 остаток 2"),
            formats("17÷5")!!.forms.map { it.text })
        assertEquals("3 остаток 2", formats("17÷5")!!.hint)
        assertEquals("3 остаток 4", formats("34÷10")!!.hint)
        assertTrue(formats("20007÷10003")!!.forms.any { it.text == "2 остаток 1" })
        assertEquals("−3 1/3", formats("−10÷3")!!.forms[1].text)
        assertEquals("−1/12", formats("−1÷12", DecimalSeparator.COMMA)!!.forms[1].text)
        assertEquals("1/15", formats("1÷15")!!.forms[1].text)
        assertEquals("1/7", formats("1÷7")!!.forms[1].text)
        assertNull(formats("20÷5"))
        assertNull(formats("1÷10000"))
    }

    @Test fun groupedMixedNumbersKeepCleanClipboardTextAndLinearFractions() {
        for ((raw, whole, numerator, denominator) in listOf(
            listOf("12480.347", "12 480", "347", "1000"),
            listOf("−1234567890123.2462", "−1 234 567 890 123", "1231", "5000")
        )) {
            val outcome = ExpressionEngine.evaluateForCommit(raw, DecimalSeparator.DOT, true,
                RoundingOption.SMART).first as EvalOutcome.Value
            val forms = AnswerFormats.forValue(outcome, DecimalSeparator.DOT, true) { "остаток $it" }!!.forms
            assertEquals(AnswerForm.Mixed(whole, numerator, denominator), forms[1])
            assertEquals("${raw.substringBefore('.').replace('−', '-')} $numerator/$denominator",
                ClipboardText.plain(forms[1].text))
            assertTrue(forms[2] is AnswerForm.Linear)
        }
        assertTrue(formats("1÷3")!!.forms[1] is AnswerForm.Linear)
        assertTrue(formats("10÷3")!!.forms[2] is AnswerForm.Linear)
    }

    @Test fun fractionsRequireExactPrecisionAndBoundedDenominators() {
        assertEquals("1/9999", formats("1÷9999")!!.forms.single { '/' in it.text }.text)
        assertNull(AnswerFormats.fraction(BigDecimal("0.3333333333333333333333")))
        assertNull(AnswerFormats.fraction(BigDecimal("0.3333333333333333333333333333333332")))
        assertNull(AnswerFormats.fraction(BigDecimal("0.00009999000099990000999900009999")))
        for (denominator in 2..500) {
            val answer = formats("1÷$denominator")!!
            assertFalse(answer.forms.any { '(' in it.text || ')' in it.text })
            assertTrue("1/$denominator", answer.forms.any { it.text == "1/$denominator" })
            assertFalse(answer.forms.any { it.text.length > 26 })
        }
    }

    @Test fun parserRecordsRelativeAndOrdinaryPercentagesInEvaluationOrder() {
        fun steps(raw: String) = ExpressionEngine.steps(raw).map { stepText(it, CalcSettings(thousandsGrouping = false)) }
        assertEquals(listOf("3.5 − 1.2 = 2.3", "2.3 × 8 = 18.4", "4% = 0.04",
            "18.4 ÷ 0.04 = 460", "12480 + 460 = 12940"), steps("12480+(3.5−1.2)×8÷4%"))
        assertEquals(listOf("20% = 0.2", "30% = 0.3", "0.2 × 0.3 = 0.06",
            "0.2 + 0.06 = 0.26"), steps("20%+30%"))
        assertEquals("0.5 + 0.25 = 0.75", steps("50%+50%").last())
        assertEquals("−30", formats("200−15%")!!.delta)
        assertEquals("+30", formats("200+15%")!!.delta)
        assertNull(formats("200×15%"))
        assertNull(formats("2×(200−15%)"))
        assertTrue(steps("2÷0").isEmpty())
        assertTrue(steps("2×)").isEmpty())
        assertEquals("2 × 7 = 14", steps("2(3+4").last())
    }

    @Test fun clipboardCleansTypographyAndRejectsAmbiguousText() {
        assertEquals("-1250", ClipboardText.plain("−1 250"))
        assertEquals("-1250,5", ClipboardText.plain("−1 250,5"))
        assertEquals("-0.000000001", ClipboardText.plain("−1×10⁻⁹"))
        assertEquals("1/3", ClipboardText.plain("1/3"))
        assertEquals("3 1/3", ClipboardText.plain("3 1/3"))
        assertEquals("6490−25%", ClipboardText.normalize("6 490 ₽ - 25% = ?"))
        assertEquals("−3.5×(2+1)÷4", ClipboardText.normalize("= -3,5 * (2 + 1) / 4 ?"))
        assertEquals("−10÷3", ClipboardText.normalize("-3 1/3"))
        assertEquals("1÷12", ClipboardText.normalize("0.08(3)"))
        assertEquals("−0.001", ClipboardText.normalize("-1e-3"))
        for (input in listOf("https://1", "1=2", "6÷)", "", "1,2,3", "3".repeat(65),
            "1e999999", "2 / 3 руб.")) {
            assertNull(input, ClipboardText.normalize(input))
        }
    }
}
