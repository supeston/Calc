package dev.teffun.calc.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.unit.dp
import dev.teffun.calc.ui.CalcUiState
import kotlin.math.abs

class DisplayActions(
    val move: (Int) -> Boolean = { false },
    val scrub: (CalcUiState, Int, Int, Boolean) -> Boolean = { _, _, _, _ -> false },
    val undo: () -> Boolean = { false },
    val cycle: () -> Unit = {},
    val steps: () -> Unit = {},
    val paste: (() -> Unit)? = null,
    val tick: () -> Unit = {}
)

internal class InputGeometry {
    var origin = Offset.Zero
    var layout: LineLayout? = null
    var scrubbing by mutableStateOf(false)
}

private enum class Gesture { WAIT, DELETE, UNDO, MOVE, SCRUB, IGNORE }

internal suspend fun PointerInputScope.displayGestures(
    geometry: InputGeometry,
    state: () -> CalcUiState,
    actions: () -> DisplayActions,
    delete: () -> Unit,
    swipeEnabled: Boolean
) {
    val swipe = 46.dp.toPx()
    val step = 18.dp.toPx()
    val slop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val start = state()
        val origin = geometry.origin
        val layout = geometry.layout?.takeIf {
            !start.justEvaluated && !start.isEmpty &&
                down.position.y - origin.y in (34f * it.unit)..(116f * it.unit)
        }
        val hit = layout?.hit(down.position - origin)
        var gesture = Gesture.WAIT
        var steps = 0
        var first = true
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.size != 1) break
            val pointer = event.changes.first()
            if (pointer.id != down.id || pointer.isConsumed) break
            val delta = pointer.position - down.position
            val dx = abs(delta.x)
            val dy = abs(delta.y)
            if (gesture == Gesture.WAIT && maxOf(dx, dy) > slop) {
                val held = pointer.uptimeMillis - down.uptimeMillis >= 200L && layout != null
                gesture = when {
                    held && dx >= dy -> Gesture.MOVE
                    held && start.settings.numberScrubbing && hit?.second != null -> Gesture.SCRUB
                    dy > dx -> Gesture.IGNORE
                    delta.x > 0 -> Gesture.UNDO
                    swipeEnabled -> Gesture.DELETE
                    else -> Gesture.IGNORE
                }
            }
            val action = actions()
            when (gesture) {
                Gesture.WAIT -> if (!pointer.pressed && hit != null && action.move(hit.first)) action.tick()
                Gesture.IGNORE -> Unit
                Gesture.MOVE -> if (action.move(layout!!.hit(pointer.position - origin).first)) action.tick()
                Gesture.SCRUB -> {
                    geometry.scrubbing = true
                    val count = (-delta.y / step).toInt()
                    if (steps != count && action.scrub(start, hit!!.second!!, count, first)) {
                        action.tick()
                        first = false
                        steps = count
                    }
                }
                Gesture.DELETE, Gesture.UNDO -> {
                    val distance = if (gesture == Gesture.DELETE) -delta.x else delta.x
                    val count = ((distance - slop) / swipe).toInt()
                    while (steps < count) {
                        if (gesture == Gesture.DELETE) {
                            if (!state().isEmpty) delete()
                        } else if (action.undo()) action.tick()
                        steps++
                    }
                }
            }
            if (gesture != Gesture.WAIT) pointer.consume()
            if (!pointer.pressed) break
        }
        geometry.scrubbing = false
    }
}

// Hit testing and drawing use the same fitted advances, even on wrapped lines.
internal class LineLayout(
    private val line: Line, width: Float, val unit: Float, designSize: Float
) {
    private val cells = line.run.cells
    val y = line.y * unit
    val end = width - line.inset * unit
    private val start = (3f + 25f * line.approx) * unit +
        (line.badge * unit).coerceAtMost(width * 0.35f)
    private val history = line.y == 14f && !line.editable && cells.size > 36
    val columns = when {
        line.editable -> ROW_LENGTH
        history -> (cells.size + 1) / 2
        else -> maxOf(1, cells.size)
    }
    val lastRow = (cells.size - 1).coerceAtLeast(0) / columns
    private val fold = if (lastRow == 0) 0f else (cells[lastRow * columns].visible * 2f).coerceAtMost(1f)
    val rows = (lastRow - 1 + fold).coerceAtLeast(0f)
    val pitch = (if (history) 14f else minOf(28f, 68f / rows.coerceAtLeast(1f))) * unit
    val bottom = y + rows * pitch / 2f
    val widest = (0..lastRow).maxOf { row ->
        var sum = 0f
        for (i in row * columns until minOf(cells.size, (row + 1) * columns)) sum += cells[i].width
        sum.coerceAtLeast(1f)
    }
    private val cap = line.em * unit
    private val rowLimit = cap + (minOf(cap, pitch) - cap) * rows.coerceAtMost(1f)
    private val maxScale = rowLimit / designSize
    fun fit(advance: Float) = minOf(maxScale, (end - start) / advance)
    val scale = fit(widest)

    fun caret(slot: Int): Offset {
        val index = slot.coerceIn(0, cells.size)
        val row = (index / columns).coerceAtMost(lastRow)
        val limit = minOf(cells.size, (row + 1) * columns)
        var x = end
        for (i in index until limit) x -= cells[i].width * scale
        if (index == limit) x += 4f * unit
        else x += (cells[index].gap * scale / 2f - unit)
        return Offset(x.coerceAtLeast(unit), bottom - (rows - row) * pitch)
    }

    fun hit(point: Offset): Pair<Int, Int?> {
        val row = (0..lastRow).minBy { abs(bottom - (rows - it) * pitch - point.y) }
        val first = row * columns
        val limit = minOf(cells.size, first + columns)
        var right = end
        for (i in limit - 1 downTo first) {
            val cell = cells[i]
            val left = right - cell.width * scale
            if (point.x >= left) {
                val index = if (point.x >= right - cell.advance * scale / 2f) i + 1 else i
                return index to i.takeIf { point.x <= end && cell.mark.char in "0123456789.," }
            }
            right = left
        }
        return first to null
    }
}
