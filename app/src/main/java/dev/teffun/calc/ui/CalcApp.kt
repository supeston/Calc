package dev.teffun.calc.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.teffun.calc.ui.components.HistorySheet
import dev.teffun.calc.ui.screens.CalculatorScreen
import dev.teffun.calc.ui.screens.SettingsScreen
import dev.teffun.calc.ui.theme.CalcPalette
import dev.teffun.calc.ui.theme.CalcTheme

private enum class AppRoute { CALCULATOR, SETTINGS }

@Composable
fun CalcApp(vm: CalcViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var route by remember { mutableStateOf(AppRoute.CALCULATOR) }
    var showHistory by remember { mutableStateOf(false) }

    CalcTheme(expressiveMotion = state.settings.expressiveMotion) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = CalcPalette.Background
        ) {
            AnimatedContent(
                targetState = route,
                transitionSpec = {
                    val forward = targetState == AppRoute.SETTINGS
                    if (state.settings.expressiveMotion) {
                        val enter = slideInHorizontally(
                            animationSpec = spring(stiffness = 520f, dampingRatio = 0.86f)
                        ) { full -> if (forward) full / 4 else -full / 4 } + fadeIn(tween(180))
                        val exit = slideOutHorizontally(
                            animationSpec = spring(stiffness = 520f, dampingRatio = 0.88f)
                        ) { full -> if (forward) -full / 6 else full / 6 } + fadeOut(tween(130))
                        enter togetherWith exit
                    } else {
                        fadeIn(tween(120)) togetherWith fadeOut(tween(90))
                    }
                },
                label = "screenRoute"
            ) { current ->
                when (current) {
                    AppRoute.CALCULATOR -> {
                        CalculatorScreen(
                            state = state,
                            haptics = vm.haptics,
                            onDigit = vm::onDigit,
                            onDecimal = vm::onDecimal,
                            onOperator = vm::onOperator,
                            onSmartParen = vm::onSmartParen,
                            onPercent = vm::onPercent,
                            onBackspace = vm::onBackspace,
                            onClear = vm::onClear,
                            onEquals = vm::onEquals,
                            onOpenHistory = { showHistory = true },
                            onOpenSettings = {
                                vm.refreshHapticCapabilities()
                                route = AppRoute.SETTINGS
                            },
                            onCopyResult = { text ->
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Calc result", text))
                                vm.notifyCopied()
                            }
                        )
                    }
                    AppRoute.SETTINGS -> {
                        androidx.activity.compose.BackHandler { route = AppRoute.CALCULATOR }
                        SettingsScreen(
                            settings = state.settings,
                            capabilities = state.hapticCapabilities,
                            updateState = state.updateState,
                            haptics = vm.haptics,
                            onBack = { route = AppRoute.CALCULATOR },
                            onHapticScopeChange = vm::setHapticScope,
                            onHapticStyleChange = vm::setHapticStyle,
                            onHapticChannelChange = vm::setHapticChannel,
                            onHapticStrengthChange = vm::setHapticStrength,
                            onBypassTouchChange = vm::setBypassTouch,
                            onDecimalSeparatorChange = vm::setDecimalSeparator,
                            onRoundingChange = vm::setRounding,
                            onGroupingChange = vm::setGrouping,
                            onSwipeToDeleteChange = vm::setSwipeToDelete,
                            onSaveHistoryChange = vm::setSaveHistory,
                            onExpressiveMotionChange = vm::setExpressiveMotion,
                            onShapeFeedbackChange = vm::setShapeFeedback,
                            onCheckUpdates = vm::checkForUpdates
                        )
                    }
                }
            }

            if (showHistory) {
                HistorySheet(
                    history = state.history,
                    onDismiss = { showHistory = false },
                    onSelectEntry = { entry, useResult ->
                        vm.onRestoreHistory(entry, useResult)
                        showHistory = false
                    },
                    onDeleteEntry = vm::onDeleteHistoryEntry,
                    onClearAll = vm::onClearHistory
                )
            }
        }
    }
}
