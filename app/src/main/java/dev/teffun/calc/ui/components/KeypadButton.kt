package dev.teffun.calc.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.teffun.calc.ui.theme.CalcFontFamily
import dev.teffun.calc.ui.theme.CalcPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class KeyVariant {
    DIGIT,
    UTILITY,
    OPERATOR,
    EQUALS
}

@Composable
fun KeypadButton(
    label: String? = null,
    icon: ImageVector? = null,
    contentDescription: String,
    variant: KeyVariant,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    shapeFeedback: Boolean = true,
    expressiveMotion: Boolean = true,
    fontSize: TextUnit = when (variant) {
        KeyVariant.OPERATOR -> 32.sp
        KeyVariant.EQUALS -> 34.sp
        KeyVariant.UTILITY -> 21.sp
        KeyVariant.DIGIT -> 29.sp
    },
    onPressHaptic: () -> Unit,
    onLongPressHaptic: (() -> Unit)? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    var pressed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val baseContainer = when {
        variant == KeyVariant.OPERATOR && isActive -> CalcPalette.KeyOperatorActive
        variant == KeyVariant.OPERATOR -> CalcPalette.KeyOperator
        variant == KeyVariant.EQUALS -> CalcPalette.KeyEquals
        variant == KeyVariant.UTILITY -> CalcPalette.KeyUtility
        else -> CalcPalette.KeyDigit
    }
    val pressedContainer = when {
        variant == KeyVariant.OPERATOR && isActive -> Color(0xFFD1D5DC)
        variant == KeyVariant.OPERATOR -> CalcPalette.KeyOperatorPressed
        variant == KeyVariant.EQUALS -> CalcPalette.KeyEqualsPressed
        variant == KeyVariant.UTILITY -> CalcPalette.KeyUtilityPressed
        else -> CalcPalette.KeyDigitPressed
    }
    val contentColor by animateColorAsState(
        targetValue = when {
            variant == KeyVariant.OPERATOR && isActive -> CalcPalette.KeyOperatorActiveInk
            variant == KeyVariant.EQUALS -> CalcPalette.KeyEqualsInk
            variant == KeyVariant.UTILITY -> CalcPalette.TextPrimary.copy(alpha = 0.92f)
            else -> CalcPalette.TextPrimary
        },
        animationSpec = spring(stiffness = 700f, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "keyInk"
    )
    val containerColor by animateColorAsState(
        targetValue = if (pressed) pressedContainer else baseContainer,
        animationSpec = spring(stiffness = 900f, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "keyFill"
    )

    val restRadius: Dp = when {
        variant == KeyVariant.OPERATOR && isActive -> 40.dp
        variant == KeyVariant.OPERATOR -> 24.dp
        variant == KeyVariant.EQUALS -> 28.dp
        variant == KeyVariant.UTILITY -> 40.dp
        else -> 40.dp
    }
    val pressedRadius: Dp = if (!shapeFeedback) {
        restRadius
    } else when (variant) {
        KeyVariant.OPERATOR -> if (isActive) 20.dp else 38.dp
        KeyVariant.EQUALS -> 16.dp
        KeyVariant.UTILITY -> 14.dp
        KeyVariant.DIGIT -> 16.dp
    }

    val spatialSpec = if (expressiveMotion) {
        MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    } else {
        spring(stiffness = 900f, dampingRatio = Spring.DampingRatioNoBouncy)
    }
    val cornerRadius by animateDpAsState(
        targetValue = if (pressed) pressedRadius else restRadius,
        animationSpec = spatialSpec,
        label = "keyRadius"
    )

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.935f else 1f,
        animationSpec = if (expressiveMotion) {
            spring(stiffness = 780f, dampingRatio = 0.62f)
        } else {
            spring(stiffness = 1000f, dampingRatio = Spring.DampingRatioNoBouncy)
        },
        label = "keyScale"
    )

    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(containerColor)
            .semantics {
                this.role = Role.Button
                this.contentDescription = contentDescription
                onClick {
                    onPressHaptic()
                    onClick()
                    true
                }
                if (onLongClick != null) {
                    onLongClick {
                        onLongPressHaptic?.invoke()
                        onLongClick()
                        true
                    }
                }
            }
            .pointerInput(onClick, onLongClick, onPressHaptic, onLongPressHaptic) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    // Fire haptic immediately on touch-down for crisp mechanical response
                    onPressHaptic()

                    var longFired = false
                    val timerJob: Job? = if (onLongClick != null) {
                        scope.launch {
                            delay(460L)
                            longFired = true
                            onLongPressHaptic?.invoke()
                            onLongClick()
                        }
                    } else {
                        null
                    }

                    val up = waitForUpOrCancellation()
                    timerJob?.cancel()
                    pressed = false
                    if (up != null && !longFired) {
                        up.consume()
                        onClick()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor
                )
            } else if (label != null) {
                Text(
                    text = label,
                    color = contentColor,
                    style = TextStyle(
                        fontFamily = CalcFontFamily,
                        fontSize = fontSize,
                        fontWeight = when (variant) {
                            KeyVariant.OPERATOR, KeyVariant.EQUALS -> FontWeight.Medium
                            KeyVariant.UTILITY -> FontWeight.Medium
                            KeyVariant.DIGIT -> FontWeight.Normal
                        },
                        fontFeatureSettings = "tnum, lnum"
                    ),
                    maxLines = 1
                )
            }
        }
    }
}
