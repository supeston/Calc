package dev.teffun.calc.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.teffun.calc.BuildConfig
import dev.teffun.calc.R
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.data.HapticChannel
import dev.teffun.calc.data.HapticScope
import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.RoundingOption
import dev.teffun.calc.haptics.HapticEngine
import dev.teffun.calc.haptics.HapticRole
import dev.teffun.calc.ui.components.CalcAppIconBadge
import dev.teffun.calc.ui.components.CardHeader
import dev.teffun.calc.ui.components.ConnectedOptionGrid2x2
import dev.teffun.calc.ui.components.ConnectedOptionRow
import dev.teffun.calc.ui.components.ExpandedHeaderExtraHeight
import dev.teffun.calc.ui.components.ExpandedHeaderHeight
import dev.teffun.calc.ui.components.ExpressiveSwitch
import dev.teffun.calc.ui.components.GroupCard
import dev.teffun.calc.ui.components.GroupGap
import dev.teffun.calc.ui.components.PressableCard
import dev.teffun.calc.ui.components.RollingNumericText
import dev.teffun.calc.ui.components.SectionLabel
import dev.teffun.calc.ui.components.SingleObjectCollapsingHeader
import dev.teffun.calc.ui.components.expressiveCollapse
import dev.teffun.calc.ui.components.expressiveExpand
import dev.teffun.calc.ui.components.groupShape
import dev.teffun.calc.ui.icons.CalcIcons
import dev.teffun.calc.ui.theme.CalcPalette
import dev.teffun.calc.update.UpdateState
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: CalcSettings,
    updateState: UpdateState,
    haptics: HapticEngine,
    onBack: () -> Unit,
    onOpenAbout: () -> Unit,
    onHapticScopeChange: (HapticScope) -> Unit,
    onHapticChannelChange: (HapticChannel) -> Unit,
    onHapticStrengthChange: (Float) -> Unit,
    onBypassTouchChange: (Boolean) -> Unit,
    onDecimalSeparatorChange: (DecimalSeparator) -> Unit,
    onRoundingChange: (RoundingOption) -> Unit,
    onGroupingChange: (Boolean) -> Unit,
    onSwipeToDeleteChange: (Boolean) -> Unit,
    onSaveHistoryChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onLiveAnswersChange: (Boolean) -> Unit = {},
    onShowStepsChange: (Boolean) -> Unit = {},
    onNumberScrubbingChange: (Boolean) -> Unit = {},
    listState: LazyListState = rememberLazyListState()
) {
    val view = LocalView.current
    val density = LocalDensity.current

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val collapseRangePx = with(density) { ExpandedHeaderExtraHeight.toPx() }

    val collapseFraction by remember(collapseRangePx) {
        derivedStateOf {
            when {
                collapseRangePx <= 0f -> 0f
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
            }
        }
    }

    val hapticsEnabled = settings.hapticScope != HapticScope.OFF
    val hasUpdateBadge = updateState is UpdateState.Available ||
        updateState is UpdateState.Downloading ||
        updateState is UpdateState.PermissionRequired ||
        updateState is UpdateState.ReadyToInstall

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CalcPalette.Background)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = statusBarTop + ExpandedHeaderHeight + 8.dp,
                bottom = navBarBottom + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item(key = "sec_input_haptics") {
                Column {
                    SectionLabel(stringResource(R.string.section_input_haptics))

                    Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                        GroupCard(shape = groupShape(0, 3)) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                CardHeader(
                                    title = stringResource(R.string.haptic_scope_title),
                                    subtitle = stringResource(R.string.haptic_scope_subtitle)
                                )
                                ConnectedOptionRow(
                                    options = HapticScope.entries.map { hapticScopeLabel(it) },
                                    selectedIndex = HapticScope.entries.indexOf(settings.hapticScope),
                                    onSelect = { idx ->
                                        val chosen = HapticScope.entries[idx]
                                        onHapticScopeChange(chosen)
                                        if (chosen != HapticScope.OFF) {
                                            haptics.preview(
                                                view,
                                                settings.hapticStrength,
                                                settings.bypassTouchSetting,
                                                settings.hapticChannel
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = hapticsEnabled,
                            enter = expressiveExpand(),
                            exit = expressiveCollapse()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                                GroupCard(shape = groupShape(1, 3)) {
                                    HapticStrengthCard(
                                        strength = settings.hapticStrength,
                                        onChange = onHapticStrengthChange,
                                        onPreview = { valNow ->
                                            haptics.preview(
                                                view,
                                                valNow,
                                                settings.bypassTouchSetting,
                                                settings.hapticChannel
                                            )
                                        }
                                    )
                                }

                                GroupCard(shape = groupShape(1, 3)) {
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(R.string.bypass_touch_title),
                                                color = CalcPalette.TextPrimary,
                                                style = TextStyle(
                                                    fontFamily = FontFamily.Default,
                                                    fontSize = 15.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 12.dp)
                                            )
                                            ExpressiveSwitch(
                                                checked = settings.bypassTouchSetting,
                                                onCheckedChange = { enabled ->
                                                    onBypassTouchChange(enabled)
                                                    haptics.preview(
                                                        view,
                                                        settings.hapticStrength,
                                                        enabled,
                                                        settings.hapticChannel
                                                    )
                                                }
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = settings.bypassTouchSetting,
                                            enter = expressiveExpand(),
                                            exit = expressiveCollapse()
                                        ) {
                                            val directChannels = listOf(
                                                HapticChannel.MEDIA,
                                                HapticChannel.AUTO,
                                                HapticChannel.HARDWARE,
                                                HapticChannel.ALARM
                                            )
                                            val selectedIdx = directChannels
                                                .indexOf(settings.hapticChannel)
                                                .coerceAtLeast(0)

                                            Column(
                                                modifier = Modifier.padding(top = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.haptic_channel_label),
                                                    color = CalcPalette.TextMuted,
                                                    style = TextStyle(
                                                        fontFamily = FontFamily.Default,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                )
                                                ConnectedOptionGrid2x2(
                                                    options = directChannels.map { hapticChannelLabel(it) },
                                                    selectedIndex = selectedIdx,
                                                    onSelect = { idx ->
                                                        val ch = directChannels[idx]
                                                        onHapticChannelChange(ch)
                                                        haptics.preview(
                                                            view,
                                                            settings.hapticStrength,
                                                            true,
                                                            ch
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SegmentedToggleRow(
                            index = 2,
                            count = 3,
                            title = stringResource(R.string.swipe_delete_title),
                            subtitle = stringResource(R.string.swipe_delete_subtitle),
                            checked = settings.swipeToDelete,
                            onCheckedChange = {
                                haptics.trigger(view, settings, HapticRole.CONTROL)
                                onSwipeToDeleteChange(it)
                            }
                        )
                    }
                }
            }

            item(key = "sec_calculations") {
                Column {
                    SectionLabel(stringResource(R.string.section_calculations))

                    Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                        GroupCard(shape = groupShape(0, 3)) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                CardHeader(
                                    title = stringResource(R.string.decimal_separator_title),
                                    subtitle = stringResource(R.string.decimal_separator_subtitle)
                                )
                                ConnectedOptionRow(
                                    options = DecimalSeparator.entries.map { decimalSeparatorLabel(it) },
                                    selectedIndex = DecimalSeparator.entries.indexOf(settings.decimalSeparator),
                                    onSelect = { idx ->
                                        haptics.trigger(view, settings, HapticRole.CONTROL)
                                        onDecimalSeparatorChange(DecimalSeparator.entries[idx])
                                    }
                                )
                            }
                        }

                        GroupCard(shape = groupShape(1, 3)) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                CardHeader(
                                    title = stringResource(R.string.rounding_title),
                                    subtitle = stringResource(R.string.rounding_subtitle)
                                )
                                ConnectedOptionRow(
                                    options = RoundingOption.entries.map { roundingShortLabel(it) },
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
                            count = 3,
                            title = stringResource(R.string.grouping_title),
                            subtitle = stringResource(R.string.grouping_subtitle),
                            checked = settings.thousandsGrouping,
                            onCheckedChange = {
                                haptics.trigger(view, settings, HapticRole.CONTROL)
                                onGroupingChange(it)
                            }
                        )
                    }
                }
            }

            item(key = "sec_tools") {
                Column {
                    SectionLabel(stringResource(R.string.section_tools))
                    Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                        SegmentedToggleRow(0, 3, stringResource(R.string.live_answers),
                            stringResource(R.string.live_answers_description), settings.liveAnswers) {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onLiveAnswersChange(it)
                        }
                        SegmentedToggleRow(1, 3, stringResource(R.string.steps),
                            stringResource(R.string.steps_description), settings.showSteps) {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onShowStepsChange(it)
                        }
                        SegmentedToggleRow(2, 3, stringResource(R.string.scrubbing),
                            stringResource(R.string.scrubbing_description), settings.numberScrubbing) {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onNumberScrubbingChange(it)
                        }
                    }
                }
            }

            item(key = "sec_data") {
                Column {
                    SectionLabel(stringResource(R.string.section_data))

                    SegmentedToggleRow(
                        index = 0,
                        count = 1,
                        title = stringResource(R.string.save_history_title),
                        subtitle = stringResource(R.string.save_history_subtitle),
                        checked = settings.saveHistory,
                        onCheckedChange = {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onSaveHistoryChange(it)
                        }
                    )
                }
            }

            item(key = "sec_about") {
                Column {
                    SectionLabel(stringResource(R.string.section_about))

                    PressableCard(
                        onClick = {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onOpenAbout()
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CalcAppIconBadge(size = 48.dp, elevated = false)

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    color = CalcPalette.TextPrimary,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Default,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.about_version_short, BuildConfig.VERSION_NAME),
                                        color = CalcPalette.TextSecondary,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Default,
                                            fontSize = 13.5.sp,
                                            fontFeatureSettings = "tnum, lnum"
                                        )
                                    )
                                    if (hasUpdateBadge) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(CalcPalette.KeyDigitPressed)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(CalcPalette.KeyEquals)
                                            )
                                            Text(
                                                text = stringResource(R.string.about_update_badge),
                                                color = CalcPalette.TextPrimary,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = TextStyle(
                                                    fontFamily = FontFamily.Default,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            Icon(
                                imageVector = CalcIcons.ChevronRight,
                                contentDescription = null,
                                tint = CalcPalette.TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        SingleObjectCollapsingHeader(
            title = stringResource(R.string.settings_title),
            collapseFraction = collapseFraction,
            statusBarTopPx = with(density) { statusBarTop.toPx() },
            onBack = {
                haptics.trigger(view, settings, HapticRole.CONTROL)
                onBack()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(1f)
        )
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
    LaunchedEffect(strength) {
        if (abs(sliderState.value - strength) > 0.01f) {
            sliderState.value = strength
        }
    }
    var lastDetent by remember { mutableIntStateOf((strength * 10f).roundToInt()) }
    val percent = (sliderState.value * 100f).roundToInt()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.haptic_strength_title),
                color = CalcPalette.TextPrimary,
                style = TextStyle(
                    fontFamily = FontFamily.Default,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            RollingNumericText(
                value = percent,
                suffix = "%",
                color = CalcPalette.TextSecondary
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
                    fontFamily = FontFamily.Default,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    fontFeatureSettings = "tnum, lnum"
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
                fontFamily = FontFamily.Default,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium
            )
        )
    }
}

@Composable
private fun hapticScopeLabel(scope: HapticScope): String = stringResource(
    when (scope) {
        HapticScope.ALL -> R.string.haptic_scope_all
        HapticScope.OPERATORS -> R.string.haptic_scope_operators
        HapticScope.EQUALS_ONLY -> R.string.haptic_scope_equals
        HapticScope.OFF -> R.string.haptic_scope_off
    }
)

@Composable
private fun hapticChannelLabel(channel: HapticChannel): String = stringResource(
    when (channel) {
        HapticChannel.MEDIA -> R.string.haptic_channel_media
        HapticChannel.AUTO -> R.string.haptic_channel_auto
        HapticChannel.HARDWARE -> R.string.haptic_channel_hardware
        HapticChannel.ALARM -> R.string.haptic_channel_alarm
        HapticChannel.SYSTEM -> R.string.haptic_channel_system
    }
)

@Composable
private fun decimalSeparatorLabel(separator: DecimalSeparator): String = stringResource(
    when (separator) {
        DecimalSeparator.DOT -> R.string.decimal_dot
        DecimalSeparator.COMMA -> R.string.decimal_comma
    }
)

@Composable
private fun roundingShortLabel(option: RoundingOption): String = when (option) {
    RoundingOption.SMART -> stringResource(R.string.rounding_smart)
    RoundingOption.TWO -> "2"
    RoundingOption.FOUR -> "4"
    RoundingOption.EIGHT -> "8"
    RoundingOption.MAX -> stringResource(R.string.rounding_max)
}
