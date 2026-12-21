package dev.teffun.calc.engine

import java.math.BigInteger

object ClipboardText {
    private val mixed = Regex("""(−?)([0-9]+) +([0-9]+)÷([0-9]+)""")
    private val recurring = Regex("""(−?)([0-9]+)\.([0-9]*)\(([0-9]+)\)""")
    private val exponent = Regex("""([0-9]+(?:\.[0-9]+)?)[eE]([+−]?[0-9]+)""")

    fun plain(display: String): String {
        val text = display.removePrefix("≈ ").replace(" ", "").replace("\u00a0", "")
        val number = if ('×' in text && text.any { it in "⁰¹²³⁴⁵⁶⁷⁸⁹" }) {
            ExpressionEngine.rawFromDisplay(text)?.replace('.', if (',' in text) ',' else '.') ?: text
        } else text
        return number.replace('−', '-').replace('×', '*').replace('÷', '/')
    }

    fun normalize(source: CharSequence, limit: Int = 64): String? {
        if (source.length > 1024) return null
        val cleaned = source.toString().trim().trimEnd('=', '?', '₽', ' ', '\n', '\r')
            .removePrefix("=").removePrefix("≈").trim()
            .replace('-', '−').replace('*', '×').replace('/', '÷').replace(',', '.')
            .replace(" ", "").replace("\u00a0", "")
        val mixedMatch = mixed.matchEntire(cleaned)
        if (mixedMatch != null) {
            val (sign, whole, part, denominator) = mixedMatch.destructured
            val d = denominator.toBigInteger()
            if (part.toBigInteger() >= d) return null
            return "$sign${whole.toBigInteger() * d + part.toBigInteger()}÷$d".takeIf { it.length <= limit }
        }
        val compact = cleaned.filterNot { it.isWhitespace() || it == '₽' }
        if (compact.length > limit * 2) return null
        recurring.matchEntire(compact)?.let {
            val (sign, whole, prefix, cycle) = it.destructured
            val d = BigInteger.TEN.pow(prefix.length) * (BigInteger.TEN.pow(cycle.length) - BigInteger.ONE)
            val n = (whole + prefix + cycle).toBigInteger() - (whole + prefix).toBigInteger()
            val gcd = n.gcd(d)
            return "$sign${n / gcd}÷${d / gcd}".takeIf { text -> text.length <= limit }
        }
        val expanded = exponent.replace(compact) {
            val power = it.groupValues[2].replace('−', '-').toIntOrNull()
            if (power == null || power !in -limit..limit) it.value
            else it.groupValues[1].toBigDecimal().scaleByPowerOfTen(power).toPlainString()
        }
        val raw = ExpressionEngine.rawFromDisplay(expanded) ?: return null
        if (raw.length > limit || raw.none(Char::isDigit) || raw.last() in "+−×÷(") return null
        val result = ExpressionEngine.evaluateForCommit(raw, DecimalSeparator.DOT, false, RoundingOption.SMART).first
        return raw.takeUnless { result == EvalOutcome.Error(EvalErrorReason.INVALID_EXPRESSION) }
    }
}
