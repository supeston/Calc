package dev.teffun.calc.ui.components

import android.graphics.Rect
import android.os.Build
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.SizeTransform
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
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
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.teffun.calc.R
import dev.teffun.calc.engine.AnswerForm
import dev.teffun.calc.engine.EvalErrorReason
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.ui.CalcUiState
import dev.teffun.calc.ui.icons.CalcIcons
import dev.teffun.calc.ui.theme.CalcPalette
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.floor

@Composable
fun ExpressiveDisplay(
    state: CalcUiState,
    swipeToDelete: Boolean,
    onHistoryClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSwipeDelete: () -> Unit,
    onCopyResult: (String) -> Unit,
    modifier: Modifier = Modifier,
    actions: DisplayActions = DisplayActions()
) {
    val input = remember { InputGeometry() }
    val latestActions by rememberUpdatedState(actions)
    val latestState by rememberUpdatedState(state)
    var displayOrigin by remember { mutableStateOf(Offset.Zero) }

    var showCopied by remember { mutableStateOf(false) }
    LaunchedEffect(state.copyNoticeTick) {
        if (state.copyNoticeTick == 0) return@LaunchedEffect
        showCopied = true
        delay(1250L)
        showCopied = false
    }

    val delete by rememberUpdatedState(onSwipeDelete)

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
            .onGloballyPositioned { displayOrigin = it.positionInRoot() }
            .pointerInput(swipeToDelete) {
                try {
                    displayGestures(input, { latestState }, { latestActions }, { delete() }, swipeToDelete)
                } finally {
                    input.scrubbing = false
                }
            }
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
                    visible = showCopied || state.isEmpty && actions.paste != null,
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
                            .then(if (!showCopied && state.isEmpty && actions.paste != null) {
                                Modifier.clickable {
                                    actions.tick()
                                    actions.paste.invoke()
                                }
                            } else Modifier)
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = stringResource(if (showCopied) R.string.copied_notice else R.string.paste),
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

            DisplayCanvas(state, onCopyResult, actions, input, displayOrigin)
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
private fun DisplayCanvas(
    state: CalcUiState, onCopy: (String) -> Unit, actions: DisplayActions,
    input: InputGeometry, displayOrigin: Offset
) {
    val value = state.previewOutcome as? EvalOutcome.Value
    val error = (state.previewOutcome as? EvalOutcome.Error)?.reason
    val live = state.liveAnswer
    val answer = state.answer
    val delta = live?.delta
    var deltaCopied by remember(live, state.answerIndex) { mutableStateOf(false) }
    val hint = when {
        live == null -> null
        deltaCopied -> if (answer?.approximate == true) "≈" else "⇄"
        state.answerIndex == 0 -> live.hint
        answer?.approximate == true -> "≈"
        else -> "⇄"
    }
    val reserve = if (hint == null) 0f else (hint.length * 8f + 28f).coerceIn(50f, 108f)
    val mainText = if (state.justEvaluated && answer != null) answer.text else state.formattedExpression
    val previewText = if (!state.justEvaluated && answer != null) answer.text else value?.formatted
    val result = answer?.takeIf { state.justEvaluated && it !is AnswerForm.Linear }
    val remainder = result as? AnswerForm.Remainder
    val content = DisplayContent(
        mainText, state.previousExpression.orEmpty(),
        if (error != null) errorMessage(error) else previewText.orEmpty(),
        error != null, live == null && (state.lastRoundedFlag || value?.isRounded == true),
        state.justEvaluated, state.editTick, state.tokens.firstOrNull()?.id,
        state.restoreTick, state.clearTick, reserve, state.answerIndex,
        result, state.resultLabel.takeIf { result != null }
    )
    val font = remember { DisplayFont() }
    val scrubbing = input.scrubbing && !state.justEvaluated
    val targetMain = remember(content.expression, content.committed, content.badge, content.result) {
        font.scene(content).main
    }
    var frame by remember { mutableStateOf(font.scene(content)) }
    // Post-equals edits always start from the decimal operand, even mid-transition.
    val decimal = frame.decimal?.takeIf { frame.resultEdit != content.edit }
    val scene = if (decimal == null) frame else frame.copy(
        main = decimal, lower = Line(font.line(""), 143f, 30f, CalcPalette.TextSecondary),
        answerIndex = 0, decimal = null, resultEdit = null
    )
    var lastCommit by remember { mutableStateOf<Long?>(null) }
    val blink = remember { Animatable(1f) }
    LaunchedEffect(content, scrubbing) {
        if (decimal != null) frame = scene
        val target = font.scene(content, frame)
        if (scrubbing) frame = frame.copy(main = target.main)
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
    LaunchedEffect(content.edit, content.expression, content.committed, scrubbing) {
        if (content.committed || scrubbing) return@LaunchedEffect
        blink.snapTo(1f)
        delay(600)
        while (true) {
            blink.animateTo(0f, tween(300, easing = blinkEase))
            delay(200)
            blink.animateTo(1f, tween(300, easing = blinkEase))
            delay(200)
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth().height(164.dp).testTag("display")
        .onGloballyPositioned { input.origin = it.positionInRoot() - displayOrigin }) {
        BoxWithConstraints(Modifier.matchParentSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
            val width = constraints.maxWidth.toFloat()
            val unit = minOf(LocalDensity.current.density, constraints.maxHeight / 164f, width / 80f)
            if (unit <= 0f) return@BoxWithConstraints
            val target = remember(targetMain, width, unit) {
                LineLayout(targetMain, width, unit, font.paint.textSize)
            }
            androidx.compose.runtime.SideEffect { input.layout = target }
            val destination = target.caret(state.cursor)
            val position = remember { Animatable(destination, Offset.VectorConverter) }
            LaunchedEffect(destination, scrubbing) {
                if (scrubbing) position.snapTo(destination)
                else position.animateTo(destination, spring(stiffness = 850f, dampingRatio = 0.93f))
            }
            val layer = Modifier.matchParentSize()
            val caret = { if (scrubbing) 0f else blink.value * scene.pen }
            DisplayLine(font, scene.upper, width, unit, 2.5f, layer, caret)
            DisplayLine(font, if (scrubbing) targetMain else scene.main, width, unit, 4f, layer, caret) { position.value }
            DisplayLine(font, scene.lower, width, unit, 0f, layer, caret)
        }
        Column(Modifier.matchParentSize()) {
            DisplayRegion(Modifier.weight(34f).testTag("upper"), { content.history },
                content.history.takeIf { it.isNotEmpty() && state.settings.showSteps }) {
                actions.tick()
                actions.steps()
            }
            DisplayRegion(Modifier.weight(82f).testTag("main"), {
                val visible = if (scrubbing || result != null) content.expression else scene.main.run.text
                if (content.committed && content.rounded) "≈ $visible" else visible
            }, content.expression.takeIf { content.committed }, onCopy)
            DisplayRegion(Modifier.weight(48f).testTag("preview"), {
                remainder?.detail ?: if (!content.committed && content.rounded) "≈ ${content.preview}" else content.preview
            }, remainder?.text ?: previewText, onCopy)
        }
        val badgeHeight = minOf(48.dp, maxHeight * (48f / 164f))
        val badgeY = androidx.compose.animation.core.animateDpAsState(
            if (state.justEvaluated) maxHeight * (75f / 164f) - badgeHeight / 2 else maxHeight - badgeHeight,
            spring(stiffness = 600f, dampingRatio = 0.92f), label = "answerBadgeY"
        )
        var lastHint by remember { mutableStateOf("") }
        if (hint != null) androidx.compose.runtime.SideEffect { lastHint = hint }
        val hintLimit = minOf(108.dp, maxWidth * 0.35f)
        AnimatedVisibility(
            visible = hint != null,
            modifier = Modifier.absoluteOffset { IntOffset(0, badgeY.value.roundToPx()) },
            enter = fadeIn(tween(140)) + scaleIn(spring(0.84f, 750f), initialScale = 0.85f),
            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.9f)
        ) {
            val copyChange = delta != null && state.answerIndex == 0 && !deltaCopied
            val description = stringResource(if (copyChange) R.string.copy_delta else R.string.cycle_answer)
            Box(
                Modifier.height(badgeHeight).widthIn(min = minOf(48.dp, hintLimit), max = hintLimit)
                    .testTag("answerBadge")
                    .semantics { contentDescription = description }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        if (copyChange) {
                            onCopy(delta)
                            deltaCopied = live.forms.size > 1
                        } else {
                            actions.tick()
                            actions.cycle()
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                AnimatedContent(
                    targetState = hint ?: lastHint,
                    contentAlignment = Alignment.CenterStart,
                    transitionSpec = {
                        (fadeIn(tween(130, 60)) + scaleIn(spring(0.88f, 700f), initialScale = 0.9f))
                            .togetherWith(fadeOut(tween(100)) + scaleOut(targetScale = 0.9f))
                            .using(SizeTransform(clip = false) { _, _ -> ExpressiveSizeSpring })
                    }, label = "answerHint"
                ) { label ->
                    Text(label, color = CalcPalette.TextSecondary, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontSize = when {
                            label.length == 1 -> 20.sp
                            label.length >= 10 -> 12.sp
                            else -> 14.sp
                        },
                            fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum,lnum"),
                        modifier = Modifier.clip(CircleShape).background(CalcPalette.DisplayHighlight)
                            .padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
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

@Composable
private fun DisplayLine(
    font: DisplayFont, line: Line, width: Float, unit: Float, blurDp: Float,
    modifier: Modifier, blinkLevel: () -> Float, caretPosition: (() -> Offset)? = null
) {
    line.outgoing?.let { DisplayLine(font, it, width, unit, blurDp, modifier, blinkLevel) }
    if (line.sharpness < 1f) {
        if (line.sharpness > 0f) Box(modifier.graphicsLayer {
            transformOrigin = TransformOrigin(1f, line.y * unit / size.height)
            focusLayer(line.sharpness, blurDp, line.sharpness)
        }) {
            DisplayLine(font, line.copy(sharpness = 1f, outgoing = null), width, unit, blurDp,
                Modifier.matchParentSize(), blinkLevel)
        }
        return
    }
    val cells = line.run.cells
    if ((line.opacity <= 0f || cells.isEmpty()) && line.caret == 0f) return
    val digit = font.mark('0')
    val paint = font.paint
    val layout = LineLayout(line, width, unit, paint.textSize)
    val y = layout.y
    val end = layout.end
    val columns = layout.columns
    val lastRow = layout.lastRow
    val rows = layout.rows
    val pitch = layout.pitch
    val bottom = layout.bottom
    val widest = layout.widest
    val scale = layout.scale
    if (line.mixed != null) {
        MixedNumber(font, line, layout, modifier)
        return
    }
    Canvas(modifier) {
        val canvas = drawContext.canvas.nativeCanvas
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
            val baseline = bottom - (rows - row) * pitch - digit.center * scale
            canvas.save()
            canvas.translate(end, baseline)
            canvas.scale(scale, scale)
            cells.forEachSlot(row, columns) { cell, x, visible ->
                if (cell.focus == null) {
                    canvas.drawSlot(font, cell, x, visible, line.opacity, preview = blurDp == 0f)
                }
            }
            canvas.restore()
        }
        val blink = blinkLevel()
        if (line.caret > 0f && blink > 0f) {
            val height = digit.height * scale * blink * line.caret
            val width = minOf(2.4f * unit, height)
            val point = caretPosition?.invoke() ?: Offset(end + 4f * unit, bottom)
            drawRoundRect(CalcPalette.KeyEquals.copy(alpha = line.caret),
                Offset(point.x, point.y - height / 2f),
                Size(width, height), CornerRadius(width / 2f))
        }
    }
    if (cells.none { it.focus != null }) return
    val measurer = rememberTextMeasurer(cacheSize = 24)
    for (row in 0..lastRow) {
        val baseline = bottom - (rows - row) * pitch - digit.center * scale
        cells.forEachSlot(row, columns) { cell, x, visible ->
            val focus = cell.focus ?: return@forEachSlot
            val origin = Offset(end + x * scale, baseline)
            val opacity = line.opacity * visible
            if (focus.outgoing > 0f && cell.previous != null) {
                FocusGlyph(measurer, font, cell.previous, origin, scale, line.color, opacity, if (blurDp == 0f) 2.5f else blurDp, focus.outgoing)
            }
            if (focus.incoming > 0f) {
                FocusGlyph(measurer, font, cell.mark, origin, scale, line.color, opacity, if (blurDp == 0f) 2.5f else blurDp, focus.incoming)
            }
        }
    }
}

@Composable
private fun MixedNumber(font: DisplayFont, line: Line, layout: LineLayout, modifier: Modifier) {
    val mixed = requireNotNull(line.mixed)
    val paint = font.paint
    val digit = font.mark('0')
    // Work in the font's design units so the bar, gaps and both sizes scale together.
    val partScale = 0.6f
    val (top, bottom) = remember(font, mixed) {
        fun ink(text: String) = Rect().also { paint.getTextBounds(text, 0, text.length, it) }
        ink(mixed.numerator) to ink(mixed.denominator)
    }
    val bar = maxOf(top.width(), bottom.width()) * partScale + paint.textSize * 0.09f
    val stroke = paint.textSize * 0.044f
    val gap = paint.textSize * 0.25f
    val offset = digit.height * partScale / 2f + paint.textSize * 0.105f
    val scale = layout.fit(layout.widest + gap + bar)
    Canvas(modifier) {
        val canvas = drawContext.canvas.nativeCanvas
        paint.color = line.color.toArgb()
        canvas.save()
        canvas.translate(layout.end, layout.y)
        canvas.scale(scale, scale)
        line.run.cells.forEachSlot(0, layout.columns) { cell, x, _ ->
            val center = if (cell.mark.char == '−') cell.mark.center else digit.center
            canvas.drawMark(font, cell.mark, x - gap - bar, -center, line.opacity)
        }
        canvas.drawRoundRect(-bar, -stroke / 2, 0f, stroke / 2, stroke / 2, stroke / 2, paint)
        canvas.translate(-bar / 2, 0f)
        canvas.scale(partScale, partScale)
        canvas.drawText(mixed.numerator, -top.exactCenterX(), -offset / partScale - digit.center, paint)
        canvas.drawText(mixed.denominator, -bottom.exactCenterX(), offset / partScale - digit.center, paint)
        canvas.restore()
    }
}

// The canvas and temporary layers share the same unrounded, right-to-left advances.
private inline fun List<Cell>.forEachSlot(row: Int, columns: Int, draw: (Cell, Float, Float) -> Unit) {
    val first = row * columns
    val limit = minOf(size, first + columns)
    var right = 0f
    for (i in limit - 1 downTo first) {
        val cell = get(i)
        val visible = if (i == first && row > 0) (cell.visible * 2f - 1f).coerceAtLeast(0f) else cell.visible
        val x = right - visible * cell.advance
        draw(cell, x, visible)
        right = x - cell.gap
    }
}

@Composable
private fun FocusGlyph(
    measurer: TextMeasurer, font: DisplayFont, mark: Mark, origin: Offset, scale: Float,
    color: Color, opacity: Float, blurDp: Float, level: Float
) {
    val density = LocalDensity.current
    val text = remember(measurer, density, mark.glyph) {
        measurer.measure(
            mark.glyph,
            style = TextStyle(
                fontSize = with(density) { font.paint.textSize.toSp() },
                fontFeatureSettings = font.paint.fontFeatureSettings,
                textMotion = TextMotion.Animated
            )
        )
    }
    // RenderEffect operates on a finite offscreen buffer even with clip disabled.
    // Leave three blur radii on all sides and preserve the fractional baseline inside.
    val halo = ceil(3f * blurDp * density.density) + 2f
    val center = origin + Offset(mark.advance / 2f, mark.center) * scale
    val left = floor(origin.x - halo)
    val top = floor(center.y - mark.height * scale / 2f - halo)
    val w = ceil(mark.advance * scale + halo * 2f) + 1f
    val h = ceil(mark.height * scale + halo * 2f) + 1f
    val factor = scale * mark.scale
    val local = origin - Offset(left, top) + Offset(mark.inset, mark.baseline) * scale
    Canvas(
        Modifier.absoluteOffset(with(density) { left.toDp() }, with(density) { top.toDp() })
            .size(with(density) { w.toDp() }, with(density) { h.toDp() })
            .graphicsLayer {
                clip = false
                translationY = 0f
                transformOrigin = TransformOrigin((center.x - left) / w, (center.y - top) / h)
                focusLayer(level, blurDp, opacity)
            }
    ) {
        scale(factor, pivot = Offset.Zero) {
            drawText(text, color, topLeft = local / factor - Offset(0f, text.firstBaseline))
        }
    }
}

private fun GraphicsLayerScope.focusLayer(level: Float, blurDp: Float, opacity: Float) {
    alpha = level * opacity
    scaleX = 0.94f + 0.06f * level
    scaleY = scaleX
    val radius = blurDp * (1f - level)
    renderEffect = if (Build.VERSION.SDK_INT >= 31 && radius >= 0.25f) {
        val px = radius.dp.toPx()
        BlurEffect(px, px, TileMode.Decal)
    } else null
}

private fun android.graphics.Canvas.drawSlot(
    font: DisplayFont, cell: Cell, x: Float, visible: Float, opacity: Float, preview: Boolean
) {
    val mark = cell.mark
    val old = if (preview) cell.previous else null
    val alpha = opacity * visible
    if (visible < 1f || old != null) {
        save()
        clipRect(x, -font.paint.textSize, x + visible * cell.advance, font.paint.textSize)
    }
    if (old == null) {
        drawMark(font, mark, x, 0f, alpha)
    } else {
        // Only the gray live preview retains its original numeric transition.
        val shift = when {
            !old.glyph.single().isDigit() || !mark.glyph.single().isDigit() -> 0f
            old.glyph < mark.glyph -> -0.28f
            else -> 0.28f
        } * mark.height
        if (shift != 0f) {
            val half = maxOf(mark.height, old.height) * 0.55f
            clipRect(x, mark.center - half, x + visible * cell.advance, mark.center + half)
        }
        val fade = ((cell.blend - 0.12f) / 0.56f).coerceIn(0f, 1f)
        drawMark(font, old, x, shift * cell.blend, alpha * (1f - fade))
        drawMark(font, mark, x, shift * (cell.blend - 1f), alpha * fade)
    }
    if (visible < 1f || old != null) restore()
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
