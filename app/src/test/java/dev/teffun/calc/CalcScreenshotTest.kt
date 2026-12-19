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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.data.HistoryEntry
import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.EvalOutcome
import dev.teffun.calc.engine.ExpressionEngine
import dev.teffun.calc.engine.RawGlyph
import dev.teffun.calc.engine.RoundingOption
import dev.teffun.calc.haptics.HapticCapabilities
import dev.teffun.calc.haptics.HapticEngine
import dev.teffun.calc.ui.CalcUiState
import dev.teffun.calc.ui.components.HistorySheetContent
import dev.teffun.calc.ui.screens.CalculatorScreen
import dev.teffun.calc.ui.screens.SettingsScreen
import dev.teffun.calc.ui.theme.CalcFontFamily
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
@Config(sdk = [36], qualifiers = "en-rUS-w412dp-h915dp-420dpi")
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

    private fun capture(name: String, content: @Composable () -> Unit) {
        composeRule.setContent {
            CalcTheme {
                content()
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/$name.png")
    }

    @Test
    fun captureMainIdle() {
        val state = stateFor("")
        capture("01_main_idle") {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onSmartParen = {},
                onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
            )
        }
    }

    @Test
    fun captureMainExpressionAllSymbols() {
        val state = stateFor("12480+(3.5−1.2)×8÷4%")
        capture("02_main_symbols") {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onSmartParen = {},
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
        capture("03_main_rounded") {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onSmartParen = {},
                onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
            )
        }
    }

    @Test
    fun captureMainCommaAndActiveOperator() {
        val s = CalcSettings(decimalSeparator = DecimalSeparator.COMMA)
        val state = stateFor("48250.75×", settings = s)
        capture("04_main_comma_active_op") {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onSmartParen = {},
                onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
            )
        }
    }

    @Test
    fun captureMainError() {
        val state = stateFor("128÷0")
        capture("05_main_error") {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onSmartParen = {},
                onPercent = {}, onBackspace = {}, onClear = {}, onEquals = {},
                onOpenHistory = {}, onOpenSettings = {}, onCopyResult = {}
            )
        }
    }

    @Test
    fun captureSettingsTop() {
        capture("06_settings_top") {
            val haptics = HapticEngine(LocalContext.current)
            SettingsScreen(
                settings = CalcSettings(),
                capabilities = HapticCapabilities(
                    hasVibrator = true,
                    hasAmplitudeControl = true,
                    supportsPrimitives = true,
                    systemTouchFeedbackEnabled = false
                ),
                updateState = UpdateState.Idle,
                haptics = haptics,
                onBack = {},
                onHapticScopeChange = {}, onHapticStyleChange = {}, onHapticChannelChange = {},
                onHapticStrengthChange = {}, onBypassTouchChange = {}, onDecimalSeparatorChange = {},
                onRoundingChange = {}, onGroupingChange = {}, onSwipeToDeleteChange = {},
                onSaveHistoryChange = {}, onExpressiveMotionChange = {}, onShapeFeedbackChange = {},
                onCheckUpdates = {}
            )
        }
    }

    @Test
    fun captureSettingsBottom() {
        composeRule.setContent {
            CalcTheme {
                val haptics = HapticEngine(LocalContext.current)
                SettingsScreen(
                    settings = CalcSettings(),
                    capabilities = HapticCapabilities(
                        hasVibrator = true,
                        hasAmplitudeControl = true,
                        supportsPrimitives = true,
                        systemTouchFeedbackEnabled = false
                    ),
                    updateState = UpdateState.Idle,
                    haptics = haptics,
                    onBack = {},
                    onHapticScopeChange = {}, onHapticStyleChange = {}, onHapticChannelChange = {},
                    onHapticStrengthChange = {}, onBypassTouchChange = {}, onDecimalSeparatorChange = {},
                    onRoundingChange = {}, onGroupingChange = {}, onSwipeToDeleteChange = {},
                    onSaveHistoryChange = {}, onExpressiveMotionChange = {}, onShapeFeedbackChange = {},
                    onCheckUpdates = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToIndex(3)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/07_settings_bottom.png")
    }

    @Test
    fun captureSettingsUpdateAvailable() {
        composeRule.setContent {
            CalcTheme {
                val haptics = HapticEngine(LocalContext.current)
                SettingsScreen(
                    settings = CalcSettings(),
                    capabilities = HapticCapabilities(
                        hasVibrator = true,
                        hasAmplitudeControl = true,
                        supportsPrimitives = true,
                        systemTouchFeedbackEnabled = false
                    ),
                    updateState = UpdateState.Available(
                        version = "1.1.0",
                        downloadUrl = "https://github.com/supeston/Calc/releases/download/v1.1.0/Calc-1.1.0.apk",
                        releaseUrl = "https://github.com/supeston/Calc/releases/tag/v1.1.0",
                        notes = "Refined motion"
                    ),
                    haptics = haptics,
                    onBack = {},
                    onHapticScopeChange = {}, onHapticStyleChange = {}, onHapticChannelChange = {},
                    onHapticStrengthChange = {}, onBypassTouchChange = {}, onDecimalSeparatorChange = {},
                    onRoundingChange = {}, onGroupingChange = {}, onSwipeToDeleteChange = {},
                    onSaveHistoryChange = {}, onExpressiveMotionChange = {}, onShapeFeedbackChange = {},
                    onCheckUpdates = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToIndex(3)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/07b_settings_update_avail.png")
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
    @Config(sdk = [36], qualifiers = "en-rUS-w360dp-h780dp-420dpi")
    fun captureMainCompact() {
        val state = stateFor("9850×1.2+450")
        capture("01b_main_compact") {
            val haptics = HapticEngine(LocalContext.current)
            CalculatorScreen(
                state = state, haptics = haptics,
                onDigit = {}, onDecimal = {}, onOperator = {}, onSmartParen = {},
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
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Text(
                    text = "Google Sans Flex Specimen",
                    color = CalcPalette.TextSecondary,
                    style = TextStyle(fontFamily = CalcFontFamily, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                )
                listOf(
                    "0123456789",
                    "+ − × ÷ % =",
                    "( ) : . , ≈",
                    "12\u202F480+(3.5−1.2)×8÷4%",
                    "0.3333333333 ≈ 1:3"
                ).forEach { sample ->
                    val guideColor = Color(0x33FFFFFF)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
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
                                fontFamily = CalcFontFamily,
                                fontSize = if (sample.length > 16) 28.sp else 36.sp,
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
                            style = TextStyle(fontFamily = CalcFontFamily, fontSize = 20.sp, fontWeight = w)
                        )
                    }
                }
            }
        }
    }
}
