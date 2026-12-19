package dev.teffun.calc.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.teffun.calc.R
import dev.teffun.calc.engine.DisplayGlyph
import dev.teffun.calc.engine.DisplayGlyphKind
import dev.teffun.calc.engine.EvalErrorReason
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.ui.CalcUiState
import dev.teffun.calc.ui.icons.CalcIcons
import dev.teffun.calc.ui.theme.CalcPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// Exact VS Code timings from src/vs/editor/browser/viewParts/viewCursors/viewCursors.css & viewCursors.ts
private val VsCodeCaretEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f)
private val VsCodeExpandEase = CubicBezierEasing(0.42f, 0.0f, 0.58f, 1.0f)
private val EnterEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val ExitEase = CubicBezierEasing(0.4f, 0f, 1f, 1f)

private const val VSCODE_CARET_MOVE_MS = 80
private const val VSCODE_BLINK_DELAY_MS = 500L
private const val VSCODE_EXPAND_HOLD_MS = 100L
private const val VSCODE_EXPAND_SWEEP_MS = 300

private data class RenderedGlyph(
    val glyph: DisplayGlyph,
    val isExiting: Boolean = false,
    val startVisible: Boolean = false,
    val exitByClear: Boolean = false
)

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
    val scope = rememberCoroutineScope()

    val commitGlow = remember { Animatable(0f) }
    val heroScale = remember { Animatable(1f) }
    val heroOffsetY = remember { Animatable(0f) }
    LaunchedEffect(state.commitTick) {
        if (state.commitTick == 0) return@LaunchedEffect
        launch {
            commitGlow.snapTo(1f)
            commitGlow.animateTo(0f, tween(340, easing = EnterEase))
        }
        launch {
            heroScale.snapTo(0.93f)
            heroScale.animateTo(1f, spring(stiffness = 620f, dampingRatio = 0.80f))
        }
        launch {
            heroOffsetY.snapTo(with(density) { 12.dp.toPx() })
            heroOffsetY.animateTo(0f, spring(stiffness = 620f, dampingRatio = 0.85f))
        }
    }

    var showCopied by remember { mutableStateOf(false) }
    LaunchedEffect(state.copyNoticeTick) {
        if (state.copyNoticeTick == 0) return@LaunchedEffect
        showCopied = true
        delay(1250L)
        showCopied = false
    }

    var dragAccum by remember { mutableFloatStateOf(0f) }
    val dragOffset = remember { Animatable(0f) }
    val swipeThresholdPx = with(density) { 46.dp.toPx() }

    val surfaceFill = lerp(
        CalcPalette.DisplaySurface,
        CalcPalette.DisplayHighlight,
        commitGlow.value * 0.85f
    )
    val borderBrush = Brush.verticalGradient(
        0.0f to Color.Transparent,
        0.55f to Color.Transparent,
        1.0f to CalcPalette.DisplayBorder.copy(alpha = 0.85f + commitGlow.value * 0.15f)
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
            .background(surfaceFill)
            .border(width = 1.dp, brush = borderBrush, shape = displayShape)
            .then(
                if (swipeToDelete) {
                    Modifier.pointerInput(state.isEmpty) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccum = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                if (state.isEmpty) return@detectHorizontalDragGestures
                                change.consume()
                                dragAccum += dragAmount
                                val clamped = dragAccum.coerceIn(-swipeThresholdPx * 1.15f, 12f)
                                scope.launch { dragOffset.snapTo(clamped * 0.24f) }
                                if (dragAccum <= -swipeThresholdPx) {
                                    dragAccum = 0f
                                    onSwipeDelete()
                                }
                            },
                            onDragEnd = {
                                scope.launch {
                                    dragOffset.animateTo(0f, spring(stiffness = 700f, dampingRatio = 0.78f))
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    dragOffset.animateTo(0f, spring(stiffness = 700f, dampingRatio = 0.78f))
                                }
                            }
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                AnimatedContent(
                    targetState = state.previousExpression,
                    transitionSpec = {
                        (fadeIn(tween(180)) + slideInVertically(
                            animationSpec = spring(stiffness = 680f, dampingRatio = 0.85f)
                        ) { it / 2 }) togetherWith (fadeOut(tween(120)) + slideOutVertically { -it / 3 })
                    },
                    label = "prevExpr"
                ) { prev ->
                    if (prev != null) {
                        Text(
                            text = prev,
                            color = CalcPalette.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Normal,
                                fontFeatureSettings = "tnum, lnum"
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val scrollState = rememberScrollState()
            LaunchedEffect(state.glyphs.size, state.commitTick) {
                scrollState.animateScrollTo(scrollState.maxValue)
            }

            val copyTarget = if (state.justEvaluated && state.formattedExpression.isNotEmpty()) {
                state.formattedExpression
            } else {
                null
            }

            val renderedGlyphs = remember {
                mutableStateListOf<RenderedGlyph>().apply {
                    addAll(state.glyphs.map { RenderedGlyph(glyph = it, startVisible = true) })
                }
            }
            var lastClearTick by remember { mutableIntStateOf(state.clearTick) }
            val glyphRightEdges = remember { mutableStateMapOf<Long, Float>() }
            var rowWidthPx by remember { mutableFloatStateOf(0f) }

            LaunchedEffect(state.glyphs, state.clearTick) {
                val cleared = state.clearTick != lastClearTick
                lastClearTick = state.clearTick
                val liveById = state.glyphs.associateBy { it.id }

                val merged = ArrayList<RenderedGlyph>(renderedGlyphs.size + state.glyphs.size)
                var liveCursor = 0
                val existingLiveIds = renderedGlyphs.asSequence().filter { !it.isExiting }.map { it.glyph.id }.toSet()

                for (item in renderedGlyphs) {
                    val live = liveById[item.glyph.id]
                    if (live != null) {
                        while (liveCursor < state.glyphs.size && state.glyphs[liveCursor].id != live.id) {
                            val incoming = state.glyphs[liveCursor]
                            if (incoming.id !in existingLiveIds) {
                                merged.add(RenderedGlyph(glyph = incoming, startVisible = false))
                            }
                            liveCursor++
                        }
                        merged.add(item.copy(glyph = live, isExiting = false, exitByClear = false))
                        if (liveCursor < state.glyphs.size && state.glyphs[liveCursor].id == live.id) {
                            liveCursor++
                        }
                    } else {
                        merged.add(item.copy(isExiting = true, exitByClear = item.exitByClear || cleared))
                    }
                }
                while (liveCursor < state.glyphs.size) {
                    val incoming = state.glyphs[liveCursor]
                    if (incoming.id !in existingLiveIds) {
                        merged.add(RenderedGlyph(glyph = incoming, startVisible = false))
                    }
                    liveCursor++
                }

                renderedGlyphs.clear()
                renderedGlyphs.addAll(merged)
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .graphicsLayer {
                        translationX = dragOffset.value
                        translationY = heroOffsetY.value
                        scaleX = heroScale.value
                        scaleY = heroScale.value
                    }
                    .then(
                        if (copyTarget != null) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onCopyResult(copyTarget) }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.CenterEnd
            ) {
                val estimatedUnits = state.glyphs.sumOf { g ->
                    when (g.kind) {
                        DisplayGlyphKind.DIGIT -> 0.67
                        DisplayGlyphKind.DECIMAL -> 0.28
                        DisplayGlyphKind.OPERATOR -> 0.72
                        DisplayGlyphKind.PAREN -> 0.36
                        DisplayGlyphKind.PERCENT -> 0.84
                        DisplayGlyphKind.GROUP_SPACE -> 0.16
                    }
                }.toFloat()
                val reservedDp = (if (state.justEvaluated && state.lastRoundedFlag) 52f else 14f) + 12f
                val availDp = (maxWidth.value - reservedDp).coerceAtLeast(120f)
                val targetFontSp = if (estimatedUnits <= 0.1f) {
                    62f
                } else {
                    (availDp / estimatedUnits).coerceIn(26f, 62f)
                }
                val animatedFontSp by animateFloatAsState(
                    targetValue = targetFontSp,
                    animationSpec = spring(stiffness = 620f, dampingRatio = 0.84f),
                    label = "exprFontSize"
                )

                val showPlaceholder = state.glyphs.isEmpty()
                val placeholderProgress by animateFloatAsState(
                    targetValue = if (showPlaceholder) 1f else 0f,
                    animationSpec = tween(
                        durationMillis = if (showPlaceholder) 160 else 110,
                        easing = if (showPlaceholder) EnterEase else ExitEase
                    ),
                    label = "placeholderProgress"
                )

                val placeholderShiftPx = with(density) { -10.dp.toPx() }
                val caretWidthPx = with(density) { 2.5.dp.toPx() }
                val caretGapPx = with(density) { 4.5.dp.toPx() }
                val caretEndPadPx = with(density) { 3.dp.toPx() }

                val caretTargetHeightDp = (animatedFontSp * 0.68f).coerceIn(24f, 42f)
                val caretTargetHeightPx = with(density) { caretTargetHeightDp.dp.toPx() }

                val lastLiveId = state.glyphs.lastOrNull()?.id
                val lastLiveRightEdge = lastLiveId?.let { glyphRightEdges[it] }
                val targetOffsetFromRightPx = if (lastLiveId == null || lastLiveRightEdge == null || rowWidthPx <= 0f) {
                    0f
                } else {
                    (rowWidthPx - lastLiveRightEdge - caretGapPx - caretWidthPx - caretEndPadPx).coerceAtLeast(0f)
                }

                val caretOffsetFromRightAnim = remember { Animatable(0f) }
                val caretHeightAnim = remember { Animatable(caretTargetHeightPx) }
                var caretInitialized by remember { mutableStateOf(false) }

                LaunchedEffect(targetOffsetFromRightPx, caretTargetHeightPx) {
                    if (!caretInitialized) {
                        caretOffsetFromRightAnim.snapTo(targetOffsetFromRightPx)
                        caretHeightAnim.snapTo(caretTargetHeightPx)
                        caretInitialized = true
                    } else {
                        launch {
                            caretOffsetFromRightAnim.animateTo(
                                targetValue = targetOffsetFromRightPx,
                                animationSpec = tween(durationMillis = VSCODE_CARET_MOVE_MS, easing = VsCodeCaretEase)
                            )
                        }
                        launch {
                            caretHeightAnim.animateTo(
                                targetValue = caretTargetHeightPx,
                                animationSpec = tween(durationMillis = VSCODE_CARET_MOVE_MS, easing = VsCodeCaretEase)
                            )
                        }
                    }
                }

                // Always-mounted placeholder "0" so 2 <-> 0 transitions smoothly without unmounting
                Text(
                    text = "0",
                    color = CalcPalette.TextPrimary.copy(alpha = 0.34f * placeholderProgress),
                    style = TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = animatedFontSp.sp,
                        fontWeight = FontWeight.Normal,
                        fontFeatureSettings = "tnum, lnum"
                    ),
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .graphicsLayer {
                            val p = placeholderProgress
                            alpha = if (p <= 0.005f) 0f else 1f
                            val s = 0.88f + 0.12f * p
                            scaleX = s
                            scaleY = s
                            translationX = (1f - p) * placeholderShiftPx
                        }
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scrollState),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Row(
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                rowWidthPx = coords.size.width.toFloat()
                            }
                            .padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        AnimatedVisibility(
                            visible = state.justEvaluated && state.lastRoundedFlag,
                            enter = fadeIn(tween(150)) + scaleIn(
                                initialScale = 0.84f,
                                animationSpec = spring(stiffness = 720f, dampingRatio = 0.82f)
                            ),
                            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.86f)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RoundedBadge(compact = true)
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                        }

                        renderedGlyphs.forEach { item ->
                            key(item.glyph.id) {
                                AnimatedDisplayGlyph(
                                    glyph = item.glyph,
                                    fontSizeSp = animatedFontSp,
                                    isResultMode = state.justEvaluated,
                                    isExiting = item.isExiting,
                                    startVisible = item.startVisible,
                                    exitByClear = item.exitByClear,
                                    onPositioned = { right ->
                                        glyphRightEdges[item.glyph.id] = right
                                    },
                                    onExitComplete = { id ->
                                        glyphRightEdges.remove(id)
                                        renderedGlyphs.removeAll { it.glyph.id == id && it.isExiting }
                                    }
                                )
                            }
                        }
                    }

                    VsCodeCaret(
                        active = !state.justEvaluated,
                        resetKey = state.editTick,
                        heightPx = caretHeightAnim.value,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 3.dp)
                            .graphicsLayer {
                                translationX = -caretOffsetFromRightAnim.value
                            }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val previewClickTarget = (state.previewOutcome as? EvalOutcome.Value)?.formatted
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .then(
                        if (previewClickTarget != null) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onCopyResult(previewClickTarget) }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.CenterEnd
            ) {
                val previewMode = when (state.previewOutcome) {
                    EvalOutcome.Empty -> 0
                    is EvalOutcome.Value -> 1
                    is EvalOutcome.Error -> 2
                }
                AnimatedContent(
                    targetState = previewMode,
                    transitionSpec = {
                        (fadeIn(tween(150, easing = EnterEase)) + slideInVertically(
                            animationSpec = tween(170, easing = EnterEase)
                        ) { (it * 0.25f).roundToInt() }) togetherWith
                            (fadeOut(tween(110, easing = ExitEase)) + slideOutVertically(
                                animationSpec = tween(110, easing = ExitEase)
                            ) { -(it * 0.18f).roundToInt() })
                    },
                    label = "previewMode"
                ) { mode ->
                    when (mode) {
                        2 -> {
                            val err = state.previewOutcome as? EvalOutcome.Error
                            if (err != null) {
                                Text(
                                    text = errorMessage(err.reason),
                                    color = CalcPalette.ErrorSoft,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Default,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        1 -> {
                            val valueOutcome = state.previewOutcome as? EvalOutcome.Value
                            if (valueOutcome != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    AnimatedVisibility(
                                        visible = valueOutcome.isRounded,
                                        enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.85f),
                                        exit = fadeOut(tween(90))
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            RoundedBadge(compact = false)
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                    }
                                    SlotRollingNumber(
                                        text = valueOutcome.formatted,
                                        color = CalcPalette.TextSecondary,
                                        fontSizeSp = when {
                                            valueOutcome.formatted.length <= 12 -> 30f
                                            valueOutcome.formatted.length <= 16 -> 25f
                                            else -> 21f
                                        }
                                    )
                                }
                            }
                        }
                        else -> Spacer(modifier = Modifier.height(1.dp))
                    }
                }
            }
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

@Composable
private fun AnimatedDisplayGlyph(
    glyph: DisplayGlyph,
    fontSizeSp: Float,
    isResultMode: Boolean,
    isExiting: Boolean,
    startVisible: Boolean,
    exitByClear: Boolean,
    onPositioned: (Float) -> Unit,
    onExitComplete: (Long) -> Unit
) {
    val progress = remember { Animatable(if (startVisible) 1f else 0f) }

    LaunchedEffect(isExiting) {
        if (isExiting) {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = if (exitByClear) 150 else 130, easing = ExitEase)
            )
            onExitComplete(glyph.id)
        } else if (progress.value < 1f) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 135, easing = EnterEase)
            )
        }
    }

    val isOp = glyph.kind == DisplayGlyphKind.OPERATOR
    val isParenOrPercent = glyph.kind == DisplayGlyphKind.PAREN || glyph.kind == DisplayGlyphKind.PERCENT
    val textColor = when {
        glyph.isTrailingOperator -> CalcPalette.TextPrimary.copy(alpha = 0.72f)
        isOp -> CalcPalette.TextSecondary
        isParenOrPercent -> CalcPalette.TextSecondary.copy(alpha = 0.88f)
        else -> CalcPalette.TextPrimary
    }
    val paddingH = if (isOp) 4.dp else 0.dp
    val density = LocalDensity.current
    val slidePx = with(density) { (if (exitByClear && isExiting) -8.dp else 8.dp).toPx() }

    Box(
        modifier = Modifier
            .onGloballyPositioned { coords ->
                if (!isExiting) {
                    onPositioned(coords.boundsInParent().right)
                }
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val p = progress.value.coerceIn(0f, 1f)
                val w = (placeable.width * p).roundToInt()
                layout(w, placeable.height) {
                    placeable.placeRelative(0, 0)
                }
            }
            .graphicsLayer {
                val p = progress.value.coerceIn(0f, 1f)
                alpha = p
                val s = 0.86f + 0.14f * p
                scaleX = s
                scaleY = s
                translationX = (1f - p) * slidePx
            }
            .padding(horizontal = paddingH)
    ) {
        if (glyph.kind == DisplayGlyphKind.GROUP_SPACE) {
            Spacer(modifier = Modifier.width((fontSizeSp * 0.14f).dp))
        } else if (isOp) {
            AnimatedContent(
                targetState = glyph.char,
                transitionSpec = {
                    val enter = fadeIn(tween(110)) + scaleIn(
                        initialScale = 0.78f,
                        animationSpec = spring(stiffness = 820f, dampingRatio = 0.74f)
                    )
                    val exit = fadeOut(tween(75)) + scaleOut(targetScale = 0.82f)
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "opMorph"
            ) { ch ->
                Text(
                    text = ch.toString(),
                    color = textColor,
                    style = TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = (fontSizeSp * 0.90f).sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum, lnum"
                    ),
                    maxLines = 1
                )
            }
        } else {
            val weight = if (isResultMode && glyph.kind == DisplayGlyphKind.DIGIT) {
                FontWeight.Medium
            } else {
                FontWeight.Normal
            }
            Text(
                text = glyph.char.toString(),
                color = textColor,
                style = TextStyle(
                    fontFamily = FontFamily.Default,
                    fontSize = if (isParenOrPercent) (fontSizeSp * 0.90f).sp else fontSizeSp.sp,
                    fontWeight = weight,
                    fontFeatureSettings = "tnum, lnum"
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SlotRollingNumber(
    text: String,
    color: Color,
    fontSizeSp: Float
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End
    ) {
        val chars = text.toList()
        chars.forEachIndexed { index, ch ->
            val rightSlotKey = chars.size - 1 - index
            key(rightSlotKey) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (fadeIn(tween(115)) + slideInVertically(
                            animationSpec = spring(stiffness = 850f, dampingRatio = 0.86f)
                        ) { (it * 0.22f).toInt() }) togetherWith
                            (fadeOut(tween(80)) + slideOutVertically { -(it * 0.18f).toInt() })
                    },
                    label = "slotDigit"
                ) { displayChar ->
                    if (displayChar == ExpressionEngine.GROUP_SEPARATOR) {
                        Spacer(modifier = Modifier.width((fontSizeSp * 0.18f).dp))
                    } else {
                        Text(
                            text = displayChar.toString(),
                            color = color,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = fontSizeSp.sp,
                                fontWeight = FontWeight.Normal,
                                fontFeatureSettings = "tnum, lnum"
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundedBadge(compact: Boolean) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(CalcPalette.CardContainerHigh)
            .padding(horizontal = if (compact) 10.dp else 7.dp, vertical = if (compact) 4.dp else 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "≈",
            color = CalcPalette.TextSecondary,
            style = TextStyle(
                fontFamily = FontFamily.Default,
                fontSize = if (compact) 20.sp else 15.sp,
                fontWeight = FontWeight.Medium
            )
        )
    }
}

/**
 * Port of VS Code's `editor.cursorBlinking: "expand"` + rounded line caret:
 * - Solid at scaleY=1 immediately after any edit/caret reset
 * - 500ms idle wait (ViewCursors.BLINK_INTERVAL)
 * - Alternating 0.5s ease-in-out keyframes: 0%-20% scaleY(1), 80%-100% scaleY(0)
 */
@Composable
private fun VsCodeCaret(
    active: Boolean,
    resetKey: Int,
    heightPx: Float,
    modifier: Modifier = Modifier
) {
    val scaleY = remember { Animatable(if (active) 1f else 0f) }

    LaunchedEffect(active, resetKey) {
        if (!active) {
            scaleY.animateTo(0f, tween(durationMillis = 150, easing = VsCodeExpandEase))
            return@LaunchedEffect
        }
        scaleY.snapTo(1f)
        delay(VSCODE_BLINK_DELAY_MS)
        while (true) {
            delay(VSCODE_EXPAND_HOLD_MS)
            scaleY.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = VSCODE_EXPAND_SWEEP_MS, easing = VsCodeExpandEase)
            )
            delay(VSCODE_EXPAND_HOLD_MS * 2)
            scaleY.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = VSCODE_EXPAND_SWEEP_MS, easing = VsCodeExpandEase)
            )
            delay(VSCODE_EXPAND_HOLD_MS)
        }
    }

    val heightDp = with(LocalDensity.current) { heightPx.coerceAtLeast(0f).toDp() }

    Box(
        modifier = modifier
            .width(2.5.dp)
            .height(heightDp)
            .graphicsLayer {
                this.scaleY = scaleY.value
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
            .clip(CircleShape)
            .background(CalcPalette.KeyEquals)
    )
}
