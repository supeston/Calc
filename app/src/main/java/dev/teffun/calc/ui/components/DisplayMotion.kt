package dev.teffun.calc.ui.components

import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import dev.teffun.calc.engine.AnswerForm
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.ui.theme.CalcPalette
import kotlin.math.exp

internal data class DisplayContent(
    val expression: String,
    val history: String,
    val preview: String,
    val error: Boolean,
    val rounded: Boolean,
    val committed: Boolean,
    val edit: Int,
    val firstTokenId: Long? = null,
    val restoreTick: Int = 0,
    val clearTick: Int = 0,
    val badge: Float = 0f,
    val answerIndex: Int = 0,
    val result: AnswerForm? = null,
    val decimal: String? = null
)

private const val SUPERSCRIPTS = "⁰¹²³⁴⁵⁶⁷⁸⁹"
private const val OPERATORS = "+−×÷"

// All advances, including the ink overhang of fallback fonts, use the same design size.
internal class DisplayFont {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = 128f
        fontFeatureSettings = "tnum,lnum"
        isLinearText = true
    }
    private val bounds = Rect()
    private val cache = mutableMapOf<Char, Mark>()
    private val digitWidth = ('0'..'9').maxOf { measure(it.toString()).advance }
    private val operatorWidth = OPERATORS.maxOf { measure(it.toString()).advance }

    private fun measure(text: String): Mark {
        paint.getTextBounds(text, 0, 1, bounds)
        val inset = maxOf(0, -bounds.left).toFloat()
        return Mark(text, inset + maxOf(paint.measureText(text), bounds.right.toFloat()),
            inset, bounds.exactCenterY(), bounds.height().toFloat())
    }

    fun mark(ch: Char): Mark = cache.getOrPut(ch) {
        // Use the same tabular digits for both sizes. Unicode superscripts can come
        // from different fallback fonts, even within one two-digit exponent.
        val raised = ch in SUPERSCRIPTS || ch == '⁻'
        val glyph = when (ch) {
            in SUPERSCRIPTS -> '0' + SUPERSCRIPTS.indexOf(ch)
            '⁻' -> '−'
            else -> ch
        }
        val raw = measure(glyph.toString())
        val width = when {
            glyph.isDigit() -> digitWidth
            glyph in OPERATORS -> operatorWidth
            else -> raw.advance
        }
        val scale = if (raised) 0.59f else 1f
        val baseline = if (raised) -paint.textSize * 0.31f else 0f
        Mark(ch.toString(), width * scale, (raw.inset + (width - raw.advance) / 2) * scale,
            raw.center * scale + baseline, raw.height * scale, raw.text, scale, baseline)
    }

    fun line(text: String): Run {
        val cells = ArrayList<Cell>(text.length)
        var gap = 0f
        for (ch in text) {
            when (ch) {
                ExpressionEngine.GROUP_SEPARATOR -> gap += 18f
                ' ' -> gap += 26f
                else -> {
                    cells.add(Cell(mark(ch), gap))
                    gap = 0f
                }
            }
        }
        return Run(text, cells)
    }
}

internal data class Mark(
    val text: String, val advance: Float, val inset: Float, val center: Float, val height: Float,
    val glyph: String = text, val scale: Float = 1f, val baseline: Float = 0f
) {
    val char get() = text.single()
}

internal data class Cell(
    val mark: Mark,
    val gap: Float,
    val visible: Float = 1f,
    val previous: Mark? = null,
    val blend: Float = 1f,
    val focus: GlyphFocus? = null,
    val advance: Float = mark.advance
) {
    val width get() = gap + visible * advance
}

internal data class Run(val text: String, val cells: List<Cell>)

internal const val ROW_LENGTH = 24

internal data class Line(
    val run: Run,
    val y: Float,
    val em: Float,
    val color: Color,
    val caret: Float = 0f,
    val approx: Float = 0f,
    val opacity: Float = 1f,
    val editable: Boolean = false,
    val inset: Float = 3f,
    val outgoing: Line? = null,
    val badge: Float = 0f,
    val mixed: AnswerForm.Mixed? = null,
    val sharpness: Float = 1f
)

internal data class Scene(
    val upper: Line,
    val main: Line,
    val lower: Line,
    val committed: Boolean,
    val firstTokenId: Long?,
    val restoreTick: Int,
    val clearTick: Int,
    val pen: Float = 1f,
    val answerIndex: Int = 0,
    val decimal: Line? = null,
    val resultEdit: Int? = null
)

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

// Normalized step response of a critically damped spring.
private fun settle(t: Float): Float {
    val x = 7f * t.coerceIn(0f, 1f)
    return (1f - (1f + x) * exp(-x)) / (1f - 8f * exp(-7f))
}

internal fun DisplayFont.scene(content: DisplayContent, previous: Scene? = null): Scene {
    val result = content.committed
    val mixed = content.result as? AnswerForm.Mixed
    val remainder = content.result as? AnswerForm.Remainder
    val label = mixed?.whole ?: remainder?.quotient ?: content.expression
    val primaryColor = when {
        !result -> CalcPalette.TextPrimary
        previous != null && previous.main.run.text == label &&
            previous.restoreTick == content.restoreTick -> previous.main.color
        else -> Color.White
    }
    val main = Line(line(label), 75f, 62f, primaryColor,
        caret = if (result) 0f else 1f, approx = if (result && content.rounded) 1f else 0f,
        editable = !result, inset = 10f, badge = if (result) content.badge else 0f, mixed = mixed)
    return Scene(
        upper = Line(line(content.history), 14f, 18f, CalcPalette.TextSecondary),
        main = main,
        lower = if (remainder != null) Line(line(remainder.detail), 140f, 24f,
            CalcPalette.TextSecondary, inset = main.inset)
        else Line(line(content.preview), 143f, if (content.error) 19f else 30f,
            if (content.error) CalcPalette.ErrorSoft else CalcPalette.TextSecondary,
            approx = if (!result && content.rounded) 1f else 0f,
            badge = if (!result) content.badge else 0f),
        committed = result,
        firstTokenId = content.firstTokenId,
        restoreTick = content.restoreTick,
        clearTick = content.clearTick,
        answerIndex = content.answerIndex,
        decimal = content.decimal?.let { main.copy(run = line(it), mixed = null) },
        resultEdit = content.edit.takeIf { content.decimal != null }
    )
}

// Levels are both opacity and sharpness. The overlap happens only near full defocus.
internal data class GlyphFocus(val progress: Float, private val initial: Float = 1f) {
    private val out = (progress / 0.42f).coerceIn(0f, 1f)
    val outgoing = initial * (1f - out * out * (3f - 2f * out))
    val incoming = FastOutSlowInEasing.transform(((progress - 0.32f) / 0.68f).coerceIn(0f, 1f))

    fun advance(fraction: Float) = copy(progress = mix(progress, 1f, fraction))
    fun startFrom(previous: GlyphFocus) = copy(initial = maxOf(previous.outgoing, previous.incoming))
}

private data class Slot(val old: Cell?, val new: Cell?) {
    val replaces = old != null && new != null && old.mark != new.mark

    fun at(t: Float, focus: GlyphFocus?): Cell {
        val a = old ?: return new!!.copy(gap = new.gap * t, visible = t)
        val b = new ?: return a.copy(gap = a.gap * (1f - t), visible = a.visible * (1f - t))
        if (a == b) return b
        val same = a.mark == b.mark
        // Retarget a single pair, never stack several generations of fading ink.
        val active = a.focus
        val older = active?.let { it.outgoing > it.incoming } ?: (a.blend < 0.4f)
        val prior = if (same) a.previous else if (a.previous != null && older) a.previous else a.mark
        val gap = mix(a.gap, b.gap, t)
        val visible = mix(a.visible, 1f, t)
        val advance = mix(a.advance, b.advance, t)
        val levels = when {
            active != null && same -> active.advance(focus?.progress ?: t)
            prior == null || prior == b.mark || focus == null -> null
            active != null -> focus.startFrom(active)
            else -> focus
        }
        return b.copy(
            gap = gap, visible = visible, focus = levels,
            previous = prior?.takeUnless { it == b.mark },
            blend = if (same) mix(a.blend, 1f, t) else t,
            advance = advance
        )
    }
}

private fun MutableList<Slot>.align(a: List<Cell>, b: List<Cell>, right: Boolean = false) {
    val count = maxOf(a.size, b.size)
    repeat(count) { i ->
        add(Slot(a.getOrNull(if (right) i + a.size - count else i),
            b.getOrNull(if (right) i + b.size - count else i)))
    }
}

private fun List<Cell>.splitBefore(test: (Char) -> Boolean): Pair<List<Cell>, List<Cell>> {
    val cut = indexOfFirst { test(it.mark.char) }.let { if (it < 0) size else it }
    return take(cut) to drop(cut)
}

private fun MutableList<Slot>.number(a: List<Cell>, b: List<Cell>) {
    val (oldMantissa, oldPower) = a.splitBefore { it == '×' }
    val (newMantissa, newPower) = b.splitBefore { it == '×' }
    val (oldWhole, oldFraction) = oldMantissa.splitBefore { it == '.' || it == ',' }
    val (newWhole, newFraction) = newMantissa.splitBefore { it == '.' || it == ',' }
    val minus: (Cell) -> Boolean = { it.mark.char == '−' }
    align(oldWhole.takeWhile(minus), newWhole.takeWhile(minus))
    val left = oldWhole.dropWhile(minus)
    val right = newWhole.dropWhile(minus)
    // Multiplying or dividing an integer by a power of ten translates the existing run.
    val shorter = minOf(left.size, right.size)
    val longer = if (left.size > right.size) left else right
    val trailingZeros = left.size != right.size && longer.drop(shorter).all { it.mark.char == '0' } &&
        (0 until shorter).all { left[it].mark == right[it].mark }
    align(left, right, right = !trailingZeros)
    align(oldFraction, newFraction)
    align(oldPower.take(3), newPower.take(3)) // ×10
    val sign: (Cell) -> Boolean = { it.mark.char == '⁻' }
    val oldExponent = oldPower.drop(3)
    val newExponent = newPower.drop(3)
    align(oldExponent.takeWhile(sign), newExponent.takeWhile(sign))
    align(oldExponent.dropWhile(sign), newExponent.dropWhile(sign), right = true)
}

private fun Line.interpolate(target: Line, t: Float, text: Run = run) = Line(
    text, mix(y, target.y, t), mix(em, target.em, t), lerp(color, target.color, t),
    mix(caret, target.caret, t), mix(approx, target.approx, t), mix(opacity, target.opacity, t),
    target.editable, mix(inset, target.inset, t), badge = mix(badge, target.badge, t)
)

// Expression edits are positional. Results and the left operand in repeated history
// are aligned by place value, with the right-hand operation held as a separate suffix.
private class LineMotion(
    private val from: Line,
    private val to: Line,
    numeric: Boolean = false,
    history: Boolean = false,
    replace: Boolean = false,
    val focusUnit: Boolean = false
) {
    private val a = from.run
    private val b = to.run
    private val suffix = if (history) a.text.substringAfter(' ', "") else ""
    private val fade = replace ||
        (history && (suffix.isEmpty() || suffix != b.text.substringAfter(' ', ""))) ||
        (numeric && ("×10" in a.text) != ("×10" in b.text))
    private val slots = buildList {
        if (!focusUnit && !fade && a != b) {
            if (numeric) {
                val tail = suffix.count { !it.isWhitespace() }
                number(a.cells.dropLast(tail), b.cells.dropLast(tail))
                align(a.cells.takeLast(tail), b.cells.takeLast(tail))
            } else if (from.editable && to.editable && a.cells.size != b.cells.size) {
                val common = minOf(a.cells.size, b.cells.size)
                var prefix = 0
                while (prefix < common && a.cells[prefix].mark == b.cells[prefix].mark) prefix++
                var tail = 0
                while (tail < common - prefix &&
                    a.cells[a.cells.lastIndex - tail].mark == b.cells[b.cells.lastIndex - tail].mark
                ) tail++
                align(a.cells.dropLast(tail), b.cells.dropLast(tail))
                align(a.cells.takeLast(tail), b.cells.takeLast(tail))
            } else align(a.cells, b.cells)
        }
    }

    val replaces = slots.any { it.replaces }

    fun at(t: Float, focus: GlyphFocus? = null): Line {
        if (t >= 1f || from == to) return to
        if (focusUnit) {
            val out = from.sharpness * (1f - t)
            return to.copy(sharpness = t, outgoing = from.copy(sharpness = out, outgoing = null))
        }
        if (b.cells.isEmpty() && !from.editable && !to.editable) {
            return from.copy(opacity = from.opacity * (1f - t), caret = 0f)
        }
        if (fade || a.cells.isEmpty() && !from.editable) {
            val crossFade = a.cells.isNotEmpty() && b.cells.isNotEmpty()
            val outAlpha = if (crossFade) (1f - 2f * t).coerceAtLeast(0f) else 1f - t
            val inAlpha = if (crossFade) ((t - 0.25f) * 1.6f).coerceIn(0f, 1f) else t
            val old = from.copy(opacity = from.opacity * outAlpha, caret = 0f, outgoing = null)
            return to.copy(
                run = if (inAlpha == 0f && fade) Run("", emptyList()) else b,
                opacity = inAlpha, caret = mix(from.caret, to.caret, t),
                outgoing = old.takeIf { outAlpha > 0f && a.cells.isNotEmpty() }
            )
        }
        if (t == 0f) return from
        val run = if (a == b) b else Run(
            if (b.cells.isEmpty()) a.text else b.text,
            slots.map { it.at(t, focus) }
        )
        return from.interpolate(to, t, run).copy(
            outgoing = from.outgoing?.let { it.copy(opacity = it.opacity * (1f - t)) }
        )
    }
}

internal class DisplayMotion(
    font: DisplayFont,
    private val start: Scene,
    val end: Scene,
    rapid: Boolean = false
) {
    private val restored = start.restoreTick != end.restoreTick
    private val fresh = start.committed && !end.committed && start.firstTokenId != end.firstTokenId
    private val reset = restored || fresh || start.clearTick != end.clearTick
    private val promote = !reset && end.committed && !start.committed &&
        start.lower.run.text == end.main.run.text && start.lower.run.cells.isNotEmpty()
    private val repeat = start.committed && end.committed
    private val switching = start.answerIndex != end.answerIndex
    private val main = if (promote) LineMotion(start.lower, end.main, numeric = true)
        else LineMotion(start.main, end.main, numeric = repeat && !switching,
            focusUnit = start.main.sharpness != 1f || switching && (start.decimal != null || end.decimal != null),
            replace = reset || (!repeat && end.committed && start.main.run.text != end.main.run.text))
    private val history = LineMotion(start.upper, end.upper, numeric = repeat,
        history = true, replace = reset)
    private val preview = LineMotion(start.lower, end.lower, numeric = !switching,
        replace = reset || start.lower.em != end.lower.em)
    private val solve = if (promote) LineMotion(start.main, end.upper) else null
    private val clearedPreview = if (promote) end.lower.copy(run = font.line("")) else end.lower
    val duration = when {
        promote -> 240
        main.focusUnit -> 210
        main.replaces || history.replaces -> if (rapid) 104 else 180
        repeat && rapid -> 96
        end.main.run.cells.isEmpty() -> 180
        else -> 210
    }

    fun at(ms: Float): Scene {
        if (ms >= duration) return end
        val t = settle(ms / duration)
        if (promote) {
            val expression = when {
                start.main.run.cells.size > ROW_LENGTH || !end.upper.run.text.startsWith(start.main.run.text) ->
                    if (t < 0.24f) start.main.copy(y = start.main.y - 48f * t,
                        opacity = 1f - t / 0.24f, caret = start.main.caret * (1f - t / 0.24f))
                    else end.upper.copy(opacity = (t - 0.24f) / 0.76f)
                else -> solve!!.at(t).copy(caret = start.main.caret * (1f - t * 4f).coerceAtLeast(0f))
            }
            // Promote the preview itself, even if the last edit was still resolving.
            return end.copy(upper = expression, main = main.at(t), lower = clearedPreview)
        }
        // Width follows the spring. Focus windows are measured in elapsed time.
        val focus = if (main.replaces || history.replaces) GlyphFocus(ms / duration) else null
        val primary = main.at(if (main.focusUnit) FastOutSlowInEasing.transform(ms / duration) else t, focus)
        val lower = preview.at(t, if (switching) GlyphFocus(ms / duration) else null)
        val room = ((lower.y - primary.y - 45f) / 20f).coerceIn(0f, 1f)
        return end.copy(upper = history.at(t, focus), main = primary,
            lower = lower.copy(opacity = lower.opacity * room))
    }
}
