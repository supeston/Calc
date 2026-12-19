package dev.teffun.calc.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.teffun.calc.R
import dev.teffun.calc.engine.EvalErrorReason
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.ui.CalcUiState
import dev.teffun.calc.ui.icons.CalcIcons
import dev.teffun.calc.ui.theme.CalcPalette
import kotlinx.coroutines.delay

@Composable
fun ExpressiveDisplay(
    state: CalcUiState,
    swipeToDelete: Boolean,
    onHistoryClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSwipeDelete: () -> Unit,
    onCopyResult: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    var showCopied by remember { mutableStateOf(false) }
    LaunchedEffect(state.copyNoticeTick) {
        if (state.copyNoticeTick == 0) return@LaunchedEffect
        showCopied = true
        delay(1250L)
        showCopied = false
    }

    val delete by rememberUpdatedState(onSwipeDelete)
    val swipeThresholdPx = with(density) { 46.dp.toPx() }

    val borderBrush = Brush.verticalGradient(
        0.0f to Color.Transparent,
        0.55f to Color.Transparent,
        1.0f to CalcPalette.DisplayBorder.copy(alpha = 0.85f)
    )

    val displayShape = RoundedCornerShape(
        topStart = 0.dp,
        topEnd = 0.dp,
        bottomStart = 34.dp,
        bottomEnd = 34.dp
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(displayShape)
            .background(CalcPalette.DisplaySurface)
            .border(width = 1.dp, brush = borderBrush, shape = displayShape)
            .then(
                if (swipeToDelete) {
                    Modifier.pointerInput(state.isEmpty, swipeThresholdPx) {
                        var dragAccum = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                if (state.isEmpty) return@detectHorizontalDragGestures
                                change.consume()
                                dragAccum += dragAmount
                                while (dragAccum <= -swipeThresholdPx) {
                                    dragAccum += swipeThresholdPx
                                    delete()
                                }
                            },
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 20.dp)
                .padding(top = 10.dp, bottom = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = onHistoryClick,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = CalcPalette.CardContainerHigh,
                        contentColor = Color(0xFFD0D4DC)
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = CalcIcons.History,
                        contentDescription = stringResource(R.string.cd_history),
                        modifier = Modifier.size(21.dp)
                    )
                }

                AnimatedVisibility(
                    visible = showCopied,
                    enter = fadeIn(tween(140)) + scaleIn(
                        initialScale = 0.88f,
                        animationSpec = spring(stiffness = 750f, dampingRatio = 0.8f)
                    ),
                    exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.92f)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(CalcPalette.KeyUtility)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.copied_notice),
                            color = CalcPalette.TextPrimary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }

                FilledTonalIconButton(
                    onClick = onSettingsClick,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = CalcPalette.CardContainerHigh,
                        contentColor = Color(0xFFD0D4DC)
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = CalcIcons.Settings,
                        contentDescription = stringResource(R.string.cd_settings),
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            DisplayCanvas(state, onCopyResult)
        }
    }
}

@Composable
private fun errorMessage(reason: EvalErrorReason): String = stringResource(
    when (reason) {
        EvalErrorReason.INVALID_EXPRESSION -> R.string.error_invalid_expression
        EvalErrorReason.DIVIDE_BY_ZERO -> R.string.error_divide_by_zero
        EvalErrorReason.TOO_LARGE -> R.string.error_too_large
        EvalErrorReason.INVALID_OPERATION -> R.string.error_invalid_operation
    }
)

private val blinkEase = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

@Composable
private fun DisplayCanvas(state: CalcUiState, onCopy: (String) -> Unit) {
    val value = state.previewOutcome as? EvalOutcome.Value
    val error = (state.previewOutcome as? EvalOutcome.Error)?.reason
    val content = DisplayContent(
        state.formattedExpression, state.previousExpression.orEmpty(),
        if (error != null) errorMessage(error) else value?.formatted.orEmpty(),
        error != null, state.lastRoundedFlag || value?.isRounded == true,
        state.justEvaluated, state.editTick, state.tokens.firstOrNull()?.id,
        state.restoreTick, state.clearTick
    )
    val font = remember { DisplayFont() }
    var frame by remember { mutableStateOf(font.scene(content)) }
    var lastCommit by remember { mutableStateOf<Long?>(null) }
    val blink = remember { Animatable(1f) }
    LaunchedEffect(content) {
        val target = font.scene(content, frame)
        if (target != frame) {
            if (target.copy(firstTokenId = frame.firstTokenId) == frame) {
                frame = target
                return@LaunchedEffect
            }
            val now = withFrameNanos { it }
            val rapid = target.committed && frame.restoreTick == target.restoreTick &&
                lastCommit?.let { now - it < 140_000_000L } == true
            lastCommit = now.takeIf { target.committed }
            val motion = DisplayMotion(font, frame, target, rapid)
            AnimationState(0f, lastFrameTimeNanos = now).animateTo(
                motion.duration.toFloat(), tween(motion.duration, easing = LinearEasing),
                sequentialAnimation = true
            ) {
                frame = motion.at(this.value)
            }
        }
    }
    LaunchedEffect(content.edit, content.expression, content.committed) {
        if (content.committed) return@LaunchedEffect
        blink.snapTo(1f)
        delay(600)
        while (true) {
            blink.animateTo(0f, tween(300, easing = blinkEase))
            delay(200)
            blink.animateTo(1f, tween(300, easing = blinkEase))
            delay(200)
        }
    }

    Box(Modifier.fillMaxWidth().height(164.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val scene = frame
            drawLineOfText(font, scene.upper, scene, blink.value)
            drawLineOfText(font, scene.main, scene, blink.value)
            drawLineOfText(font, scene.lower, scene, blink.value)
        }
        Column(Modifier.matchParentSize()) {
            DisplayRegion(Modifier.weight(34f), { content.history })
            DisplayRegion(Modifier.weight(82f), {
                val visible = frame.main.run.text
                if (content.committed && content.rounded) "≈ $visible" else visible
            }, content.expression.takeIf { content.committed }, onCopy)
            DisplayRegion(Modifier.weight(48f), {
                if (value?.isRounded == true) "≈ ${value.formatted}" else content.preview
            }, value?.formatted, onCopy)
        }
    }
}

@Composable
private fun DisplayRegion(
    modifier: Modifier,
    label: () -> String,
    copy: String? = null,
    onCopy: (String) -> Unit = {}
) {
    Spacer(modifier.fillMaxWidth().semantics {
        val visible = label()
        if (visible.isNotEmpty()) text = AnnotatedString(visible)
    }.then(
        if (copy == null) Modifier else Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null
        ) { onCopy(copy) }
    ))
}

private fun DrawScope.drawLineOfText(font: DisplayFont, line: Line, scene: Scene, blink: Float) {
    line.outgoing?.let { drawLineOfText(font, it, scene, blink) }
    val cells = line.run.cells
    if ((line.opacity <= 0f || cells.isEmpty()) && line.caret == 0f) return
    val unit = minOf(density, size.height / 164f, size.width / 80f)
    if (unit <= 0f) return
    val y = line.y * unit
    val end = size.width - line.inset * unit
    val start = (3f + 25f * line.approx) * unit
    val digit = font.mark('0')
    val canvas = drawContext.canvas.nativeCanvas
    val paint = font.paint
    val history = line.y == 14f && !line.editable && cells.size > 36
    val columns = when {
        line.editable -> ROW_LENGTH
        history -> (cells.size + 1) / 2
        else -> maxOf(1, cells.size)
    }
    val lastRow = (cells.size - 1).coerceAtLeast(0) / columns
    val fold = if (lastRow == 0) 0f else (cells[lastRow * columns].visible * 2f).coerceAtMost(1f)
    val rows = (lastRow - 1 + fold).coerceAtLeast(0f)
    val pitch = (if (history) 14f else minOf(28f, 68f / rows.coerceAtLeast(1f))) * unit
    val bottom = y + rows * pitch / 2f
    var widest = 1f
    for (row in 0..lastRow) {
        var width = 0f
        for (i in row * columns until minOf(cells.size, (row + 1) * columns)) width += cells[i].width
        widest = maxOf(widest, width)
    }
    // Fit follows the damped advances, including partial grouping gaps and new rows.
    val fit = (end - start) / widest
    val cap = line.em * unit
    val rowLimit = cap + (minOf(cap, pitch) - cap) * rows.coerceAtMost(1f)
    val scale = minOf(rowLimit / paint.textSize, fit)
    if (line.approx > 0f && cells.isNotEmpty()) {
        val mark = font.mark('≈')
        paint.color = CalcPalette.TextSecondary.copy(alpha = line.opacity * line.approx).toArgb()
        val markScale = 22f * unit / paint.textSize
        canvas.save()
        canvas.translate(maxOf(11f * unit, end - widest * scale - 14f * unit), y)
        canvas.scale(markScale, markScale)
        canvas.drawText(mark.text, -mark.advance / 2f, -mark.center, paint)
        canvas.restore()
    }
    paint.color = line.color.toArgb()
    for (row in 0..lastRow) {
        val first = row * columns
        val limit = minOf(cells.size, first + columns)
        val baseline = bottom - (rows - row) * pitch - digit.center * scale
        canvas.save()
        canvas.translate(end, baseline)
        canvas.scale(scale, scale)
        var right = 0f
        for (i in limit - 1 downTo first) {
            val cell = cells[i]
            val visible = if (i == first && row > 0) (cell.visible * 2f - 1f).coerceAtLeast(0f) else cell.visible
            val x = right - visible * cell.advance
            val mark = cell.mark
            val old = cell.previous
            val alpha = line.opacity * visible * cell.ink
            if (visible < 1f || old != null) {
                canvas.save()
                if (cell.travel != 0f) {
                    val half = maxOf(mark.height, old?.height ?: 0f) * 0.55f
                    canvas.clipRect(x, mark.center - half, right, mark.center + half)
                } else canvas.clipRect(x, -paint.textSize, right, paint.textSize)
            }
            if (old == null) {
                canvas.drawMark(font, mark, x, 0f, alpha)
            } else {
                val shift = cell.travel * mark.height
                val fade = ((cell.blend - 0.12f) / 0.56f).coerceIn(0f, 1f)
                canvas.drawMark(font, old, x, shift * cell.blend, alpha * (1f - fade))
                canvas.drawMark(font, mark, x, shift * (cell.blend - 1f), alpha * fade)
            }
            if (visible < 1f || old != null) canvas.restore()
            right = x - cell.gap
        }
        canvas.restore()
    }
    if (line.caret > 0f && blink > 0f) {
        val height = digit.height * scale * scene.pen * blink * line.caret
        val width = minOf(2.4f * unit, height)
        drawRoundRect(CalcPalette.KeyEquals.copy(alpha = line.caret),
            Offset(end + 4f * unit, bottom - height / 2f),
            Size(width, height), CornerRadius(width / 2f))
    }
}

private fun android.graphics.Canvas.drawMark(font: DisplayFont, mark: Mark, x: Float, dy: Float, alpha: Float) {
    val paint = font.paint
    paint.alpha = (255f * alpha + 0.5f).toInt().coerceIn(0, 255)
    if (mark.scale == 1f) {
        drawText(mark.glyph, x + mark.inset, dy, paint)
    } else {
        save()
        translate(x + mark.inset, dy + mark.baseline)
        scale(mark.scale, mark.scale)
        drawText(mark.glyph, 0f, 0f, paint)
        restore()
    }
}
