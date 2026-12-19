package dev.teffun.calc.ui.components

import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.ui.theme.CalcPalette
import kotlin.math.min

internal data class DisplayContent(
    val expression: String,
    val history: String,
    val preview: String,
    val error: Boolean,
    val rounded: Boolean,
    val committed: Boolean,
    val edit: Int,
    val firstTokenId: Long? = null
)

// All advances, including the ink overhang of fallback fonts, use the same design size.
internal class DisplayFont {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = 128f
        fontFeatureSettings = "tnum,lnum"
        isLinearText = true
    }
    private val bounds = Rect()
    private val cache = mutableMapOf<Char, Mark>()
    fun mark(ch: Char): Mark = cache.getOrPut(ch) {
        val text = ch.toString()
        paint.getTextBounds(text, 0, 1, bounds)
        val inset = maxOf(0, -bounds.left).toFloat()
        Mark(text, inset + maxOf(paint.measureText(text), bounds.right.toFloat()),
            inset, bounds.exactCenterY(), bounds.height().toFloat())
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
    val text: String, val advance: Float, val inset: Float, val center: Float, val height: Float
)

internal data class Cell(val mark: Mark, val gap: Float, val visible: Float = 1f) {
    val width get() = gap + visible * mark.advance
}

internal data class Run(val text: String, val cells: List<Cell>)

internal const val ROW_LENGTH = 24

internal data class Line(
    val run: Run,
    val y: Float,
    val em: Float,
    val color: Color,
    val caret: Float = 0f,
    val approx: Boolean = false,
    val opacity: Float = 1f,
    val editable: Boolean = false,
    val emphasis: Float = 1f
)

internal data class Scene(
    val upper: Line,
    val main: Line,
    val lower: Line,
    val committed: Boolean,
    val pen: Float = 1f,
    val penOffset: Float = 0f,
    val reset: Float = 0f,
    val firstTokenId: Long? = null
)

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
private val glide = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
private val lift = CubicBezierEasing(0.32f, 0f, 0.12f, 1f)

internal fun DisplayFont.scene(content: DisplayContent): Scene {
    val result = content.committed
    return Scene(
        upper = Line(line(content.history), 14f, 18f, CalcPalette.TextSecondary),
        main = Line(line(content.expression), 75f, 62f,
            if (result) Color.White else CalcPalette.TextPrimary,
            caret = if (result) 0f else 1f, approx = result && content.rounded, editable = !result),
        lower = Line(line(content.preview), 143f, if (content.error) 19f else 30f,
            if (content.error) CalcPalette.ErrorSoft else CalcPalette.TextSecondary,
            approx = !result && content.rounded),
        committed = result,
        firstTokenId = content.firstTokenId
    )
}

// A separator belongs to the advance before its digit. It never enters or exits as an object.
internal class Stroke(private val from: Run, private val to: Run) {
    private val common = (0 until min(from.cells.size, to.cells.size))
        .firstOrNull { from.cells[it].mark != to.cells[it].mark }
        ?: min(from.cells.size, to.cells.size)
    private val swap = common < from.cells.size && common < to.cells.size
    private val replaceOperator = swap && from.cells.size == common + 1 && to.cells.size == common + 1 &&
        ExpressionEngine.isOperator(from.cells.last().mark.text.single()) &&
        ExpressionEngine.isOperator(to.cells.last().mark.text.single())
    val nib = (if (from.cells.size > to.cells.size) from else to).cells.lastOrNull()?.mark

    fun at(progress: Float): Run {
        if (progress <= 0f || from == to) return from
        if (progress >= 1f) return to
        val deleting = if (swap) progress < 0.42f else from.cells.size > to.cells.size
        val source = if (deleting) from else to
        val p = when {
            !swap -> progress
            deleting -> progress / 0.42f
            else -> (progress - 0.42f) / 0.58f
        }
        val length = source.cells.size - common
        val exposed = length * (if (deleting) 1f - p else p)
        val cells = ArrayList<Cell>(source.cells.size)
        for (i in 0 until common) {
            val a = from.cells[i]
            val b = to.cells[i]
            cells.add(if (a == b) a else a.copy(
                gap = mix(a.gap, b.gap, progress), visible = mix(a.visible, b.visible, progress)
            ))
        }
        for (i in common until source.cells.size) {
            val part = (exposed - (i - common)).coerceIn(0f, 1f)
            if (part == 0f && !replaceOperator) break
            val cell = source.cells[i]
            val visible = cell.visible * part
            val gap = if (replaceOperator) {
                mix(from.cells.last().width, to.cells.last().width, progress) - cell.mark.advance * visible
            } else cell.gap * part
            cells.add(Cell(cell.mark, gap.coerceAtLeast(0f), visible))
        }
        return Run(if (deleting) from.text else to.text, cells)
    }
}

private fun Line.moveTo(target: Line, t: Float, text: Run = run) = Line(
    text, mix(y, target.y, t), mix(em, target.em, t), lerp(color, target.color, t),
    mix(caret, target.caret, t), target.approx, mix(opacity, target.opacity, t), target.editable
)

// Retarget the last presented frame. A lane owns one run, even when interrupted mid-promotion.
internal class DisplayMotion(font: DisplayFont, private val start: Scene, val end: Scene) {
    private val promote = end.committed && !start.committed &&
        start.lower.run.text == end.main.run.text && start.lower.run.cells.isNotEmpty()
    private val continuation = start.committed && (end.main.run.text.startsWith(start.main.run.text + " ") ||
        end.main.run.text.startsWith(start.main.run.text + "%"))
    // A fresh digit after equals can also match the prefix. Only backspace retains its token.
    private val erasingResult = start.committed && !end.committed &&
        start.firstTokenId != null && start.firstTokenId == end.firstTokenId &&
        end.main.run.cells.size < start.main.run.cells.size
    private val fadeHistory = erasingResult || (!start.committed && start.reset == 0f &&
        start.upper.run.cells.isNotEmpty() && start.upper.opacity < 1f && end.upper.run.cells.isEmpty())
    private val clearing = end.main.run.cells.isEmpty() && (start.committed || start.main.run.cells.size > 1)
    private val origin = when {
        start.reset > 0f -> end.main.copy(run = font.line(""))
        !start.committed || continuation || erasingResult || end.main.run.text == start.main.run.text -> start.main
        else -> end.main.copy(run = font.line(""))
    }
    private val stroke = Stroke(origin.run, end.main.run)
    private val solve = Stroke(start.main.run, end.upper.run)
    private val digit = font.mark('0')
    val duration = when {
        promote -> 260
        end.committed -> 160
        else -> 240
    }

    fun at(ms: Float): Scene {
        if (ms >= duration) return end
        if (promote) {
            val t = lift.transform(ms / duration)
            val expression = when {
                start.main.run.cells.size > ROW_LENGTH || !end.upper.run.text.startsWith(start.main.run.text) ->
                    if (t < 0.24f) start.main.copy(y = start.main.y - 48f * t,
                        opacity = 1f - t / 0.24f, caret = 0f)
                    else end.upper.copy(opacity = (t - 0.24f) / 0.76f)
                else -> start.main.moveTo(end.upper, t, solve.at(t)).copy(
                    caret = (1f - t * 5f).coerceAtLeast(0f)
                )
            }
            val result = start.lower.moveTo(end.main, t)
            return end.copy(upper = expression, main = result)
        }
        if (end.committed) {
            val t = glide.transform(ms / duration)
            // Replace both values atomically. Carry a pending lift through a rapid second equals.
            val y = if (start.committed) start.main.y else end.main.y
            val historyY = if (start.committed) start.upper.y else end.upper.y
            val size = if (start.committed) start.main.em else end.main.em
            return end.copy(
                upper = end.upper.copy(y = mix(historyY, end.upper.y, t)),
                main = end.main.copy(y = mix(y, end.main.y, t), em = mix(size, end.main.em, t),
                    emphasis = mix(0.965f, 1f, t))
            )
        }
        val t = glide.transform((ms / 150f).coerceAtMost(1f))
        if (clearing) {
            if (t >= 1f) return end
            return end.copy(
                upper = start.upper.copy(opacity = start.upper.opacity * (1f - t)),
                main = start.main.copy(opacity = start.main.opacity * (1f - t),
                    caret = mix(start.main.caret, 1f, t)),
                lower = start.lower.copy(opacity = start.lower.opacity * (1f - t)),
                reset = t
            )
        }
        val mark = stroke.nib ?: digit
        val down = glide.transform((ms / 65f).coerceAtMost(1f))
        val up = glide.transform(((ms - 100f) / 140f).coerceIn(0f, 1f))
        val ratio = (mark.height / digit.height).coerceIn(0.25f, 1f)
        val offset = (mark.center - digit.center) / digit.height
        val pen = mix(mix(start.pen, ratio, down), 1f, up)
        val shift = mix(mix(start.penOffset, offset, down), 0f, up)
        val main = origin.moveTo(end.main, t, stroke.at(t))
        val preview = when {
            end.lower.run.cells.isEmpty() -> start.lower.copy(opacity = start.lower.opacity * (1f - t))
            start.lower.run.cells.isEmpty() -> end.lower.copy(opacity = t)
            else -> end.lower.copy(opacity = mix(start.lower.opacity, 1f, t))
        }
        // A new edit may interrupt the lift while the result still occupies the preview lane.
        val room = ((preview.y - main.y - 45f) / 20f).coerceIn(0f, 1f)
        val history = if (fadeHistory) {
            start.upper.copy(opacity = start.upper.opacity * (1f - t), caret = 0f)
        } else end.upper
        return end.copy(upper = history, main = main, lower = preview.copy(opacity = preview.opacity * room),
            pen = pen, penOffset = shift)
    }
}
