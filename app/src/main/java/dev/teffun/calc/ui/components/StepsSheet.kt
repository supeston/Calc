package dev.teffun.calc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.teffun.calc.R
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.engine.CalculationStep
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.engine.RoundingOption
import dev.teffun.calc.ui.theme.CalcPalette
import java.math.BigDecimal

@Composable
fun StepsSheet(raw: String, settings: CalcSettings, onDismiss: () -> Unit, onEdit: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = CalcPalette.DisplaySurface,
        contentColor = CalcPalette.TextPrimary
    ) {
        StepsContent(raw, settings, onEdit)
    }
}

@Composable
internal fun StepsContent(raw: String, settings: CalcSettings, onEdit: () -> Unit) {
    val lines = remember(raw, settings) {
        ExpressionEngine.steps(raw).map { stepText(it, settings) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.steps), style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium)
        if (lines.isEmpty()) {
            Text(stringResource(R.string.steps_empty), color = CalcPalette.TextSecondary)
        } else {
            LazyColumn(Modifier.heightIn(max = 460.dp).weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                itemsIndexed(lines) { index, line ->
                    Row(
                        Modifier.fillMaxWidth().background(CalcPalette.CardContainerHigh,
                            groupShape(index, lines.size)).padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(28.dp).background(CalcPalette.KeyUtility, CircleShape),
                            contentAlignment = Alignment.Center) {
                            Text((index + 1).toString(), color = CalcPalette.TextPrimary, fontSize = 13.sp)
                        }
                        Text(line, color = if (index == lines.lastIndex) CalcPalette.TextPrimary
                            else CalcPalette.TextSecondary,
                            style = TextStyle(fontFeatureSettings = "tnum,lnum", fontSize = 18.sp,
                                lineHeight = 25.sp, fontWeight = FontWeight.Medium))
                    }
                }
            }
        }
        FilledTonalButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.edit_expression))
        }
    }
}

internal fun stepText(step: CalculationStep, settings: CalcSettings): String {
    fun number(value: BigDecimal): Pair<String, Boolean> {
        if (value.abs() > BigDecimal("1E100") || value.scale() > 10000) {
            return value.toEngineeringString().replace('-', '−') to false
        }
        return ExpressionEngine.formatNumber(value, settings.decimalSeparator,
            settings.thousandsGrouping, RoundingOption.MAX)
    }
    val left = number(step.left)
    val right = step.right?.let(::number)
    val result = number(step.result)
    val relation = if (left.second || right?.second == true || result.second) "≈" else "="
    val expression = if (right == null) "${left.first}%" else "${left.first} ${step.operator} ${right.first}"
    return "$expression $relation ${result.first}"
}
