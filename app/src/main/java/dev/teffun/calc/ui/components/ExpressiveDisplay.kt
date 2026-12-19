package dev.teffun.calc.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.teffun.calc.engine.DisplayGlyph
import dev.teffun.calc.engine.DisplayGlyphKind
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.ui.CalcUiState
import dev.teffun.calc.ui.icons.CalcIcons
import dev.teffun.calc.ui.theme.CalcFontFamily
import dev.teffun.calc.ui.theme.CalcPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ExpressiveDisplay(
    state: CalcUiState,
    swipeToDelete: Boolean,
    expressiveMotion: Boolean,
    onHistoryClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSwipeDelete: () -> Unit,
    onCopyResult: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // Subtle tonal luminance pulse on "=" commit
    val commitGlow = remember { Animatable(0f) }
    val heroScale = remember { Animatable(1f) }
    val heroOffsetY = remember { Animatable(0f) }
    LaunchedEffect(state.commitTick) {
        if (state.commitTick == 0) return@LaunchedEffect
        launch {
            commitGlow.snapTo(1f)
            commitGlow.animateTo(
                targetValue = 0f,
                animationSpec = if (expressiveMotion) tween(340) else tween(160)
            )
        }
        if (expressiveMotion) {
            launch {
                heroScale.snapTo(0.91f)
                heroScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(stiffness = 620f, dampingRatio = 0.78f)
                )
            }
            launch {
                heroOffsetY.snapTo(with(density) { 14.dp.toPx() })
                heroOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(stiffness = 620f, dampingRatio = 0.84f)
                )
            }
        }
    }

    // Directional crisp collapse flash on AC / clear
    val clearShift = remember { Animatable(0f) }
    val clearFade = remember { Animatable(1f) }
    LaunchedEffect(state.clearTick) {
        if (state.clearTick == 0) return@LaunchedEffect
        launch {
            clearShift.snapTo(with(density) { -10.dp.toPx() })
            clearShift.animateTo(0f, spring(stiffness = 780f, dampingRatio = 0.86f))
        }
        launch {
            clearFade.snapTo(0.25f)
            clearFade.animateTo(1f, tween(150))
        }
    }

    // "Copied" transient status pill
    var showCopied by remember { mutableStateOf(false) }
    LaunchedEffect(state.copyNoticeTick) {
        if (state.copyNoticeTick == 0) return@LaunchedEffect
        showCopied = true
        delay(1250L)
        showCopied = false
    }

    // Swipe-left-to-delete gesture (classic iPhone calculator ergonomics)
    var dragAccum by remember { mutableFloatStateOf(0f) }
    val dragOffset = remember { Animatable(0f) }
    val swipeThresholdPx = with(density) { 46.dp.toPx() }

    val surfaceFill = lerp(
        CalcPalette.DisplaySurface,
        CalcPalette.DisplayHighlight,
        commitGlow.value * 0.85f
    )
    val borderBrush = Brush.verticalGradient(
        listOf(
            Color.Transparent,
            CalcPalette.DisplayBorder.copy(alpha = 0.85f + commitGlow.value * 0.15f)
        )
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
                                    dragOffset.animateTo(
                                        0f,
                                        spring(stiffness = 700f, dampingRatio = 0.78f)
                                    )
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    dragOffset.animateTo(
                                        0f,
                                        spring(stiffness = 700f, dampingRatio = 0.78f)
                                    )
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
                .padding(horizontal = 20.dp)
                .padding(top = 10.dp, bottom = 22.dp)
        ) {
            // Minimal M3 Expressive top bar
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
                        contentDescription = "History",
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
                            text = "Copied",
                            color = CalcPalette.TextPrimary,
                            style = TextStyle(
                                fontFamily = CalcFontFamily,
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
                        contentDescription = "Settings",
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Previous committed expression line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                AnimatedContent(
                    targetState = state.previousExpression,
                    transitionSpec = {
                        if (expressiveMotion) {
                            (fadeIn(tween(180)) + slideInVertically(
                                animationSpec = spring(stiffness = 680f, dampingRatio = 0.85f)
                            ) { it / 2 }) togetherWith (fadeOut(tween(110)) + slideOutVertically { -it / 3 })
                        } else {
                            fadeIn(tween(120)) togetherWith fadeOut(tween(90))
                        }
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
                                fontFamily = CalcFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Normal,
                                fontFeatureSettings = "tnum, lnum"
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Main token-animated expression row (width-aware spring auto-sizing)
            val scrollState = rememberScrollState()
            LaunchedEffect(state.glyphs.size, state.commitTick) {
                scrollState.animateScrollTo(scrollState.maxValue)
            }

            val copyTarget = if (state.justEvaluated && state.formattedExpression.isNotEmpty()) {
                state.formattedExpression
            } else {
                null
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .graphicsLayer {
                        translationX = dragOffset.value + clearShift.value
                        translationY = heroOffsetY.value
                        scaleX = heroScale.value
                        scaleY = heroScale.value
                        alpha = clearFade.value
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
                    animationSpec = if (expressiveMotion) {
                        spring(stiffness = 620f, dampingRatio = 0.82f)
                    } else {
                        spring(stiffness = 950f, dampingRatio = Spring.DampingRatioNoBouncy)
                    },
                    label = "exprFontSize"
                )

                if (state.glyphs.isEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "0",
                            color = CalcPalette.TextPrimary.copy(alpha = 0.34f),
                            style = TextStyle(
                                fontFamily = CalcFontFamily,
                                fontSize = animatedFontSp.sp,
                                fontWeight = FontWeight.Normal,
                                fontFeatureSettings = "tnum, lnum"
                            )
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        HairlineCursor(active = true, heightDp = (animatedFontSp * 0.68f).coerceIn(24f, 42f))
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(scrollState)
                            .animateContentSize(
                                animationSpec = if (expressiveMotion) {
                                    spring(stiffness = 760f, dampingRatio = 0.86f)
                                } else {
                                    spring(stiffness = 1000f, dampingRatio = Spring.DampingRatioNoBouncy)
                                }
                            )
                            .padding(end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        if (state.justEvaluated && state.lastRoundedFlag) {
                            RoundedBadge(compact = true)
                            Spacer(modifier = Modifier.width(10.dp))
                        }

                        state.glyphs.forEach { glyph ->
                            key(glyph.id) {
                                AnimatedDisplayGlyph(
                                    glyph = glyph,
                                    fontSizeSp = animatedFontSp,
                                    isResultMode = state.justEvaluated,
                                    expressiveMotion = expressiveMotion
                                )
                            }
                        }

                        if (!state.justEvaluated) {
                            Spacer(modifier = Modifier.width(5.dp))
                            HairlineCursor(active = true, heightDp = (animatedFontSp * 0.68f).coerceIn(24f, 42f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Live preview result / error line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .then(
                        if (state.previewOutcome is EvalOutcome.Value) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onCopyResult(state.previewOutcome.formatted) }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.CenterEnd
            ) {
                when (val outcome = state.previewOutcome) {
                    EvalOutcome.Empty -> Unit
                    is EvalOutcome.Error -> {
                        AnimatedContent(
                            targetState = outcome.message,
                            transitionSpec = {
                                (fadeIn(tween(150)) + slideInHorizontally { it / 8 }) togetherWith fadeOut(tween(90))
                            },
                            label = "errorMsg"
                        ) { msg ->
                            Text(
                                text = msg,
                                color = CalcPalette.ErrorSoft,
                                style = TextStyle(
                                    fontFamily = CalcFontFamily,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                    }
                    is EvalOutcome.Value -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End
                        ) {
                            AnimatedVisibility(
                                visible = outcome.isRounded,
                                enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.85f),
                                exit = fadeOut(tween(90))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RoundedBadge(compact = false)
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                            }
                            SlotRollingNumber(
                                text = outcome.formatted,
                                color = CalcPalette.TextSecondary,
                                fontSizeSp = when {
                                    outcome.formatted.length <= 12 -> 30f
                                    outcome.formatted.length <= 16 -> 25f
                                    else -> 21f
                                },
                                expressiveMotion = expressiveMotion
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedDisplayGlyph(
    glyph: DisplayGlyph,
    fontSizeSp: Float,
    isResultMode: Boolean,
    expressiveMotion: Boolean
) {
    val entered = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (expressiveMotion) {
            entered.animateTo(
                targetValue = 1f,
                animationSpec = spring(stiffness = 860f, dampingRatio = 0.82f)
            )
        } else {
            entered.snapTo(1f)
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

    val paddingH = when {
        isOp -> 4.dp
        glyph.kind == DisplayGlyphKind.GROUP_SPACE -> 0.dp
        else -> 0.dp
    }

    val density = LocalDensity.current
    val slidePx = with(density) { 8.dp.toPx() }

    Box(
        modifier = Modifier
            .padding(horizontal = paddingH)
            .graphicsLayer {
                val p = entered.value
                alpha = p.coerceIn(0f, 1f)
                val s = 0.88f + 0.12f * p
                scaleX = s
                scaleY = s
                translationX = (1f - p) * slidePx
            }
    ) {
        if (glyph.kind == DisplayGlyphKind.GROUP_SPACE) {
            Spacer(modifier = Modifier.width((fontSizeSp * 0.14f).dp))
        } else if (isOp) {
            AnimatedContent(
                targetState = glyph.char,
                transitionSpec = {
                    val enter = if (expressiveMotion) {
                        fadeIn(tween(110)) + scaleIn(
                            initialScale = 0.78f,
                            animationSpec = spring(stiffness = 820f, dampingRatio = 0.72f)
                        )
                    } else {
                        fadeIn(tween(80))
                    }
                    val exit = fadeOut(tween(70)) + scaleOut(targetScale = 0.82f)
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "opMorph"
            ) { ch ->
                Text(
                    text = ch.toString(),
                    color = textColor,
                    style = TextStyle(
                        fontFamily = CalcFontFamily,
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
                    fontFamily = CalcFontFamily,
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
    fontSizeSp: Float,
    expressiveMotion: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End
    ) {
        val chars = text.toList()
        chars.forEachIndexed { index, ch ->
            // Anchor keys from the right end so place-values (ones, tens, hundreds) stay steady!
            val rightSlotKey = chars.size - 1 - index
            key(rightSlotKey) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        if (expressiveMotion) {
                            (fadeIn(tween(115)) + slideInVertically(
                                animationSpec = spring(stiffness = 850f, dampingRatio = 0.86f)
                            ) { (it * 0.22f).toInt() }) togetherWith
                                (fadeOut(tween(80)) + slideOutVertically { -(it * 0.18f).toInt() })
                        } else {
                            fadeIn(tween(75)) togetherWith fadeOut(tween(60))
                        }
                    },
                    label = "slotDigit"
                ) { displayChar ->
                    if (displayChar == dev.teffun.calc.engine.ExpressionEngine.GROUP_SEPARATOR) {
                        Spacer(modifier = Modifier.width((fontSizeSp * 0.18f).dp))
                    } else {
                        Text(
                            text = displayChar.toString(),
                            color = color,
                            style = TextStyle(
                                fontFamily = CalcFontFamily,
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
                fontFamily = CalcFontFamily,
                fontSize = if (compact) 20.sp else 15.sp,
                fontWeight = FontWeight.Medium
            )
        )
    }
}

@Composable
private fun HairlineCursor(active: Boolean, heightDp: Float = 38f) {
    if (!active) return
    val transition = rememberInfiniteTransition(label = "cursor")
    val alpha by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 680),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cursorAlpha"
    )
    Box(
        modifier = Modifier
            .width(2.5.dp)
            .height(heightDp.dp)
            .clip(CircleShape)
            .background(CalcPalette.KeyEquals.copy(alpha = alpha))
    )
}
