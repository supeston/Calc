package dev.teffun.calc.engine

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

enum class DecimalSeparator(val char: Char) {
    DOT('.'),
    COMMA(',')
}

enum class RoundingOption(val maxDecimals: Int?) {
    SMART(10),
    TWO(2),
    FOUR(4),
    EIGHT(8),
    MAX(14)
}

enum class EvalErrorReason {
    INVALID_EXPRESSION,
    DIVIDE_BY_ZERO,
    TOO_LARGE,
    INVALID_OPERATION
}

enum class DisplayGlyphKind {
    DIGIT,
    DECIMAL,
    OPERATOR,
    PAREN,
    PERCENT,
    GROUP_SPACE,
    OPERATOR_SPACE
}

data class DisplayGlyph(
    val id: Long,
    val char: Char,
    val kind: DisplayGlyphKind,
    val isTrailingOperator: Boolean = false
)

sealed interface EvalOutcome {
    data object Empty : EvalOutcome
    data class Value(
        val value: BigDecimal,
        val formatted: String,
        val isRounded: Boolean,
        val lastStep: CalculationStep? = null
    ) : EvalOutcome
    data class Error(val reason: EvalErrorReason) : EvalOutcome
}

data class CalculationStep(
    val left: BigDecimal,
    val operator: Char,
    val right: BigDecimal?,
    val result: BigDecimal,
    val relativePercent: Boolean = false
)

data class RepeatOperation(
    val operator: Char,
    val operand: BigDecimal
)

data class EngineSnapshot(
    val glyphs: List<DisplayGlyph>,
    val rawExpression: String,
    val formattedExpression: String,
    val outcome: EvalOutcome,
    val activeTrailingOperator: Char?
)

object ExpressionEngine {
    const val OP_ADD = '+'
    const val OP_SUB = '−'
    const val OP_MUL = '×'
    const val OP_DIV = '÷'
    const val GROUP_SEPARATOR = '\u202F'

    private val INTERNAL_MC = MathContext(34, RoundingMode.HALF_UP)
    private val SCIENTIFIC_HIGH = BigDecimal("1E13")
    private val SCIENTIFIC_LOW = BigDecimal("1E-8")
    private val ZERO = BigDecimal.ZERO
    private val HUNDRED = BigDecimal("100")

    fun isOperator(ch: Char): Boolean = ch == OP_ADD || ch == OP_SUB || ch == OP_MUL || ch == OP_DIV

    fun buildDisplayGlyphs(
        tokens: List<RawGlyph>,
        separator: DecimalSeparator,
        grouping: Boolean
    ): List<DisplayGlyph> {
        val result = ArrayList<DisplayGlyph>(tokens.size + 8)
        var i = 0
        while (i < tokens.size) {
            val token = tokens[i]
            if (token.ch.isDigit()) {
                var end = i
                var hasDecimalBefore = false
                if (i > 0 && tokens[i - 1].ch == '.') hasDecimalBefore = true
                while (end < tokens.size && tokens[end].ch.isDigit()) end++
                val isFraction = hasDecimalBefore
                val len = end - i
                for (offset in 0 until len) {
                    val t = tokens[i + offset]
                    result.add(
                        DisplayGlyph(
                            id = t.id,
                            char = t.ch,
                            kind = DisplayGlyphKind.DIGIT
                        )
                    )
                    val remaining = len - offset - 1
                    if (grouping && !isFraction && remaining > 0 && remaining % 3 == 0 && len >= 4) {
                        val nextId = tokens[i + offset + 1].id
                        result.add(
                            DisplayGlyph(
                                id = -nextId * 3,
                                char = GROUP_SEPARATOR,
                                kind = DisplayGlyphKind.GROUP_SPACE
                            )
                        )
                    }
                }
                i = end
            } else {
                val displayChar = when (token.ch) {
                    '.' -> separator.char
                    else -> token.ch
                }
                val kind = when {
                    token.ch == '.' -> DisplayGlyphKind.DECIMAL
                    isOperator(token.ch) -> DisplayGlyphKind.OPERATOR
                    token.ch == '(' || token.ch == ')' -> DisplayGlyphKind.PAREN
                    token.ch == '%' -> DisplayGlyphKind.PERCENT
                    else -> DisplayGlyphKind.DIGIT
                }
                val isTrailingOp = i == tokens.lastIndex && isOperator(token.ch) && tokens.size > 1
                val prev = tokens.getOrNull(i - 1)?.ch
                val binary = isOperator(token.ch) && prev != null && prev != '(' && !isOperator(prev)
                if (binary) result.add(DisplayGlyph(-token.id * 3 + 1, ' ', DisplayGlyphKind.OPERATOR_SPACE))
                result.add(
                    DisplayGlyph(
                        id = token.id,
                        char = displayChar,
                        kind = kind,
                        isTrailingOperator = isTrailingOp
                    )
                )
                if (binary && !isTrailingOp) {
                    result.add(DisplayGlyph(-token.id * 3 + 2, ' ', DisplayGlyphKind.OPERATOR_SPACE))
                }
                i++
            }
        }
        return result
    }

    fun evaluate(
        expression: String,
        separator: DecimalSeparator,
        grouping: Boolean,
        rounding: RoundingOption,
        autoCloseParens: Boolean = true
    ): EvalOutcome {
        return calculate(expression, separator, grouping, rounding, autoCloseParens, preview = true).first
    }

    fun evaluateForCommit(
        expression: String,
        separator: DecimalSeparator,
        grouping: Boolean,
        rounding: RoundingOption
    ): Pair<EvalOutcome, RepeatOperation?> = calculate(expression, separator, grouping, rounding)

    fun steps(expression: String): List<CalculationStep> {
        val steps = mutableListOf<CalculationStep>()
        val (outcome, _) = calculate(expression, DecimalSeparator.DOT, false, RoundingOption.MAX, trace = steps)
        return if (outcome is EvalOutcome.Value) steps else emptyList()
    }

    private fun calculate(
        expression: String,
        separator: DecimalSeparator,
        grouping: Boolean,
        rounding: RoundingOption,
        autoCloseParens: Boolean = true,
        preview: Boolean = false,
        trace: MutableList<CalculationStep>? = null
    ): Pair<EvalOutcome, RepeatOperation?> {
        val invalid = EvalOutcome.Error(EvalErrorReason.INVALID_EXPRESSION) to null
        if (expression.length > 16384) return invalid
        val normalized = prepareExpression(expression.trim(), autoCloseParens) ?: return EvalOutcome.Empty to null
        val lexed = tokenize(normalized) ?: return invalid
        if (lexed.isEmpty() || preview && lexed.singleOrNull() is LexToken.Num) return EvalOutcome.Empty to null
        if (lexed.size > 512) return invalid
        return try {
            val parser = Parser(lexed, trace)
            val value = parser.parseExpression()
            if (!parser.isAtEnd()) return invalid
            val result = displayValue(value, separator, grouping, rounding)
            result.copy(lastStep = parser.lastStep) to parser.repeat
        } catch (e: ArithmeticException) {
            val reason = if (e.message?.contains("zero", ignoreCase = true) == true) {
                EvalErrorReason.DIVIDE_BY_ZERO
            } else {
                EvalErrorReason.TOO_LARGE
            }
            EvalOutcome.Error(reason) to null
        } catch (_: IllegalArgumentException) {
            invalid
        }
    }

    fun applyRepeat(
        current: BigDecimal,
        repeat: RepeatOperation,
        separator: DecimalSeparator,
        grouping: Boolean,
        rounding: RoundingOption
    ): EvalOutcome {
        return try {
            val next = when (repeat.operator) {
                OP_ADD -> current.add(repeat.operand, INTERNAL_MC)
                OP_SUB -> current.subtract(repeat.operand, INTERNAL_MC)
                OP_MUL -> current.multiply(repeat.operand, INTERNAL_MC)
                OP_DIV -> {
                    if (repeat.operand.compareTo(ZERO) == 0) {
                        return EvalOutcome.Error(EvalErrorReason.DIVIDE_BY_ZERO)
                    }
                    current.divide(repeat.operand, INTERNAL_MC)
                }
                else -> return EvalOutcome.Error(EvalErrorReason.INVALID_OPERATION)
            }
            displayValue(next, separator, grouping, rounding).copy(
                lastStep = CalculationStep(current, repeat.operator, repeat.operand, next)
            )
        } catch (_: ArithmeticException) {
            EvalOutcome.Error(EvalErrorReason.TOO_LARGE)
        }
    }

    private fun displayValue(
        value: BigDecimal,
        separator: DecimalSeparator,
        grouping: Boolean,
        rounding: RoundingOption
    ): EvalOutcome.Value {
        // Formatting must never truncate the operand used by the next input or repeat.
        val (label, rounded) = formatNumber(value, separator, grouping, rounding)
        return EvalOutcome.Value(value, label, rounded)
    }

    private val operand = Regex("""[0-9][0-9\u202F]*(?:[,.][0-9]+)?""")

    fun compactHistory(label: String, separator: DecimalSeparator, rounding: RoundingOption): String =
        operand.replace(label) { match ->
            val raw = match.value.replace(GROUP_SEPARATOR.toString(), "").replace(',', '.')
            val value = raw.toBigDecimal()
            if (value <= BigDecimal("1E100") && (value >= SCIENTIFIC_HIGH || value > ZERO && value < SCIENTIFIC_LOW)) {
                formatNumber(value, separator, false, rounding).first
            } else match.value
        }

    fun formatRawValueForInput(value: BigDecimal): String {
        val stripped = if (value.compareTo(ZERO) == 0) ZERO else value.stripTrailingZeros()
        return stripped.toPlainString().replace('-', OP_SUB)
    }

    private const val SUPERSCRIPTS = "⁰¹²³⁴⁵⁶⁷⁸⁹"
    private val scientificLiteral = Regex("""([0-9]+(?:\.[0-9]+)?)×10(⁻?[$SUPERSCRIPTS]+)""")

    // History stores display text. Decode the exponent before passing it back to the input lexer.
    fun rawFromDisplay(text: String): String? {
        val compact = text.replace(GROUP_SEPARATOR.toString(), "").replace(" ", "")
            .replace(',', '.').replace('-', OP_SUB)
        val raw = scientificLiteral.replace(compact) { match ->
            val exp = match.groupValues[2].map {
                if (it == '⁻') '-' else '0' + SUPERSCRIPTS.indexOf(it)
            }.joinToString("").toIntOrNull()
            if (exp == null || exp !in -10000..100) match.value
            else match.groupValues[1].toBigDecimal().scaleByPowerOfTen(exp).toPlainString()
        }
        return raw.takeIf { it.isNotEmpty() && it.all { ch ->
            ch.isDigit() || ch in ".()%" || isOperator(ch)
        } }
    }

    fun formatNumber(
        value: BigDecimal,
        separator: DecimalSeparator,
        grouping: Boolean,
        rounding: RoundingOption
    ): Pair<String, Boolean> {
        if (value.compareTo(ZERO) == 0) return "0" to false
        val absVal = value.abs()

        val maxAbs = BigDecimal("1E100")
        if (absVal > maxAbs || value.scale() > 10000) throw ArithmeticException("Overflow")

        val useSci = absVal >= SCIENTIFIC_HIGH || (absVal > ZERO && absVal < SCIENTIFIC_LOW)
        if (useSci) {
            val sciDecimals = (rounding.maxDecimals ?: 6).coerceIn(2, 6)
            val mc = MathContext(sciDecimals + 1, RoundingMode.HALF_UP)
            val rounded = value.round(mc).stripTrailingZeros()
            val formattedSci = formatScientific(rounded, separator)
            val wasRounded = rounded.compareTo(value) != 0
            return formattedSci to wasRounded
        }

        val maxDecimals = rounding.maxDecimals ?: 12
        val display = cleanPrecision(value, rounding)
        val candidate = display.setScale(maxDecimals, RoundingMode.HALF_UP)
        val wasRounded = candidate.compareTo(display) != 0
        val scaled = if (rounding == RoundingOption.SMART && wasRounded) {
            collapseRepeatingTail(value, candidate)
        } else {
            candidate
        }.stripTrailingZeros()
        val plain = if (scaled.compareTo(ZERO) == 0) "0" else scaled.toPlainString()
        val negative = plain.startsWith('-')
        val unsigned = if (negative) plain.substring(1) else plain
        val dotIndex = unsigned.indexOf('.')
        val intPart = if (dotIndex >= 0) unsigned.substring(0, dotIndex) else unsigned
        val fracPart = if (dotIndex >= 0) unsigned.substring(dotIndex + 1) else null

        val groupedInt = if (grouping && intPart.length >= 4) {
            buildString(intPart.length + intPart.length / 3) {
                for (idx in intPart.indices) {
                    append(intPart[idx])
                    val rem = intPart.length - idx - 1
                    if (rem > 0 && rem % 3 == 0) append(GROUP_SEPARATOR)
                }
            }
        } else {
            intPart
        }

        val out = buildString {
            if (negative && groupedInt != "0" || (negative && !fracPart.isNullOrEmpty())) append(OP_SUB)
            append(groupedInt)
            if (!fracPart.isNullOrEmpty()) {
                append(separator.char)
                append(fracPart)
            }
        }
        return out to wasRounded
    }

    private fun collapseRepeatingTail(value: BigDecimal, candidate: BigDecimal): BigDecimal {
        val fraction = candidate.toPlainString().substringAfter('.')
        val digit = fraction[fraction.lastIndex - 1]
        if (digit !in '1'..'9') return candidate

        // Only count a different final digit if HALF_UP actually incremented it.
        if (fraction.last() != digit &&
            (fraction.last() != digit + 1 || candidate.abs() <= value.abs())
        ) return candidate

        var runStart = fraction.lastIndex - 1
        while (runStart > 0 && fraction[runStart - 1] == digit) runStart--
        if (fraction.length - runStart < 3) return candidate

        val startsAtFirstSignificantDigit = candidate.abs() < BigDecimal.ONE &&
            fraction.take(runStart).all { it == '0' }
        val targetScale = if (startsAtFirstSignificantDigit) runStart + 2 else maxOf(2, runStart + 1)
        return value.setScale(targetScale, RoundingMode.HALF_UP)
    }

    internal fun formatScientific(value: BigDecimal, separator: DecimalSeparator): String {
        val sciStr = value.toString()
        val eIdx = sciStr.indexOfAny(charArrayOf('E', 'e'))
        if (eIdx < 0) return sciStr.replace('-', OP_SUB).replace('.', separator.char)
        val mantissa = sciStr.substring(0, eIdx)
            .replace('-', OP_SUB)
            .replace('.', separator.char)
        val exponent = sciStr.substring(eIdx + 1)
            .removePrefix("+")
            .replace('-', '⁻')
            .map { toSuperscript(it) }
            .joinToString("")
        return "$mantissa×10$exponent"
    }

    private fun toSuperscript(ch: Char): Char =
        if (ch in '0'..'9') SUPERSCRIPTS[ch - '0'] else ch

    private fun cleanPrecision(value: BigDecimal, rounding: RoundingOption): BigDecimal {
        if (value.compareTo(ZERO) == 0) return ZERO
        // Snap artifacts like 0.9999999999999999999999999999999999 or (1/3)*3 -> 1
        val snapMc = MathContext(26, RoundingMode.HALF_UP)
        val snapped = value.round(snapMc)
        val diff = value.subtract(snapped, INTERNAL_MC).abs()
        val relTol = snapped.abs().multiply(BigDecimal("1E-24"), INTERNAL_MC)
        val candidate = if (diff <= relTol) snapped else value

        // Also catch binary-like smart clean at 14 significant digits for everyday UX (when rounding == SMART)
        if (rounding == RoundingOption.SMART) {
            val smartMc = MathContext(15, RoundingMode.HALF_UP)
            val smartCand = candidate.round(smartMc)
            val smartDiff = candidate.subtract(smartCand, INTERNAL_MC).abs()
            val smartTol = smartCand.abs().multiply(BigDecimal("1E-13"), INTERNAL_MC)
            if (smartDiff <= smartTol && smartCand.stripTrailingZeros().scale() < candidate.stripTrailingZeros().scale()) {
                return smartCand.stripTrailingZeros()
            }
        }
        return candidate.stripTrailingZeros()
    }

    fun countUnclosedParens(raw: String): Int {
        var balance = 0
        for (ch in raw) {
            when (ch) {
                '(' -> balance++
                ')' -> if (balance > 0) balance--
            }
        }
        return balance
    }

    fun chooseSmartParen(raw: String): Char {
        if (raw.isEmpty()) return '('
        val last = raw.last()
        val unclosed = countUnclosedParens(raw)
        return when {
            last == '(' || isOperator(last) -> '('
            unclosed > 0 && (last.isDigit() || last == ')' || last == '%' || last == '.') -> ')'
            else -> '('
        }
    }

    internal fun prepareExpression(raw: String, autoCloseParens: Boolean): String? {
        val sb = StringBuilder(raw.replace(',', '.'))
        while (sb.isNotEmpty()) {
            val last = sb.last()
            if (isOperator(last) || last == '(' || last == '.') {
                sb.deleteCharAt(sb.lastIndex)
            } else {
                break
            }
        }
        if (sb.isEmpty()) return null
        if (autoCloseParens) {
            val open = countUnclosedParens(sb.toString())
            repeat(open) { sb.append(')') }
        }
        return sb.toString()
    }

    private sealed interface LexToken {
        data class Num(val value: BigDecimal) : LexToken
        data class Op(val ch: Char) : LexToken
        data object LParen : LexToken
        data object RParen : LexToken
        data object Percent : LexToken
    }

    private fun tokenize(input: String): List<LexToken>? {
        val raw = ArrayList<LexToken>(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                ch.isWhitespace() || ch == GROUP_SEPARATOR -> i++
                ch.isDigit() || ch == '.' -> {
                    val start = i
                    var seenDot = false
                    while (i < input.length && (input[i].isDigit() || input[i] == '.')) {
                        if (input[i] == '.') {
                            if (seenDot) return null
                            seenDot = true
                        }
                        i++
                    }
                    val numStr = input.substring(start, i)
                    val bd = if (numStr == ".") ZERO else numStr.toBigDecimalOrNull() ?: return null
                    raw.add(LexToken.Num(bd))
                }
                isOperator(ch) || ch == '-' -> {
                    val op = if (ch == '-') OP_SUB else ch
                    raw.add(LexToken.Op(op))
                    i++
                }
                ch == '(' -> {
                    raw.add(LexToken.LParen)
                    i++
                }
                ch == ')' -> {
                    raw.add(LexToken.RParen)
                    i++
                }
                ch == '%' -> {
                    raw.add(LexToken.Percent)
                    i++
                }
                else -> return null
            }
        }

        // Insert implicit multiplication: 2( -> 2×(, )( -> )×(, )2 -> )×2, %( -> %×(, %2 -> %×2
        val result = ArrayList<LexToken>(raw.size + 4)
        for (idx in raw.indices) {
            val token = raw[idx]
            if (result.isNotEmpty()) {
                val prev = result.last()
                val needsMul =
                    (prev is LexToken.Num && token is LexToken.LParen) ||
                        (prev is LexToken.RParen && (token is LexToken.LParen || token is LexToken.Num)) ||
                        (prev is LexToken.Percent && (token is LexToken.LParen || token is LexToken.Num))
                if (needsMul) result.add(LexToken.Op(OP_MUL))
            }
            result.add(token)
        }
        return result
    }

    private class Parser(
        private val tokens: List<LexToken>,
        private val trace: MutableList<CalculationStep>?
    ) {
        private var pos = 0
        var lastStep: CalculationStep? = null
            private set
        var repeat: RepeatOperation? = null
            private set

        private fun record(step: CalculationStep) {
            lastStep = step
            trace?.add(step)
        }

        // Remember the last binary operator with a terminal numeric operand, after unary signs.
        private fun rememberOperand(op: Char, value: BigDecimal, start: Int) {
            if (!isAtEnd()) return
            var numbers = 0
            for (i in start until pos) {
                when (val token = tokens[i]) {
                    is LexToken.Num -> numbers++
                    is LexToken.Op -> if (token.ch !in "+−") return
                    LexToken.Percent -> return
                    else -> Unit
                }
            }
            if (numbers == 1) repeat = RepeatOperation(op, value)
        }

        fun isAtEnd(): Boolean = pos >= tokens.size

        fun parseExpression(): BigDecimal {
            var left = parseTerm()
            while (pos < tokens.size) {
                val next = tokens[pos]
                if (next is LexToken.Op && (next.ch == OP_ADD || next.ch == OP_SUB)) {
                    pos++
                    val start = pos
                    val (right, isTrailingPercent) = parseTermWithPercentFlag()
                    val adjustedRight = if (isTrailingPercent) {
                        left.multiply(right, INTERNAL_MC)
                    } else {
                        right
                    }
                    if (isTrailingPercent) record(CalculationStep(left, OP_MUL, right, adjustedRight))
                    rememberOperand(next.ch, right, start)
                    val before = left
                    left = if (next.ch == OP_ADD) {
                        left.add(adjustedRight, INTERNAL_MC)
                    } else {
                        left.subtract(adjustedRight, INTERNAL_MC)
                    }
                    record(CalculationStep(before, next.ch, adjustedRight, left, isTrailingPercent))
                } else {
                    break
                }
            }
            return left
        }

        private fun parseTerm(): BigDecimal = parseTermWithPercentFlag().first

        private fun parseTermWithPercentFlag(): Pair<BigDecimal, Boolean> {
            val firstPair = parseUnaryWithPercentFlag()
            var left = firstPair.first
            var isPurePercent = firstPair.second
            while (pos < tokens.size) {
                val next = tokens[pos]
                if (next is LexToken.Op && (next.ch == OP_MUL || next.ch == OP_DIV)) {
                    isPurePercent = false
                    pos++
                    val start = pos
                    val right = parseUnary()
                    rememberOperand(next.ch, right, start)
                    val before = left
                    left = if (next.ch == OP_MUL) {
                        left.multiply(right, INTERNAL_MC)
                    } else {
                        if (right.compareTo(ZERO) == 0) {
                            throw ArithmeticException("Division by zero")
                        }
                        left.divide(right, INTERNAL_MC)
                    }
                    record(CalculationStep(before, next.ch, right, left))
                } else {
                    break
                }
            }
            return left to isPurePercent
        }

        private fun parseUnary(): BigDecimal = parseUnaryWithPercentFlag().first

        private fun parseUnaryWithPercentFlag(): Pair<BigDecimal, Boolean> {
            val token = tokens.getOrNull(pos) ?: return ZERO to false
            if (token is LexToken.Op && (token.ch == OP_SUB || token.ch == OP_ADD)) {
                pos++
                val inner = parseUnaryWithPercentFlag()
                val signed = if (token.ch == OP_SUB) inner.first.negate() else inner.first
                if (token.ch == OP_SUB && tokens.getOrNull(pos - 1) !is LexToken.Num) {
                    record(CalculationStep(ZERO, OP_SUB, inner.first, signed))
                }
                return signed to inner.second
            }
            return parsePostfix()
        }

        private fun parsePostfix(): Pair<BigDecimal, Boolean> {
            var value = parsePrimary()
            var hasPercent = false
            while (pos < tokens.size && tokens[pos] is LexToken.Percent) {
                pos++
                val before = value
                value = value.divide(HUNDRED, INTERNAL_MC)
                record(CalculationStep(before, '%', null, value))
                hasPercent = true
            }
            return value to hasPercent
        }

        private fun parsePrimary(): BigDecimal {
            val token = tokens.getOrNull(pos) ?: return ZERO
            return when (token) {
                is LexToken.Num -> {
                    pos++
                    token.value
                }
                is LexToken.LParen -> {
                    pos++
                    val inner = parseExpression()
                    if (tokens.getOrNull(pos) is LexToken.RParen) pos++
                    inner
                }
                else -> throw IllegalArgumentException("Unexpected token")
            }
        }
    }
}

data class RawGlyph(
    val id: Long,
    val ch: Char
)
