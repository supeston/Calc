package dev.teffun.calc

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.data.HistoryEntry
import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.engine.RawGlyph
import dev.teffun.calc.haptics.HapticEngine
import dev.teffun.calc.ui.CalcUiState
import dev.teffun.calc.ui.components.HistorySheetContent
import dev.teffun.calc.ui.screens.CalculatorScreen
import dev.teffun.calc.ui.screens.SettingsScreen
import dev.teffun.calc.ui.theme.CalcPalette
import dev.teffun.calc.ui.theme.CalcTheme
import dev.teffun.calc.update.UpdateState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "ru-rRU-w412dp-h915dp-420dpi")
class CalcScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun stateFor(
        raw: String,
        previous: String? = null,
        justEvaluated: Boolean = false,
        lastRounded: Boolean = false,
        settings: CalcSettings = CalcSettings()
    ): CalcUiState {
        val tokens = raw.mapIndexed { idx, ch -> RawGlyph((idx + 1).toLong(), ch) }
        val glyphs = ExpressionEngine.buildDisplayGlyphs(tokens, settings.decimalSeparator, settings.thousandsGrouping)
        val outcome = if (justEvaluated) {
            EvalOutcome.Empty
        } else {
            ExpressionEngine.evaluate(raw, settings.decimalSeparator, settings.thousandsGrouping, settings.roundingOption)
        }
        val activeOp = tokens.lastOrNull()?.ch?.takeIf { ExpressionEngine.isOperator(it) && tokens.size > 1 }
        return CalcUiState(
            tokens = tokens,
            glyphs = glyphs,
            previousExpression = previous,
            previewOutcome = outcome,
            justEvaluated = justEvaluated,
            activeOperator = activeOp,
            lastRoundedFlag = lastRounded,
            settings = settings
        )
    }

    private fun capture(name: String, advanceMs: Long = 0L, content: @Composable () -> Unit) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CalcTheme {
                content()
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        if (advanceMs > 0L) {
            composeRule.mainClock.advanceTimeBy(advanceMs)
        }
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/$name.png")
    }

    @Test
    fun captureMainIdle() {
        val state = stateFor("")
        capture("01_main_idle") {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onParen = {},
                onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
            )
        }
        composeRule.onAllNodesWithText("AC").assertCountEquals(0)
    }

    @Test
    fun captureCaretMidExpand() {
        val state = stateFor("125+50")
        // 500ms idle wait + 100ms hold + 150ms mid-collapse (scaleY ~ 0.5)
        capture("01d_caret_expand_mid", advanceMs = 750L) {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onParen = {},
                onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
            )
        }
    }

    @Test
    fun captureMainWithSimulatedStatusBarInset() {
        val state = stateFor("12480+350")
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val view = LocalView.current
            val statusBarPx = with(LocalDensity.current) { 38.dp.roundToPx() }
            LaunchedEffect(view) {
                val fakeInsets = WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusBarPx, 0, 0))
                    .build()
                val platformInsets = fakeInsets.toWindowInsets()
                if (platformInsets != null) {
                    view.dispatchApplyWindowInsets(platformInsets)
                }
            }
            CalcTheme {
                val haptics = HapticEngine(LocalContext.current)
                CalculatorScreen(
                    state = state, haptics = haptics,
                    onDigit = {}, onDecimal = {}, onOperator = {}, onParen = {},
                    onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                    onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(32L)
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/01c_main_status_bar_inset.png")
    }

    @Test
    fun captureMainExpressionAllSymbols() {
        val state = stateFor("12480+(3.5−1.2)×8÷4%")
        capture("02_main_symbols", advanceMs = 32L) {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onParen = {},
                onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
            )
        }
    }

    @Test
    fun captureMainRoundedCommit() {
        val state = stateFor(
            raw = "0.3333333333",
            previous = "1 ÷ 3 =",
            justEvaluated = true,
            lastRounded = true
        )
        capture("03_main_rounded", advanceMs = 32L) {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onParen = {},
                onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
            )
        }
    }

    @Test
    fun captureMainCommaAndActiveOperator() {
        val s = CalcSettings(decimalSeparator = DecimalSeparator.COMMA)
        val state = stateFor("48250.75×", settings = s)
        capture("04_main_comma_active_op", advanceMs = 32L) {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onParen = {},
                onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
            )
        }
    }

    @Test
    fun captureMainError() {
        val state = stateFor("128÷0")
        capture("05_main_error", advanceMs = 32L) {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onParen = {},
                onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
            )
        }
    }

    @Test
    fun captureSettingsExpanded() {
        capture("06_settings_expanded") {
            val haptics = HapticEngine(LocalContext.current)
            SettingsScreen(
                settings = CalcSettings(),
                updateState = UpdateState.Idle,
                haptics = haptics,
                onBack = {},
                onOpenAbout = {},
                onHapticScopeChange = {}, onHapticChannelChange = {},
                onHapticStrengthChange = {}, onBypassTouchChange = {}, onDecimalSeparatorChange = {},
                onRoundingChange = {}, onGroupingChange = {}, onSwipeToDeleteChange = {},
                onSaveHistoryChange = {}
            )
        }
        composeRule.onAllNodesWithText("Настройки").assertCountEquals(1)
        composeRule.onAllNodesWithText("Motion").assertCountEquals(0)
        composeRule.onAllNodesWithText("Test tap").assertCountEquals(0)
        composeRule.onAllNodesWithText("Tap character").assertCountEquals(0)
    }

    @Test
    fun captureSettingsMidScroll() {
        composeRule.setContent {
            val listState = rememberLazyListState()
            val halfPx = with(LocalDensity.current) { 34.dp.roundToPx() }
            LaunchedEffect(Unit) {
                listState.scrollToItem(0, halfPx)
            }
            CalcTheme {
                val haptics = HapticEngine(LocalContext.current)
                SettingsScreen(
                    settings = CalcSettings(),
                    updateState = UpdateState.Idle,
                    haptics = haptics,
                    onBack = {},
                    onOpenAbout = {},
                    onHapticScopeChange = {}, onHapticChannelChange = {},
                    onHapticStrengthChange = {}, onBypassTouchChange = {}, onDecimalSeparatorChange = {},
                    onRoundingChange = {}, onGroupingChange = {}, onSwipeToDeleteChange = {},
                    onSaveHistoryChange = {},
                    listState = listState
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Настройки").assertCountEquals(1)
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/06b_settings_mid_scroll.png")
    }

    @Test
    fun captureSettingsBottomCollapsed() {
        composeRule.setContent {
            CalcTheme {
                val haptics = HapticEngine(LocalContext.current)
                SettingsScreen(
                    settings = CalcSettings(),
                    updateState = UpdateState.Idle,
                    haptics = haptics,
                    onBack = {},
                    onOpenAbout = {},
                    onHapticScopeChange = {}, onHapticChannelChange = {},
                    onHapticStrengthChange = {}, onBypassTouchChange = {}, onDecimalSeparatorChange = {},
                    onRoundingChange = {}, onGroupingChange = {}, onSwipeToDeleteChange = {},
                    onSaveHistoryChange = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToIndex(3)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Настройки").assertCountEquals(1)
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/07_settings_bottom.png")
    }

    @Test
    fun captureSettingsUpdateAvailable() {
        val sampleRelease = dev.teffun.calc.update.ReleaseInfo(
            tagName = "v1.4.0",
            version = "1.4.0",
            name = "Calc v1.4.0",
            publishedAt = "2026-12-20T12:00:00Z",
            htmlUrl = "https://github.com/supeston/Calc/releases/tag/v1.4.0",
            body = "### Добавлено\n- Обновление",
            parsedNotes = dev.teffun.calc.update.ReleaseNotesParser.parse("### Добавлено\n- Обновление"),
            apkAsset = dev.teffun.calc.update.ReleaseAsset(
                name = "Calc-1.4.0.apk",
                downloadUrl = "https://github.com/supeston/Calc/releases/download/v1.4.0/Calc-1.4.0.apk",
                sizeBytes = 1_572_864L
            )
        )
        composeRule.setContent {
            CalcTheme {
                val haptics = HapticEngine(LocalContext.current)
                SettingsScreen(
                    settings = CalcSettings(),
                    updateState = UpdateState.Available(sampleRelease, sampleRelease.apkAsset!!),
                    haptics = haptics,
                    onBack = {},
                    onOpenAbout = {},
                    onHapticScopeChange = {}, onHapticChannelChange = {},
                    onHapticStrengthChange = {}, onBypassTouchChange = {}, onDecimalSeparatorChange = {},
                    onRoundingChange = {}, onGroupingChange = {}, onSwipeToDeleteChange = {},
                    onSaveHistoryChange = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToIndex(3)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/07b_settings_update_avail.png")
    }

    @Test
    fun verifyLastDigitDeleteAnimatesInsteadOfSnapping() {
        composeRule.mainClock.autoAdvance = false
        var triggerDelete by mutableStateOf(false)
        composeRule.setContent {
            val exprState = if (triggerDelete) stateFor("") else stateFor("2")
            CalcTheme {
                val haptics = HapticEngine(LocalContext.current)
                CalculatorScreen(
                    state = exprState, haptics = haptics,
                    onDigit = {}, onDecimal = {}, onOperator = {}, onParen = {},
                    onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                    onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithText("2").assertCountEquals(2) // keypad + display

        triggerDelete = true
        composeRule.mainClock.advanceTimeBy(55L)
        // The outgoing digit remains visible during the reverse stroke.
        composeRule.onAllNodesWithText("2").assertCountEquals(2)
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/01e_delete_last_digit_mid.png")

        composeRule.mainClock.advanceTimeBy(220L)
        // The empty display contains only a caret. Both digits belong to the keypad.
        composeRule.onAllNodesWithText("2").assertCountEquals(1)
        composeRule.onAllNodesWithText("0").assertCountEquals(1)
    }

    @Test
    fun captureHistorySheet() {
        val sample = listOf(
            HistoryEntry(1L, "1\u202F250 × 1.18", "1\u202F475", false, 0L),
            HistoryEntry(2L, "1 ÷ 3", "0.3333333333", true, 0L),
            HistoryEntry(3L, "(42 + 18) ÷ 4", "15", false, 0L),
            HistoryEntry(4L, "200 + 15%", "230", false, 0L)
        )
        capture("08_history_sheet") {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CalcPalette.Background.copy(alpha = 0.96f)),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                    color = CalcPalette.DisplaySurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .padding(top = 14.dp, bottom = 6.dp)
                                .size(width = 40.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(CalcPalette.Hairline)
                        )
                        HistorySheetContent(
                            history = sample,
                            onSelectEntry = { _, _ -> },
                            onDeleteEntry = {},
                            onClearAll = {}
                        )
                    }
                }
            }
        }
    }

    @Test
    fun captureHistoryEmpty() {
        capture("08b_history_empty") {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CalcPalette.Background),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                    color = CalcPalette.DisplaySurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .padding(top = 14.dp, bottom = 6.dp)
                                .size(width = 40.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(CalcPalette.Hairline)
                        )
                        HistorySheetContent(
                            history = emptyList(),
                            onSelectEntry = { _, _ -> },
                            onDeleteEntry = {},
                            onClearAll = {}
                        )
                    }
                }
            }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "ru-rRU-w360dp-h780dp-420dpi")
    fun captureMainCompact() {
        val state = stateFor("9850×1.2+450")
        capture("01b_main_compact", advanceMs = 32L) {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onParen = {},
                onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
            )
        }
    }

    @Test
    fun captureFontSpecimen() {
        capture("09_font_specimen") {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CalcPalette.Background)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Text(
                    text = "Системный шрифт — проверка глифов",
                    color = CalcPalette.TextSecondary,
                    style = TextStyle(fontFamily = FontFamily.Default, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                )
                listOf(
                    "0123456789",
                    "+ − × ÷ % =",
                    "( ) : . , ≈",
                    "12\u202F480+(3.5−1.2)×8÷4%",
                    "0.3333333333 ≈ 1:3",
                    "Настройки · История · Отклик",
                    "Деление на ноль"
                ).forEach { sample ->
                    val guideColor = Color(0x33FFFFFF)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .drawBehind {
                                drawLine(guideColor, Offset(0f, size.height * 0.78f), Offset(size.width, size.height * 0.78f), 1f)
                                drawLine(guideColor, Offset(0f, size.height * 0.44f), Offset(size.width, size.height * 0.44f), 1f)
                            },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = sample,
                            color = CalcPalette.TextPrimary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = if (sample.length > 20) 22.sp else if (sample.length > 14) 26.sp else 34.sp,
                                fontWeight = FontWeight.Normal,
                                fontFeatureSettings = "tnum, lnum"
                            )
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).forEach { w ->
                        Text(
                            text = "7+−×÷",
                            color = CalcPalette.TextPrimary,
                            style = TextStyle(fontFamily = FontFamily.Default, fontSize = 20.sp, fontWeight = w)
                        )
                    }
                }
            }
        }
    }
}
