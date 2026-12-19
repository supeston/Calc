package dev.teffun.calc.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import dev.teffun.calc.BuildConfig
import dev.teffun.calc.R
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.data.HapticChannel
import dev.teffun.calc.data.HapticScope
import dev.teffun.calc.engine.DecimalSeparator
import dev.teffun.calc.engine.RoundingOption
import dev.teffun.calc.haptics.HapticEngine
import dev.teffun.calc.haptics.HapticRole
import dev.teffun.calc.ui.icons.CalcIcons
import dev.teffun.calc.ui.theme.CalcPalette
import dev.teffun.calc.update.GITHUB_REPO_URL
import dev.teffun.calc.update.UpdateErrorReason
import dev.teffun.calc.update.UpdateState
import kotlin.math.abs
import kotlin.math.roundToInt

private val GroupOuterRadius = 24.dp
private val GroupInnerRadius = 6.dp
private val GroupGap = 2.dp

private val CollapsedHeaderHeight = 64.dp
private val ExpandedHeaderExtraHeight = 68.dp
private val ExpandedHeaderHeight = CollapsedHeaderHeight + ExpandedHeaderExtraHeight
private val TitleHorizontalEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
fun SettingsScreen(
    settings: CalcSettings,
    updateState: UpdateState,
    haptics: HapticEngine,
    onBack: () -> Unit,
    onHapticScopeChange: (HapticScope) -> Unit,
    onHapticChannelChange: (HapticChannel) -> Unit,
    onHapticStrengthChange: (Float) -> Unit,
    onBypassTouchChange: (Boolean) -> Unit,
    onDecimalSeparatorChange: (DecimalSeparator) -> Unit,
    onRoundingChange: (RoundingOption) -> Unit,
    onGroupingChange: (Boolean) -> Unit,
    onSwipeToDeleteChange: (Boolean) -> Unit,
    onSaveHistoryChange: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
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

    val openUrl: (String) -> Unit = { url ->
        try {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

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
                bottom = navBarBottom + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "sec_haptics") {
                Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                    SectionLabel(stringResource(R.string.section_haptics))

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

                    GroupCard(shape = groupShape(2, 3)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = stringResource(R.string.bypass_touch_title),
                                        color = CalcPalette.TextPrimary,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Default,
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    )
                                    Text(
                                        text = stringResource(R.string.bypass_touch_subtitle),
                                        color = CalcPalette.TextSecondary,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Default,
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
                                        text = stringResource(R.string.haptic_channel_label),
                                        color = CalcPalette.TextMuted,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Default,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    )
                                    ConnectedOptionRow(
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
                                    Text(
                                        text = hapticChannelCaption(directChannels[selectedIdx]),
                                        color = CalcPalette.TextMuted,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Default,
                                            fontSize = 12.sp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "sec_calc") {
                Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                    SectionLabel(stringResource(R.string.section_display))

                    GroupCard(shape = groupShape(0, 5)) {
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

                    GroupCard(shape = groupShape(1, 5)) {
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
                        count = 5,
                        title = stringResource(R.string.grouping_title),
                        subtitle = stringResource(R.string.grouping_subtitle),
                        checked = settings.thousandsGrouping,
                        onCheckedChange = {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onGroupingChange(it)
                        }
                    )

                    SegmentedToggleRow(
                        index = 3,
                        count = 5,
                        title = stringResource(R.string.swipe_delete_title),
                        subtitle = stringResource(R.string.swipe_delete_subtitle),
                        checked = settings.swipeToDelete,
                        onCheckedChange = {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            onSwipeToDeleteChange(it)
                        }
                    )

                    SegmentedToggleRow(
                        index = 4,
                        count = 5,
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
                Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                    SectionLabel(stringResource(R.string.section_about))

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
                                            fontFamily = FontFamily.Default,
                                            fontSize = 26.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        color = CalcPalette.TextPrimary,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Default,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    Text(
                                        text = stringResource(R.string.about_dev_version, BuildConfig.VERSION_NAME),
                                        color = CalcPalette.TextSecondary,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Default,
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
                                        contentDescription = stringResource(R.string.cd_open_github),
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
        }

        // Single-object collapsing header: one Text("Настройки") translating & scaling continuously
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
private fun SingleObjectCollapsingHeader(
    title: String,
    collapseFraction: Float,
    statusBarTopPx: Float,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val collapsedPx = with(density) { CollapsedHeaderHeight.toPx() }
    val expandedExtraPx = with(density) { ExpandedHeaderExtraHeight.toPx() }
    val expandedHeightPx = collapsedPx + expandedExtraPx
    val currentHeightPx = expandedHeightPx - expandedExtraPx * collapseFraction
    val currentHeightDp = with(density) { (statusBarTopPx + currentHeightPx).toDp() }

    val bgColor = lerp(CalcPalette.Background, CalcPalette.DisplaySurface, collapseFraction)
    val hairlineAlpha = ((collapseFraction - 0.65f) / 0.35f).coerceIn(0f, 1f) * 0.85f

    var titleHeightPx by remember { mutableFloatStateOf(0f) }

    val startX = with(density) { 20.dp.toPx() }
    val endX = with(density) { 70.dp.toPx() }
    val txProgress = TitleHorizontalEase.transform((collapseFraction / 0.62f).coerceIn(0f, 1f))
    val tx = startX + (endX - startX) * txProgress

    val startY = statusBarTopPx + collapsedPx + (expandedExtraPx - titleHeightPx) * 0.5f - with(density) { 2.dp.toPx() }
    val endY = statusBarTopPx + (collapsedPx - titleHeightPx) * 0.5f
    val ty = startY + (endY - startY) * collapseFraction

    val titleScale = 1f + (21f / 32f - 1f) * collapseFraction

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(currentHeightDp)
            .background(bgColor)
    ) {
        FilledTonalIconButton(
            onClick = onBack,
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = CalcPalette.CardContainerHigh,
                contentColor = CalcPalette.TextPrimary
            ),
            modifier = Modifier
                .padding(
                    start = 14.dp,
                    top = with(density) { (statusBarTopPx + (collapsedPx - 42.dp.toPx()) * 0.5f).toDp() }
                )
                .size(42.dp)
        ) {
            Icon(
                imageVector = CalcIcons.Back,
                contentDescription = stringResource(R.string.cd_back),
                modifier = Modifier.size(20.dp)
            )
        }

        // Single title composable for both expanded and collapsed states — never duplicated or clipped
        Text(
            text = title,
            color = CalcPalette.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = FontFamily.Default,
                fontSize = 32.sp,
                fontWeight = FontWeight.Medium
            ),
            modifier = Modifier
                .onSizeChanged { titleHeightPx = it.height.toFloat() }
                .graphicsLayer {
                    translationX = tx
                    translationY = ty
                    scaleX = titleScale
                    scaleY = titleScale
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
        )

        if (hairlineAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(CalcPalette.Hairline.copy(alpha = hairlineAlpha))
            )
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
                val (title, sub) = when (st) {
                    UpdateState.Idle -> stringResource(R.string.updates_idle_title) to
                        stringResource(R.string.updates_idle_subtitle)
                    UpdateState.Checking -> stringResource(R.string.updates_checking_title) to
                        stringResource(R.string.updates_checking_subtitle)
                    is UpdateState.UpToDate -> stringResource(R.string.updates_uptodate_title) to
                        stringResource(R.string.updates_uptodate_subtitle, st.version)
                    is UpdateState.Available -> stringResource(R.string.updates_available_title, st.version) to
                        stringResource(R.string.updates_available_subtitle)
                    is UpdateState.Error -> stringResource(R.string.updates_error_title) to
                        updateErrorMessage(st.reason, st.httpCode)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        color = CalcPalette.TextPrimary,
                        style = TextStyle(
                            fontFamily = FontFamily.Default,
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
                            fontFamily = FontFamily.Default,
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
                        text = stringResource(R.string.updates_download_button),
                        maxLines = 1,
                        style = TextStyle(
                            fontFamily = FontFamily.Default,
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
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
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
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.updates_check_button),
                        maxLines = 1,
                        style = TextStyle(
                            fontFamily = FontFamily.Default,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun updateErrorMessage(reason: UpdateErrorReason, httpCode: Int?): String = when (reason) {
    UpdateErrorReason.NO_RELEASES -> stringResource(R.string.updates_error_no_releases)
    UpdateErrorReason.HTTP_ERROR -> stringResource(R.string.updates_error_http, httpCode ?: 0)
    UpdateErrorReason.INVALID_METADATA -> stringResource(R.string.updates_error_invalid_metadata)
    UpdateErrorReason.PARSE_ERROR -> stringResource(R.string.updates_error_parse)
    UpdateErrorReason.NETWORK_ERROR -> stringResource(R.string.updates_error_network)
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
private fun hapticChannelCaption(channel: HapticChannel): String = stringResource(
    when (channel) {
        HapticChannel.MEDIA -> R.string.haptic_channel_media_caption
        HapticChannel.AUTO -> R.string.haptic_channel_auto_caption
        HapticChannel.HARDWARE -> R.string.haptic_channel_hardware_caption
        HapticChannel.ALARM -> R.string.haptic_channel_alarm_caption
        HapticChannel.SYSTEM -> R.string.haptic_channel_system_caption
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
            Text(
                text = "${(sliderState.value * 100f).roundToInt()}%",
                color = CalcPalette.TextSecondary,
                style = TextStyle(
                    fontFamily = FontFamily.Default,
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
                        fontFamily = FontFamily.Default,
                        fontSize = 12.5.sp,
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
                    fontFamily = FontFamily.Default,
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
                fontFamily = FontFamily.Default,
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
                fontFamily = FontFamily.Default,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium
            )
        )
        Text(
            text = subtitle,
            color = CalcPalette.TextSecondary,
            style = TextStyle(
                fontFamily = FontFamily.Default,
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
            fontFamily = FontFamily.Default,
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
