package dev.teffun.calc.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.teffun.calc.R
import dev.teffun.calc.ui.icons.CalcIcons
import dev.teffun.calc.ui.theme.CalcPalette

internal val GroupOuterRadius = 24.dp
internal val GroupInnerRadius = 6.dp
internal val GroupGap = 2.dp

internal val CollapsedHeaderHeight = 64.dp
internal val ExpandedHeaderExtraHeight = 68.dp
internal val ExpandedHeaderHeight = CollapsedHeaderHeight + ExpandedHeaderExtraHeight
private val TitleHorizontalEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)

internal val ExpressiveSizeSpring = spring<IntSize>(
    stiffness = 460f,
    dampingRatio = 0.88f
)

internal fun expressiveExpand(): EnterTransition =
    expandVertically(animationSpec = ExpressiveSizeSpring, expandFrom = Alignment.Top) +
        fadeIn(animationSpec = tween(durationMillis = 190, easing = TitleHorizontalEase))

internal fun expressiveCollapse(): ExitTransition =
    shrinkVertically(animationSpec = ExpressiveSizeSpring, shrinkTowards = Alignment.Top) +
        fadeOut(animationSpec = tween(durationMillis = 130))

@Composable
internal fun SingleObjectCollapsingHeader(
    title: String,
    collapseFraction: Float,
    statusBarTopPx: Float,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val collapsedPx = with(density) { CollapsedHeaderHeight.toPx() }
    val expandedExtraPx = with(density) { ExpandedHeaderExtraHeight.toPx() }
    val expandedHeightPx = collapsedPx + expandedExtraPx
    val currentHeightPx = expandedHeightPx - expandedExtraPx * collapseFraction
    val currentHeightDp = with(density) { (statusBarTopPx + currentHeightPx).toDp() }

    val bgColor = lerp(CalcPalette.Background, CalcPalette.DisplaySurface, collapseFraction)
    val hairlineAlpha = ((collapseFraction - 0.65f) / 0.35f).coerceIn(0f, 1f) * 0.85f

    var titleHeightPx by remember { mutableFloatStateOf(0f) }

    val startX = with(density) { 20.dp.toPx() }
    val endX = with(density) { 70.dp.toPx() }
    val txProgress = TitleHorizontalEase.transform((collapseFraction / 0.62f).coerceIn(0f, 1f))
    val tx = startX + (endX - startX) * txProgress

    val startY = statusBarTopPx + collapsedPx + (expandedExtraPx - titleHeightPx) * 0.5f - with(density) { 2.dp.toPx() }
    val endY = statusBarTopPx + (collapsedPx - titleHeightPx) * 0.5f
    val ty = startY + (endY - startY) * collapseFraction

    val titleScale = 1f + (21f / 32f - 1f) * collapseFraction

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(currentHeightDp)
            .background(bgColor)
    ) {
        FilledTonalIconButton(
            onClick = onBack,
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = CalcPalette.CardContainerHigh,
                contentColor = CalcPalette.TextPrimary
            ),
            modifier = Modifier
                .padding(
                    start = 14.dp,
                    top = with(density) { (statusBarTopPx + (collapsedPx - 42.dp.toPx()) * 0.5f).toDp() }
                )
                .size(42.dp)
        ) {
            Icon(
                imageVector = CalcIcons.Back,
                contentDescription = stringResource(R.string.cd_back),
                modifier = Modifier.size(20.dp)
            )
        }

        // Single title composable shared across expanded and collapsed states.
        Text(
            text = title,
            color = CalcPalette.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = FontFamily.Default,
                fontSize = 32.sp,
                fontWeight = FontWeight.Medium
            ),
            modifier = Modifier
                .onSizeChanged { titleHeightPx = it.height.toFloat() }
                .graphicsLayer {
                    translationX = tx
                    translationY = ty
                    scaleX = titleScale
                    scaleY = titleScale
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
        )

        if (hairlineAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(CalcPalette.Hairline.copy(alpha = hairlineAlpha))
            )
        }
    }
}

@Composable
internal fun CalcAppIconBadge(
    size: Dp,
    elevated: Boolean = false,
    modifier: Modifier = Modifier
) {
    val burstShape = MaterialShapes.SoftBurst.toShape()
    val fontSize = (size.value * 0.5f).sp
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (elevated) {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(burstShape)
                    .background(Color(0xFF23262C))
                    .border(1.dp, CalcPalette.DisplayBorder, burstShape)
            )
            Box(
                modifier = Modifier
                    .size(size * 0.84f)
                    .clip(burstShape)
                    .background(CalcPalette.KeyEquals),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "=",
                    color = CalcPalette.KeyEqualsInk,
                    style = TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = fontSize * 0.86f,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(burstShape)
                    .background(CalcPalette.KeyEquals),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "=",
                    color = CalcPalette.KeyEqualsInk,
                    style = TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }
}

@Composable
internal fun PressableCard(
    onClick: () -> Unit,
    baseShapeRadius: Dp = GroupOuterRadius,
    pressedShapeRadius: Dp = 18.dp,
    containerColor: Color = CalcPalette.CardContainer,
    pressedContainerColor: Color = CalcPalette.CardContainerHigh,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(stiffness = 620f, dampingRatio = 0.78f),
        label = "cardPressScale"
    )
    val radius by animateDpAsState(
        targetValue = if (pressed) pressedShapeRadius else baseShapeRadius,
        animationSpec = spring(stiffness = 600f, dampingRatio = 0.82f),
        label = "cardPressRadius"
    )
    val bgColor by animateColorAsState(
        targetValue = if (pressed) pressedContainerColor else containerColor,
        animationSpec = tween(durationMillis = 120),
        label = "cardPressColor"
    )
    val shape = RoundedCornerShape(radius)

    Surface(
        shape = shape,
        color = bgColor,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        content()
    }
}

@Composable
internal fun RollingNumericText(
    value: Int,
    suffix: String = "",
    color: Color = CalcPalette.TextSecondary,
    style: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum, lnum"
    ),
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            val increasing = targetState >= initialState
            val slideIn = slideInVertically(animationSpec = tween(140)) { h ->
                if (increasing) h / 2 else -h / 2
            } + fadeIn(tween(120))
            val slideOut = slideOutVertically(animationSpec = tween(120)) { h ->
                if (increasing) -h / 2 else h / 2
            } + fadeOut(tween(100))
            slideIn togetherWith slideOut
        },
        modifier = modifier,
        label = "rollingNumber"
    ) { num ->
        Text(
            text = "$num$suffix",
            color = color,
            maxLines = 1,
            style = style
        )
    }
}

@Composable
internal fun GroupCard(
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = shape,
        color = CalcPalette.CardContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 15.dp)) {
            content()
        }
    }
}

@Composable
internal fun CardHeader(
    title: String,
    subtitle: String? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            color = CalcPalette.TextPrimary,
            style = TextStyle(
                fontFamily = FontFamily.Default,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium
            )
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = CalcPalette.TextSecondary,
                style = TextStyle(
                    fontFamily = FontFamily.Default,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    fontFeatureSettings = "tnum, lnum"
                )
            )
        }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text = text,
        color = CalcPalette.TextMuted,
        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
        style = TextStyle(
            fontFamily = FontFamily.Default,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp
        )
    )
}

@Composable
internal fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = CalcIcons.Check,
                    contentDescription = null,
                    tint = CalcPalette.KeyEqualsInk,
                    modifier = Modifier.size(14.dp)
                )
            }
        } else {
            null
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = CalcPalette.KeyEquals,
            checkedTrackColor = Color(0xFF4A4F57),
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = CalcPalette.TextSecondary,
            uncheckedTrackColor = CalcPalette.KeyDigit,
            uncheckedBorderColor = CalcPalette.Hairline
        )
    )
}

@Composable
internal fun ConnectedOptionRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        options.forEachIndexed { index, label ->
            val shapes = when {
                options.size == 1 -> ToggleButtonDefaults.shapesFor(42.dp)
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleOptionButton(
                label = label,
                checked = index == selectedIndex,
                shapes = shapes,
                onClick = { onSelect(index) },
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
            )
        }
    }
}

@Composable
internal fun ConnectedOptionGrid2x2(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    require(options.size == 4) { "ConnectedOptionGrid2x2 expects exactly 4 options" }
    val outer = 18.dp
    val inner = 5.dp
    val checkedShape = RoundedCornerShape(18.dp)
    val pressedShape = RoundedCornerShape(11.dp)

    fun cellShapes(row: Int, col: Int): ToggleButtonShapes {
        val base = RoundedCornerShape(
            topStart = if (row == 0 && col == 0) outer else inner,
            topEnd = if (row == 0 && col == 1) outer else inner,
            bottomStart = if (row == 1 && col == 0) outer else inner,
            bottomEnd = if (row == 1 && col == 1) outer else inner
        )
        return ToggleButtonShapes(
            shape = base,
            pressedShape = pressedShape,
            checkedShape = checkedShape
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        for (row in 0..1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
            ) {
                for (col in 0..1) {
                    val idx = row * 2 + col
                    ToggleOptionButton(
                        label = options[idx],
                        checked = idx == selectedIndex,
                        shapes = cellShapes(row, col),
                        onClick = { onSelect(idx) },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleOptionButton(
    label: String,
    checked: Boolean,
    shapes: ToggleButtonShapes,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ToggleButton(
        checked = checked,
        onCheckedChange = { if (it || !checked) onClick() },
        shapes = shapes,
        colors = ToggleButtonDefaults.colors(
            containerColor = CalcPalette.KeyDigit,
            contentColor = CalcPalette.TextSecondary,
            checkedContainerColor = CalcPalette.KeyEquals,
            checkedContentColor = CalcPalette.KeyEqualsInk
        ),
        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 8.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                fontFamily = FontFamily.Default,
                fontSize = 12.5.sp,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum, lnum"
            )
        )
    }
}

internal fun groupShape(index: Int, count: Int): Shape = when {
    count <= 1 -> RoundedCornerShape(GroupOuterRadius)
    index == 0 -> RoundedCornerShape(
        topStart = GroupOuterRadius,
        topEnd = GroupOuterRadius,
        bottomStart = GroupInnerRadius,
        bottomEnd = GroupInnerRadius
    )
    index == count - 1 -> RoundedCornerShape(
        topStart = GroupInnerRadius,
        topEnd = GroupInnerRadius,
        bottomStart = GroupOuterRadius,
        bottomEnd = GroupOuterRadius
    )
    else -> RoundedCornerShape(GroupInnerRadius)
}
