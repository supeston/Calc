package dev.teffun.calc.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.haptics.HapticEngine
import dev.teffun.calc.haptics.HapticRole
import dev.teffun.calc.ui.CalcUiState
import dev.teffun.calc.ui.components.ExpressiveDisplay
import dev.teffun.calc.ui.components.KeyVariant
import dev.teffun.calc.ui.components.KeypadButton
import dev.teffun.calc.ui.icons.CalcIcons
import dev.teffun.calc.ui.theme.CalcPalette

@Composable
fun CalculatorScreen(
    state: CalcUiState,
    haptics: HapticEngine,
    onDigit: (Char) -> Unit,
    onDecimal: () -> Unit,
    onOperator: (Char) -> Unit,
    onSmartParen: () -> Unit,
    onPercent: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEquals: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onCopyResult: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val settings = state.settings
    val fire: (HapticRole) -> Unit = { role -> haptics.trigger(view, settings, role) }
    val gap = 10.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CalcPalette.Background)
    ) {
        ExpressiveDisplay(
            state = state,
            swipeToDelete = settings.swipeToDelete,
            expressiveMotion = settings.expressiveMotion,
            onHistoryClick = {
                fire(HapticRole.CONTROL)
                onOpenHistory()
            },
            onSettingsClick = {
                fire(HapticRole.CONTROL)
                onOpenSettings()
            },
            onSwipeDelete = {
                fire(HapticRole.DELETE)
                onBackspace()
            },
            onCopyResult = { text ->
                fire(HapticRole.CONTROL)
                onCopyResult(text)
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.42f)
                .windowInsetsPadding(WindowInsets.statusBars)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.58f)
                .padding(horizontal = 14.dp)
                .padding(top = 14.dp, bottom = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            // Utility row — compact pill silhouettes to give the keypad clear hierarchy
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.74f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                KeypadButton(
                    label = "AC",
                    contentDescription = "All clear",
                    variant = KeyVariant.UTILITY,
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    onPressHaptic = { fire(HapticRole.CLEAR) },
                    onClick = onClear,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                KeypadButton(
                    label = "( )",
                    contentDescription = "Parentheses",
                    variant = KeyVariant.UTILITY,
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    onPressHaptic = { fire(HapticRole.UTILITY) },
                    onClick = onSmartParen,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                KeypadButton(
                    label = "%",
                    contentDescription = "Percent",
                    variant = KeyVariant.UTILITY,
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    fontSize = 23.sp,
                    onPressHaptic = { fire(HapticRole.UTILITY) },
                    onClick = onPercent,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                KeypadButton(
                    label = ExpressionEngine.OP_DIV.toString(),
                    contentDescription = "Divide",
                    variant = KeyVariant.OPERATOR,
                    isActive = state.activeOperator == ExpressionEngine.OP_DIV,
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    fontSize = 34.sp,
                    onPressHaptic = { fire(HapticRole.OPERATOR) },
                    onClick = { onOperator(ExpressionEngine.OP_DIV) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            // Row 7 8 9 ×
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                DigitRow(
                    digits = listOf('7', '8', '9'),
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    onPressHaptic = { fire(HapticRole.DIGIT) },
                    onDigit = onDigit
                )
                KeypadButton(
                    label = ExpressionEngine.OP_MUL.toString(),
                    contentDescription = "Multiply",
                    variant = KeyVariant.OPERATOR,
                    isActive = state.activeOperator == ExpressionEngine.OP_MUL,
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    fontSize = 33.sp,
                    onPressHaptic = { fire(HapticRole.OPERATOR) },
                    onClick = { onOperator(ExpressionEngine.OP_MUL) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            // Row 4 5 6 −
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                DigitRow(
                    digits = listOf('4', '5', '6'),
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    onPressHaptic = { fire(HapticRole.DIGIT) },
                    onDigit = onDigit
                )
                KeypadButton(
                    label = ExpressionEngine.OP_SUB.toString(),
                    contentDescription = "Subtract",
                    variant = KeyVariant.OPERATOR,
                    isActive = state.activeOperator == ExpressionEngine.OP_SUB,
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    fontSize = 35.sp,
                    onPressHaptic = { fire(HapticRole.OPERATOR) },
                    onClick = { onOperator(ExpressionEngine.OP_SUB) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            // Row 1 2 3 +
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                DigitRow(
                    digits = listOf('1', '2', '3'),
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    onPressHaptic = { fire(HapticRole.DIGIT) },
                    onDigit = onDigit
                )
                KeypadButton(
                    label = ExpressionEngine.OP_ADD.toString(),
                    contentDescription = "Add",
                    variant = KeyVariant.OPERATOR,
                    isActive = state.activeOperator == ExpressionEngine.OP_ADD,
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    fontSize = 34.sp,
                    onPressHaptic = { fire(HapticRole.OPERATOR) },
                    onClick = { onOperator(ExpressionEngine.OP_ADD) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            // Bottom thumb row: 0  .  ⌫  = (easy one-handed reach on tall phones)
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                KeypadButton(
                    label = "0",
                    contentDescription = "0",
                    variant = KeyVariant.DIGIT,
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    onPressHaptic = { fire(HapticRole.DIGIT) },
                    onClick = { onDigit('0') },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                KeypadButton(
                    label = settings.decimalSeparator.char.toString(),
                    contentDescription = "Decimal point",
                    variant = KeyVariant.DIGIT,
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    fontSize = 32.sp,
                    onPressHaptic = { fire(HapticRole.DIGIT) },
                    onClick = onDecimal,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                KeypadButton(
                    icon = CalcIcons.Backspace,
                    contentDescription = "Backspace, hold to clear",
                    variant = KeyVariant.DIGIT,
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    onPressHaptic = { fire(HapticRole.DELETE) },
                    onLongPressHaptic = { fire(HapticRole.CLEAR) },
                    onClick = onBackspace,
                    onLongClick = onClear,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                KeypadButton(
                    label = "=",
                    contentDescription = "Equals",
                    variant = KeyVariant.EQUALS,
                    shapeFeedback = settings.shapeFeedback,
                    expressiveMotion = settings.expressiveMotion,
                    fontSize = 36.sp,
                    onPressHaptic = { fire(HapticRole.EQUALS) },
                    onClick = onEquals,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.DigitRow(
    digits: List<Char>,
    shapeFeedback: Boolean,
    expressiveMotion: Boolean,
    onPressHaptic: () -> Unit,
    onDigit: (Char) -> Unit
) {
    digits.forEach { d ->
        KeypadButton(
            label = d.toString(),
            contentDescription = d.toString(),
            variant = KeyVariant.DIGIT,
            shapeFeedback = shapeFeedback,
            expressiveMotion = expressiveMotion,
            onPressHaptic = onPressHaptic,
            onClick = { onDigit(d) },
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
    }
}
