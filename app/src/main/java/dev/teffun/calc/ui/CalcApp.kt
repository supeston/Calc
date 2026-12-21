package dev.teffun.calc.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.teffun.calc.R
import dev.teffun.calc.engine.ClipboardText
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.haptics.HapticRole
import dev.teffun.calc.ui.components.DisplayActions
import dev.teffun.calc.ui.components.StepsSheet
import dev.teffun.calc.ui.components.HistorySheet
import dev.teffun.calc.ui.screens.AboutScreen
import dev.teffun.calc.ui.screens.CalculatorScreen
import dev.teffun.calc.ui.screens.SettingsScreen
import dev.teffun.calc.ui.theme.CalcPalette
import dev.teffun.calc.ui.theme.CalcTheme
import dev.teffun.calc.update.ApkInstaller

private enum class AppRoute(val depth: Int) {
    CALCULATOR(0),
    SETTINGS(1),
    ABOUT(2)
}

@Composable
fun CalcApp(vm: CalcViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboardLabel = stringResource(R.string.clipboard_label)
    var route by remember { mutableStateOf(AppRoute.CALCULATOR) }
    var showHistory by remember { mutableStateOf(false) }
    val settingsListState = rememberLazyListState()
    var stepsRaw by remember { mutableStateOf<String?>(null) }
    val view = LocalView.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }
    var hasText by remember { mutableStateOf(false) }
    val tick = { vm.haptics.trigger(view, state.settings, HapticRole.CONTROL) }
    DisposableEffect(clipboard, view, state.isEmpty, route) {
        if (!state.isEmpty || route != AppRoute.CALCULATOR) return@DisposableEffect onDispose {}
        fun refresh() {
            hasText = clipboard.primaryClipDescription?.hasMimeType("text/*") == true
        }
        val listener = ClipboardManager.OnPrimaryClipChangedListener { refresh() }
        val focus = android.view.ViewTreeObserver.OnWindowFocusChangeListener { if (it) refresh() }
        clipboard.addPrimaryClipChangedListener(listener)
        view.viewTreeObserver.addOnWindowFocusChangeListener(focus)
        refresh()
        onDispose {
            clipboard.removePrimaryClipChangedListener(listener)
            view.viewTreeObserver.removeOnWindowFocusChangeListener(focus)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(vm, context) {
        vm.pendingInstallIntent.collect { confirmIntent ->
            try {
                context.startActivity(confirmIntent)
            } catch (_: Exception) {
                try {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(confirmIntent)
                } catch (_: Exception) {
                }
            }
        }
    }

    LaunchedEffect(route) {
        if (route == AppRoute.ABOUT) {
            vm.loadReleasesIfNeeded()
        }
    }

    CalcTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = CalcPalette.Background
        ) {
            AnimatedContent(
                targetState = route,
                transitionSpec = {
                    val forward = targetState.depth > initialState.depth
                    val enter = slideInHorizontally(
                        animationSpec = spring(stiffness = 520f, dampingRatio = 0.86f)
                    ) { full -> if (forward) full / 4 else -full / 4 } + fadeIn(tween(180))
                    val exit = slideOutHorizontally(
                        animationSpec = spring(stiffness = 520f, dampingRatio = 0.88f)
                    ) { full -> if (forward) -full / 6 else full / 6 } + fadeOut(tween(130))
                    enter togetherWith exit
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
                            onParen = vm::onParen,
                            onPercent = vm::onPercent,
                            onBackspace = vm::onBackspace,
                            onClear = vm::onClear,
                            onEquals = vm::onEquals,
                            onOpenHistory = { showHistory = true },
                            onOpenSettings = { route = AppRoute.SETTINGS },
                            onCopyResult = { text ->
                                clipboard.setPrimaryClip(ClipData.newPlainText(clipboardLabel, ClipboardText.plain(text)))
                                vm.notifyCopied()
                            },
                            actions = DisplayActions(
                                move = vm::onMoveCursor, scrub = vm::onScrub, undo = vm::onUndo,
                                cycle = vm::onCycleAnswer, tick = tick,
                                steps = { stepsRaw = state.previousRaw },
                                paste = if (!hasText) null else ({
                                    val text = clipboard.primaryClip?.takeIf { it.itemCount == 1 }?.getItemAt(0)?.text
                                    if (text == null || !vm.onPaste(text)) {
                                        Toast.makeText(context, R.string.paste_invalid, Toast.LENGTH_SHORT).show()
                                    }
                                })
                            )
                        )
                    }
                    AppRoute.SETTINGS -> {
                        BackHandler { route = AppRoute.CALCULATOR }
                        SettingsScreen(
                            settings = state.settings,
                            updateState = state.updateState,
                            haptics = vm.haptics,
                            onBack = { route = AppRoute.CALCULATOR },
                            onOpenAbout = { route = AppRoute.ABOUT },
                            onHapticScopeChange = vm::setHapticScope,
                            onHapticChannelChange = vm::setHapticChannel,
                            onHapticStrengthChange = vm::setHapticStrength,
                            onBypassTouchChange = vm::setBypassTouch,
                            onDecimalSeparatorChange = vm::setDecimalSeparator,
                            onRoundingChange = vm::setRounding,
                            onGroupingChange = vm::setGrouping,
                            onSwipeToDeleteChange = vm::setSwipeToDelete,
                            onSaveHistoryChange = vm::setSaveHistory,
                            onLiveAnswersChange = vm::setLiveAnswers,
                            onShowStepsChange = vm::setShowSteps,
                            onNumberScrubbingChange = vm::setNumberScrubbing,
                            listState = settingsListState
                        )
                    }
                    AppRoute.ABOUT -> {
                        BackHandler { route = AppRoute.SETTINGS }
                        AboutScreen(
                            settings = state.settings,
                            updateState = state.updateState,
                            releasesState = state.releasesState,
                            haptics = vm.haptics,
                            onBack = { route = AppRoute.SETTINGS },
                            onCheckUpdates = vm::checkForUpdates,
                            onDownloadUpdate = vm::startUpdateDownload,
                            onCancelDownload = vm::cancelUpdateDownload,
                            onOpenInstallPermission = {
                                try {
                                    context.startActivity(ApkInstaller.createUnknownSourcesIntent(context))
                                } catch (_: Exception) {
                                }
                            },
                            onInstallReady = vm::installReadyUpdate,
                            onRetryUpdate = vm::retryUpdate,
                            onRetryReleases = vm::retryReleases,
                            onLoadMore = vm::loadMoreReleases
                        )
                    }
                }
            }

            stepsRaw?.let { raw ->
                StepsSheet(raw, state.settings, onDismiss = { stepsRaw = null }) {
                    tick()
                    vm.onEditExpression(raw)
                    stepsRaw = null
                    showHistory = false
                }
            }
            if (showHistory && stepsRaw == null) {
                HistorySheet(
                    history = state.history,
                    onDismiss = { showHistory = false },
                    onSelectEntry = { entry, useResult ->
                        vm.onRestoreHistory(entry, useResult)
                        showHistory = false
                    },
                    onDeleteEntry = vm::onDeleteHistoryEntry,
                    onClearAll = vm::onClearHistory,
                    onSteps = if (!state.settings.showSteps) null else ({ entry ->
                        tick()
                        stepsRaw = entry.rawExpression ?: ExpressionEngine.rawFromDisplay(entry.expression)
                    })
                )
            }
        }
    }
}
