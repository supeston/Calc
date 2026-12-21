package dev.teffun.calc.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.teffun.calc.R
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.haptics.HapticEngine
import dev.teffun.calc.haptics.HapticRole
import dev.teffun.calc.ui.CalcUiState
import dev.teffun.calc.ui.components.DisplayActions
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
    onParen: (Char) -> Unit,
    onPercent: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEquals: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onCopyResult: (String) -> Unit,
    modifier: Modifier = Modifier,
    actions: DisplayActions = DisplayActions()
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
            actions = actions,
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.78f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                KeypadButton(
                    label = "(",
                    contentDescription = stringResource(R.string.cd_open_paren),
                    variant = KeyVariant.UTILITY,
                    onPressHaptic = { fire(HapticRole.UTILITY) },
                    onClick = { onParen('(') },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                KeypadButton(
                    label = ")",
                    contentDescription = stringResource(R.string.cd_close_paren),
                    variant = KeyVariant.UTILITY,
                    onPressHaptic = { fire(HapticRole.UTILITY) },
                    onClick = { onParen(')') },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                KeypadButton(
                    label = "%",
                    contentDescription = stringResource(R.string.cd_percent),
                    variant = KeyVariant.UTILITY,
                    fontSize = 23.sp,
                    onPressHaptic = { fire(HapticRole.UTILITY) },
                    onClick = onPercent,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                KeypadButton(
                    label = ExpressionEngine.OP_DIV.toString(),
                    contentDescription = stringResource(R.string.cd_divide),
                    variant = KeyVariant.OPERATOR,
                    isActive = state.activeOperator == ExpressionEngine.OP_DIV,
                    fontSize = 34.sp,
                    onPressHaptic = { fire(HapticRole.OPERATOR) },
                    onClick = { onOperator(ExpressionEngine.OP_DIV) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                DigitRow(
                    digits = listOf('7', '8', '9'),
                    onPressHaptic = { fire(HapticRole.DIGIT) },
                    onDigit = onDigit
                )
                KeypadButton(
                    label = ExpressionEngine.OP_MUL.toString(),
                    contentDescription = stringResource(R.string.cd_multiply),
                    variant = KeyVariant.OPERATOR,
                    isActive = state.activeOperator == ExpressionEngine.OP_MUL,
                    fontSize = 33.sp,
                    onPressHaptic = { fire(HapticRole.OPERATOR) },
                    onClick = { onOperator(ExpressionEngine.OP_MUL) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                DigitRow(
                    digits = listOf('4', '5', '6'),
                    onPressHaptic = { fire(HapticRole.DIGIT) },
                    onDigit = onDigit
                )
                KeypadButton(
                    label = ExpressionEngine.OP_SUB.toString(),
                    contentDescription = stringResource(R.string.cd_subtract),
                    variant = KeyVariant.OPERATOR,
                    isActive = state.activeOperator == ExpressionEngine.OP_SUB,
                    fontSize = 35.sp,
                    onPressHaptic = { fire(HapticRole.OPERATOR) },
                    onClick = { onOperator(ExpressionEngine.OP_SUB) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                DigitRow(
                    digits = listOf('1', '2', '3'),
                    onPressHaptic = { fire(HapticRole.DIGIT) },
                    onDigit = onDigit
                )
                KeypadButton(
                    label = ExpressionEngine.OP_ADD.toString(),
                    contentDescription = stringResource(R.string.cd_add),
                    variant = KeyVariant.OPERATOR,
                    isActive = state.activeOperator == ExpressionEngine.OP_ADD,
                    fontSize = 34.sp,
                    onPressHaptic = { fire(HapticRole.OPERATOR) },
                    onClick = { onOperator(ExpressionEngine.OP_ADD) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                KeypadButton(
                    label = "0",
                    contentDescription = "0",
                    variant = KeyVariant.DIGIT,
                    onPressHaptic = { fire(HapticRole.DIGIT) },
                    onClick = { onDigit('0') },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                KeypadButton(
                    label = settings.decimalSeparator.char.toString(),
                    contentDescription = stringResource(R.string.cd_decimal_point),
                    variant = KeyVariant.DIGIT,
                    fontSize = 32.sp,
                    onPressHaptic = { fire(HapticRole.DIGIT) },
                    onClick = onDecimal,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                KeypadButton(
                    icon = CalcIcons.Backspace,
                    contentDescription = stringResource(R.string.cd_backspace),
                    variant = KeyVariant.DIGIT,
                    onPressHaptic = { fire(HapticRole.DELETE) },
                    onLongPressHaptic = { fire(HapticRole.CLEAR) },
                    onClick = onBackspace,
                    onLongClick = onClear,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                KeypadButton(
                    label = "=",
                    contentDescription = stringResource(R.string.cd_equals),
                    variant = KeyVariant.EQUALS,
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
private fun RowScope.DigitRow(
    digits: List<Char>,
    onPressHaptic: () -> Unit,
    onDigit: (Char) -> Unit
) {
    digits.forEach { d ->
        KeypadButton(
            label = d.toString(),
            contentDescription = d.toString(),
            variant = KeyVariant.DIGIT,
            onPressHaptic = onPressHaptic,
            onClick = { onDigit(d) },
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
    }
}
