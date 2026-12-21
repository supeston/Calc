package dev.teffun.calc.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

data class AnswerForm(val text: String, val approximate: Boolean = false)

data class LiveAnswer(
    val forms: List<AnswerForm>,
    val hint: String,
    val delta: String? = null
)

object AnswerFormats {
    private val maxDenominator = BigInteger.valueOf(9999)
    private val precision = MathContext(34, RoundingMode.HALF_UP)

    fun forValue(
        outcome: EvalOutcome.Value,
        separator: DecimalSeparator,
        grouping: Boolean
    ): LiveAnswer? {
        val value = outcome.value
        val step = outcome.lastStep
        val delta = step?.takeIf { it.relativePercent }?.let {
            val change = if (it.operator == '−') it.right!!.negate() else it.right!!
            if (change.abs() > BigDecimal("1E100") || change.scale() > 10000) return@let null
            val (label, rounded) = ExpressionEngine.formatNumber(change, separator, grouping, RoundingOption.MAX)
            (if (rounded) "≈ " else "") + (if (change.signum() > 0) "+" else "") + label
        }
        val forms = mutableListOf(AnswerForm(outcome.formatted, outcome.isRounded))
        val remainder = step?.takeIf {
            it.operator == '÷' && it.left.signum() > 0 && it.right!!.signum() > 0 &&
                it.left.stripTrailingZeros().scale() <= 0 && it.right.stripTrailingZeros().scale() <= 0 &&
                it.left >= it.right && it.left.precision() <= 34
        }?.let {
            val (q, r) = it.left.toBigInteger().divideAndRemainder(it.right!!.toBigInteger())
            if (r.signum() == 0) null else "$q ост. $r"
        }
        var hint = if (outcome.isRounded) "≈" else remainder
        val fraction = fraction(value.abs())
        if (fraction != null) {
            val (n, d) = fraction
            val (whole, rem) = n.divideAndRemainder(d)
            val sign = if (value.signum() < 0) "−" else ""
            val ratio = "$sign$n/$d"
            val periodic = periodic(whole, rem.toInt(), d.toInt(), separator.char)
            if (periodic != null) forms.add(AnswerForm(sign + periodic))
            if (whole.signum() != 0) forms.add(AnswerForm("$sign$whole $rem/$d"))
            forms.add(AnswerForm(ratio))
            if (hint == null) hint = ratio
        }
        if (remainder != null) forms.add(AnswerForm(remainder))
        if (outcome.isRounded && '×' in outcome.formatted) {
            val expanded = value.round(MathContext(14, RoundingMode.HALF_UP)).stripTrailingZeros()
            val text = ExpressionEngine.formatScientific(expanded, separator)
            if (text != outcome.formatted) forms.add(AnswerForm(text, expanded.compareTo(value) != 0))
        } else if (outcome.isRounded) {
            val expanded = value.setScale(10, RoundingMode.HALF_UP).stripTrailingZeros()
            val extra = if (expanded.signum() != 0 && expanded.subtract(value).abs() <
                outcome.formatted.replace(" ", "").replace('−', '-').replace(',', '.').toBigDecimal().subtract(value).abs()
            ) expanded else value.setScale(18, RoundingMode.HALF_UP).stripTrailingZeros()
            val text = extra.toPlainString().replace('-', '−').replace('.', separator.char)
            if (text != outcome.formatted.replace(" ", "")) {
                forms.add(AnswerForm(text, extra.compareTo(value) != 0))
            }
        }
        if (forms.size == 1 && delta == null) return null
        return (delta ?: hint)?.let { LiveAnswer(forms, it, delta) }
    }

    // Accept a convergent only if division reproduces the engine's full precision.
    internal fun fraction(value: BigDecimal): Pair<BigInteger, BigInteger>? {
        if (value.scale() !in 1..68 || value >= BigDecimal("1E13") ||
            value < BigDecimal("0.0001") || value.stripTrailingZeros().scale() <= 0
        ) return null
        var a = value.unscaledValue()
        var b = BigInteger.TEN.pow(value.scale())
        var p = BigInteger.ONE
        var q = BigInteger.ZERO
        var previousP = BigInteger.ZERO
        var previousQ = BigInteger.ONE
        while (b.signum() != 0) {
            val (k, rest) = a.divideAndRemainder(b)
            val nextQ = k * q + previousQ
            if (nextQ > maxDenominator) break
            val nextP = k * p + previousP
            if (nextQ > BigInteger.ONE &&
                nextP.toBigDecimal().divide(nextQ.toBigDecimal(), precision).compareTo(value) == 0
            ) return nextP to nextQ
            previousP = p
            previousQ = q
            p = nextP
            q = nextQ
            a = b
            b = rest
        }
        return null
    }

    private fun periodic(whole: BigInteger, rem: Int, denominator: Int, separator: Char): String? {
        val seen = mutableMapOf<Int, Int>()
        val tail = StringBuilder()
        var r = rem
        while (r != 0 && tail.length <= 18) {
            val start = seen.put(r, tail.length)
            if (start != null) {
                return "$whole$separator${tail.substring(0, start)}(${tail.substring(start)})"
            }
            tail.append(r * 10 / denominator)
            r = r * 10 % denominator
        }
        return null
    }
}
