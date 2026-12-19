package dev.teffun.calc

import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.EvalErrorReason
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.engine.RoundingOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpressionEngineTest {

    @Test
    fun avoidsFloatingPointArtifacts() {
        val out = ExpressionEngine.evaluate(
            "0.1+0.2",
            DecimalSeparator.DOT,
            grouping = true,
            rounding = RoundingOption.SMART
        ) as EvalOutcome.Value
        assertEquals("0.3", out.formatted)
        assertFalse(out.isRounded)
    }

    @Test
    fun smartRoundsThirdsAndRestoresExactOne() {
        val third = ExpressionEngine.evaluate(
            "1÷3",
            DecimalSeparator.DOT,
            grouping = true,
            rounding = RoundingOption.SMART
        ) as EvalOutcome.Value
        assertEquals("0.3333333333", third.formatted)
        assertTrue(third.isRounded)

        val restored = ExpressionEngine.evaluate(
            "(1÷3)×3",
            DecimalSeparator.DOT,
            grouping = true,
            rounding = RoundingOption.SMART
        ) as EvalOutcome.Value
        assertEquals("1", restored.formatted)
        assertFalse(restored.isRounded)
    }

    @Test
    fun handlesSmartPercentages() {
        val addPct = ExpressionEngine.evaluate("200+10%", DecimalSeparator.DOT, false, RoundingOption.SMART) as EvalOutcome.Value
        assertEquals("220", addPct.formatted)

        val subPct = ExpressionEngine.evaluate("200−15%", DecimalSeparator.DOT, false, RoundingOption.SMART) as EvalOutcome.Value
        assertEquals("170", subPct.formatted)

        val mulPct = ExpressionEngine.evaluate("200×10%", DecimalSeparator.DOT, false, RoundingOption.SMART) as EvalOutcome.Value
        assertEquals("20", mulPct.formatted)

        val standalone = ExpressionEngine.evaluate("50%", DecimalSeparator.DOT, false, RoundingOption.SMART) as EvalOutcome.Value
        assertEquals("0.5", standalone.formatted)
    }

    @Test
    fun handlesImplicitMultiplicationAndAutoCloseParens() {
        val r1 = ExpressionEngine.evaluate("2(3+4)", DecimalSeparator.DOT, false, RoundingOption.SMART) as EvalOutcome.Value
        assertEquals("14", r1.formatted)

        val r2 = ExpressionEngine.evaluate("(2+3)(4+5", DecimalSeparator.DOT, false, RoundingOption.SMART) as EvalOutcome.Value
        assertEquals("45", r2.formatted)
    }

    @Test
    fun handlesUnaryMinusAndDivisionByZero() {
        val neg = ExpressionEngine.evaluate("5×−3", DecimalSeparator.DOT, false, RoundingOption.SMART) as EvalOutcome.Value
        assertEquals("−15", neg.formatted)

        val divZero = ExpressionEngine.evaluate("42÷0", DecimalSeparator.DOT, false, RoundingOption.SMART)
        assertTrue(divZero is EvalOutcome.Error)
        assertEquals(EvalErrorReason.DIVIDE_BY_ZERO, (divZero as EvalOutcome.Error).reason)
    }

    @Test
    fun handlesRepeatEquals() {
        val (first, repeatOp) = ExpressionEngine.evaluateForCommit(
            "5+3",
            DecimalSeparator.DOT,
            grouping = false,
            rounding = RoundingOption.SMART
        )
        assertNotNull(repeatOp)
        val v1 = (first as EvalOutcome.Value)
        assertEquals("8", v1.formatted)

        val v2 = ExpressionEngine.applyRepeat(v1.value, repeatOp!!, DecimalSeparator.DOT, false, RoundingOption.SMART) as EvalOutcome.Value
        assertEquals("11", v2.formatted)

        val v3 = ExpressionEngine.applyRepeat(v2.value, repeatOp, DecimalSeparator.DOT, false, RoundingOption.SMART) as EvalOutcome.Value
        assertEquals("14", v3.formatted)
    }

    @Test
    fun formatsCommaAndThousandsGrouping() {
        val out = ExpressionEngine.evaluate(
            "1234567.5+0.25",
            DecimalSeparator.COMMA,
            grouping = true,
            rounding = RoundingOption.TWO
        ) as EvalOutcome.Value
        assertEquals("1\u202F234\u202F567,75", out.formatted)
    }

    @Test
    fun choosesSmartParensCorrectly() {
        assertEquals('(', ExpressionEngine.chooseSmartParen(""))
        assertEquals('(', ExpressionEngine.chooseSmartParen("5+"))
        assertEquals(')', ExpressionEngine.chooseSmartParen("(5+3"))
        assertEquals('(', ExpressionEngine.chooseSmartParen("(5+3)"))
        assertEquals('(', ExpressionEngine.chooseSmartParen("5"))
    }
}
