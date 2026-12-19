package dev.teffun.calc.ui.screens

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.teffun.calc.BuildConfig
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.data.HapticChannel
import dev.teffun.calc.data.HapticScope
import dev.teffun.calc.data.HapticStyle
import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.RoundingOption
import dev.teffun.calc.haptics.HapticCapabilities
import dev.teffun.calc.haptics.HapticEngine
import dev.teffun.calc.haptics.HapticRole
import dev.teffun.calc.ui.icons.CalcIcons
import dev.teffun.calc.ui.theme.CalcFontFamily
import dev.teffun.calc.ui.theme.CalcPalette
import dev.teffun.calc.update.GITHUB_REPO_URL
import dev.teffun.calc.update.UpdateState
import kotlin.math.roundToInt

private val GroupOuterRadius = 24.dp
private val GroupInnerRadius = 6.dp
private val GroupGap = 2.dp

@Composable
fun SettingsScreen(
    settings: CalcSettings,
    capabilities: HapticCapabilities,
    updateState: UpdateState,
    haptics: HapticEngine,
    onBack: () -> Unit,
    onHapticScopeChange: (HapticScope) -> Unit,
    onHapticStyleChange: (HapticStyle) -> Unit,
    onHapticChannelChange: (HapticChannel) -> Unit,
    onHapticStrengthChange: (Float) -> Unit,
    onBypassTouchChange: (Boolean) -> Unit,
    onDecimalSeparatorChange: (DecimalSeparator) -> Unit,
    onRoundingChange: (RoundingOption) -> Unit,
    onGroupingChange: (Boolean) -> Unit,
    onSwipeToDeleteChange: (Boolean) -> Unit,
    onSaveHistoryChange: (Boolean) -> Unit,
    onExpressiveMotionChange: (Boolean) -> Unit,
    onShapeFeedbackChange: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val openUrl: (String) -> Unit = { url ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CalcPalette.Background,
        contentColor = CalcPalette.TextPrimary,
        topBar = {
            MediumTopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = CalcFontFamily,
                            fontWeight = FontWeight.Medium
                        )
                    )
                },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onBack()
                        },
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = CalcPalette.CardContainerHigh,
                            contentColor = CalcPalette.TextPrimary
                        ),
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(42.dp)
                    ) {
                        Icon(
                            imageVector = CalcIcons.Back,
                            contentDescription = "Back",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CalcPalette.Background,
                    scrolledContainerColor = CalcPalette.DisplaySurface,
                    titleContentColor = CalcPalette.TextPrimary
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Section 1: Haptics
            item(key = "sec_haptics") {
                Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                    SectionLabel("Haptics")

                    // Trigger scope
                    GroupCard(shape = groupShape(0, 5)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CardHeader(
                                title = "Feedback trigger",
                                subtitle = "Choose which keys produce a tap"
                            )
                            ConnectedOptionRow(
                                options = HapticScope.entries.map { it.label },
                                selectedIndex = HapticScope.entries.indexOf(settings.hapticScope),
                                onSelect = { idx ->
                                    val chosen = HapticScope.entries[idx]
                                    onHapticScopeChange(chosen)
                                    if (chosen != HapticScope.OFF) {
                                        haptics.preview(
                                            view,
                                            settings.hapticStyle,
                                            settings.hapticStrength,
                                            settings.bypassTouchSetting,
                                            settings.hapticChannel
                                        )
                                    }
                                }
                            )
                        }
                    }

                    // Tap character
                    GroupCard(shape = groupShape(1, 5)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CardHeader(
                                title = "Tap character",
                                subtitle = "Single short linear-motor impulse, no buzz"
                            )
                            ConnectedOptionRow(
                                options = HapticStyle.entries.map { it.label },
                                selectedIndex = HapticStyle.entries.indexOf(settings.hapticStyle),
                                onSelect = { idx ->
                                    val style = HapticStyle.entries[idx]
                                    onHapticStyleChange(style)
                                    haptics.preview(
                                        view,
                                        style,
                                        settings.hapticStrength,
                                        settings.bypassTouchSetting,
                                        settings.hapticChannel
                                    )
                                }
                            )
                        }
                    }

                    // Strength slider (M3 1.5.0 stateful Slider)
                    GroupCard(shape = groupShape(2, 5)) {
                        HapticStrengthCard(
                            strength = settings.hapticStrength,
                            onChange = { next -> onHapticStrengthChange(next) },
                            onPreview = { valNow ->
                                haptics.preview(
                                    view,
                                    settings.hapticStyle,
                                    valNow,
                                    settings.bypassTouchSetting,
                                    settings.hapticChannel
                                )
                            }
                        )
                    }

                    // Direct Vibrator bypass (OriginOS / touch-vibration-off case)
                    GroupCard(shape = groupShape(3, 5)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "Bypass touch-vibration off",
                                        color = CalcPalette.TextPrimary,
                                        style = TextStyle(
                                            fontFamily = CalcFontFamily,
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    )
                                    Text(
                                        text = "Uses direct Vibrator API so taps fire even when system touch feedback is disabled",
                                        color = CalcPalette.TextSecondary,
                                        style = TextStyle(
                                            fontFamily = CalcFontFamily,
                                            fontSize = 12.5.sp,
                                            lineHeight = 17.sp
                                        )
                                    )
                                }
                                ExpressiveSwitch(
                                    checked = settings.bypassTouchSetting,
                                    onCheckedChange = { enabled ->
                                        onBypassTouchChange(enabled)
                                        haptics.preview(
                                            view,
                                            settings.hapticStyle,
                                            settings.hapticStrength,
                                            enabled,
                                            settings.hapticChannel
                                        )
                                    }
                                )
                            }

                            AnimatedVisibility(
                                visible = settings.bypassTouchSetting,
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                            ) {
                                val directChannels = listOf(
                                    HapticChannel.MEDIA,
                                    HapticChannel.AUTO,
                                    HapticChannel.HARDWARE,
                                    HapticChannel.ALARM
                                )
                                val selectedIdx = directChannels.indexOf(settings.hapticChannel).coerceAtLeast(0)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Vibration channel",
                                        color = CalcPalette.TextMuted,
                                        style = TextStyle(
                                            fontFamily = CalcFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    )
                                    ConnectedOptionRow(
                                        options = directChannels.map { it.label },
                                        selectedIndex = selectedIdx,
                                        onSelect = { idx ->
                                            val ch = directChannels[idx]
                                            onHapticChannelChange(ch)
                                            haptics.preview(
                                                view,
                                                settings.hapticStyle,
                                                settings.hapticStrength,
                                                true,
                                                ch
                                            )
                                        }
                                    )
                                    Text(
                                        text = directChannels[selectedIdx].caption,
                                        color = CalcPalette.TextMuted,
                                        style = TextStyle(
                                            fontFamily = CalcFontFamily,
                                            fontSize = 12.sp
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // Test tap + live hardware info
                    GroupCard(shape = groupShape(4, 5)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = hardwareStatusTitle(capabilities),
                                    color = CalcPalette.TextPrimary,
                                    style = TextStyle(
                                        fontFamily = CalcFontFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                                Text(
                                    text = if (capabilities.systemTouchFeedbackEnabled) {
                                        "System touch vibration is on"
                                    } else {
                                        "System touch vibration is off — bypass active"
                                    },
                                    color = CalcPalette.TextMuted,
                                    style = TextStyle(
                                        fontFamily = CalcFontFamily,
                                        fontSize = 12.sp
                                    )
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    haptics.preview(
                                        view,
                                        settings.hapticStyle,
                                        settings.hapticStrength,
                                        settings.bypassTouchSetting,
                                        settings.hapticChannel
                                    )
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = CalcPalette.KeyOperator,
                                    contentColor = CalcPalette.TextPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "Test tap",
                                    style = TextStyle(
                                        fontFamily = CalcFontFamily,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Section 2: Calculation & Display
            item(key = "sec_calc") {
                Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                    SectionLabel("Display & math")

                    GroupCard(shape = groupShape(0, 5)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CardHeader(
                                title = "Decimal separator",
                                subtitle = "Used on the keypad, expression, and results"
                            )
                            ConnectedOptionRow(
                                options = DecimalSeparator.entries.map { it.label },
                                selectedIndex = DecimalSeparator.entries.indexOf(settings.decimalSeparator),
                                onSelect = { idx ->
                                    haptics.trigger(view, settings, HapticRole.CONTROL)
                                    onDecimalSeparatorChange(DecimalSeparator.entries[idx])
                                }
                            )
                        }
                    }

                    GroupCard(shape = groupShape(1, 5)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CardHeader(
                                title = "Rounding",
                                subtitle = "Smart cleans repeating artifacts and marks approximations with ≈"
                            )
                            ConnectedOptionRow(
                                options = RoundingOption.entries.map { it.shortLabel },
                                selectedIndex = RoundingOption.entries.indexOf(settings.roundingOption),
                                onSelect = { idx ->
                                    haptics.trigger(view, settings, HapticRole.CONTROL)
                                    onRoundingChange(RoundingOption.entries[idx])
                                }
                            )
                        }
                    }

                    SegmentedToggleRow(
                        index = 2,
                        count = 5,
                        title = "Thousands grouping",
                        subtitle = "Format 1000000 as 1\u202F000\u202F000",
                        checked = settings.thousandsGrouping,
                        onCheckedChange = {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onGroupingChange(it)
                        }
                    )

                    SegmentedToggleRow(
                        index = 3,
                        count = 5,
                        title = "Swipe display to delete",
                        subtitle = "Swipe left across the expression to backspace",
                        checked = settings.swipeToDelete,
                        onCheckedChange = {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onSwipeToDeleteChange(it)
                        }
                    )

                    SegmentedToggleRow(
                        index = 4,
                        count = 5,
                        title = "Save history",
                        subtitle = "Keep past calculations on device",
                        checked = settings.saveHistory,
                        onCheckedChange = {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onSaveHistoryChange(it)
                        }
                    )
                }
            }

            // Section 3: Motion
            item(key = "sec_motion") {
                Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                    SectionLabel("Motion")

                    SegmentedToggleRow(
                        index = 0,
                        count = 2,
                        title = "Expressive motion",
                        subtitle = "Spring physics for display transitions and navigation",
                        checked = settings.expressiveMotion,
                        onCheckedChange = {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onExpressiveMotionChange(it)
                        }
                    )

                    SegmentedToggleRow(
                        index = 1,
                        count = 2,
                        title = "Keypad shape morph",
                        subtitle = "Compress key corner radii on touch",
                        checked = settings.shapeFeedback,
                        onCheckedChange = {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onShapeFeedbackChange(it)
                        }
                    )
                }
            }

            // Section 4: About & Updates (bottom info section)
            item(key = "sec_about") {
                Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                    SectionLabel("About")

                    Surface(
                        shape = RoundedCornerShape(GroupOuterRadius),
                        color = CalcPalette.CardContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(MaterialShapes.SoftBurst.toShape())
                                        .background(CalcPalette.KeyEquals),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "=",
                                        color = CalcPalette.KeyEqualsInk,
                                        style = TextStyle(
                                            fontFamily = CalcFontFamily,
                                            fontSize = 26.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Calc",
                                        color = CalcPalette.TextPrimary,
                                        style = TextStyle(
                                            fontFamily = CalcFontFamily,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    Text(
                                        text = "Developer: teffun · v${BuildConfig.VERSION_NAME}",
                                        color = CalcPalette.TextSecondary,
                                        style = TextStyle(
                                            fontFamily = CalcFontFamily,
                                            fontSize = 13.5.sp,
                                            fontFeatureSettings = "tnum, lnum"
                                        )
                                    )
                                }

                                FilledTonalIconButton(
                                    onClick = {
                                        haptics.trigger(view, settings, HapticRole.CONTROL)
                                        openUrl(GITHUB_REPO_URL)
                                    },
                                    shape = CircleShape,
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = CalcPalette.KeyDigit,
                                        contentColor = CalcPalette.TextSecondary
                                    ),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = CalcIcons.ArrowOut,
                                        contentDescription = "Open GitHub repository",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(CalcPalette.Hairline)
                            )

                            UpdateStatusBlock(
                                updateState = updateState,
                                onCheck = {
                                    haptics.trigger(view, settings, HapticRole.CONTROL)
                                    onCheckUpdates()
                                },
                                onDownload = { url ->
                                    haptics.trigger(view, settings, HapticRole.CONTROL)
                                    openUrl(url)
                                }
                            )
                        }
                    }
                }
            }

            item(key = "footer_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun UpdateStatusBlock(
    updateState: UpdateState,
    onCheck: () -> Unit,
    onDownload: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AnimatedContent(
                targetState = updateState,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                label = "updateLabel"
            ) { st ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val (title, sub) = when (st) {
                        UpdateState.Idle -> "Updates" to "Checks GitHub Releases"
                        UpdateState.Checking -> "Checking..." to "Querying supeston/Calc"
                        is UpdateState.UpToDate -> "Up to date" to "Version ${st.version} is latest"
                        is UpdateState.Available -> "v${st.version} available" to "Ready to download from GitHub"
                        is UpdateState.Error -> "Check failed" to st.message
                    }
                    Text(
                        text = title,
                        color = CalcPalette.TextPrimary,
                        style = TextStyle(
                            fontFamily = CalcFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = sub,
                        color = CalcPalette.TextSecondary,
                        style = TextStyle(
                            fontFamily = CalcFontFamily,
                            fontSize = 12.5.sp,
                            fontFeatureSettings = "tnum, lnum"
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (updateState is UpdateState.Available) {
                Button(
                    onClick = { onDownload(updateState.downloadUrl) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CalcPalette.KeyEquals,
                        contentColor = CalcPalette.KeyEqualsInk
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = CalcIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Download",
                        style = TextStyle(
                            fontFamily = CalcFontFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            } else {
                FilledTonalButton(
                    onClick = onCheck,
                    enabled = updateState !is UpdateState.Checking,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = CalcPalette.KeyOperator,
                        contentColor = CalcPalette.TextPrimary,
                        disabledContainerColor = CalcPalette.KeyDigit,
                        disabledContentColor = CalcPalette.TextMuted
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    if (updateState is UpdateState.Checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = CalcPalette.TextPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = CalcIcons.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "Check for updates",
                        style = TextStyle(
                            fontFamily = CalcFontFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun HapticStrengthCard(
    strength: Float,
    onChange: (Float) -> Unit,
    onPreview: (Float) -> Unit
) {
    val sliderState = rememberSliderState(
        value = strength,
        steps = 14,
        trackRange = 0.25f..1.0f
    )
    // Keep external updates synced (e.g., DataStore load)
    LaunchedEffect(strength) {
        if (kotlin.math.abs(sliderState.value - strength) > 0.01f) {
            sliderState.value = strength
        }
    }
    var lastDetent by remember { mutableIntStateOf((strength * 10f).roundToInt()) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tap strength",
                color = CalcPalette.TextPrimary,
                style = TextStyle(
                    fontFamily = CalcFontFamily,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = "${(sliderState.value * 100f).roundToInt()}%",
                color = CalcPalette.TextSecondary,
                style = TextStyle(
                    fontFamily = CalcFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum, lnum"
                )
            )
        }
        Slider(
            state = sliderState,
            onValueChange = { next ->
                onChange(next)
                val detent = (next * 10f).roundToInt()
                if (detent != lastDetent) {
                    lastDetent = detent
                    onPreview(next)
                }
            },
            onValueChangeFinished = {
                onPreview(sliderState.value)
            },
            colors = SliderDefaults.colors(
                thumbColor = CalcPalette.KeyEquals,
                activeTrackColor = CalcPalette.KeyEquals,
                inactiveTrackColor = CalcPalette.KeyDigit,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ConnectedOptionRow(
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
            ToggleButton(
                checked = index == selectedIndex,
                onCheckedChange = { if (it || index != selectedIndex) onSelect(index) },
                shapes = shapes,
                colors = ToggleButtonDefaults.colors(
                    containerColor = CalcPalette.KeyDigit,
                    contentColor = CalcPalette.TextSecondary,
                    checkedContainerColor = CalcPalette.KeyEquals,
                    checkedContentColor = CalcPalette.KeyEqualsInk
                ),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
            ) {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = CalcFontFamily,
                        fontSize = 13.sp,
                        fontWeight = if (index == selectedIndex) FontWeight.SemiBold else FontWeight.Medium,
                        fontFeatureSettings = "tnum, lnum"
                    )
                )
            }
        }
    }
}

@Composable
private fun SegmentedToggleRow(
    index: Int,
    count: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    SegmentedListItem(
        onClick = { onCheckedChange(!checked) },
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.colors(
            containerColor = CalcPalette.CardContainer,
            contentColor = CalcPalette.TextPrimary
        ),
        supportingContent = {
            Text(
                text = subtitle,
                color = CalcPalette.TextSecondary,
                style = TextStyle(
                    fontFamily = CalcFontFamily,
                    fontSize = 12.5.sp
                )
            )
        },
        trailingContent = {
            ExpressiveSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
    ) {
        Text(
            text = title,
            color = CalcPalette.TextPrimary,
            style = TextStyle(
                fontFamily = CalcFontFamily,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium
            )
        )
    }
}

@Composable
private fun ExpressiveSwitch(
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
private fun GroupCard(
    shape: Shape,
    content: @Composable () -> Unit
) {
    Surface(
        shape = shape,
        color = CalcPalette.CardContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 15.dp)) {
            content()
        }
    }
}

@Composable
private fun CardHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            color = CalcPalette.TextPrimary,
            style = TextStyle(
                fontFamily = CalcFontFamily,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium
            )
        )
        Text(
            text = subtitle,
            color = CalcPalette.TextSecondary,
            style = TextStyle(
                fontFamily = CalcFontFamily,
                fontSize = 12.5.sp
            )
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = CalcPalette.TextMuted,
        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
        style = TextStyle(
            fontFamily = CalcFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp
        )
    )
}

private fun groupShape(index: Int, count: Int): Shape = when {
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

private fun hardwareStatusTitle(caps: HapticCapabilities): String = when {
    !caps.hasVibrator -> "No vibration motor detected"
    caps.supportsPrimitives -> "Linear motor primitives ready"
    caps.hasAmplitudeControl -> "Amplitude-controlled impulse ready"
    else -> "Basic vibration motor detected"
}
