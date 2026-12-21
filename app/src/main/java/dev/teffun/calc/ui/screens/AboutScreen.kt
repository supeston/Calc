package dev.teffun.calc.ui.screens

import android.content.Intent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import dev.teffun.calc.ui.components.ExpressiveSizeSpring
import kotlinx.coroutines.flow.first
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import dev.teffun.calc.BuildConfig
import dev.teffun.calc.R
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.haptics.HapticEngine
import dev.teffun.calc.haptics.HapticRole
import dev.teffun.calc.ui.components.CalcAppIconBadge
import dev.teffun.calc.ui.components.ExpandedHeaderExtraHeight
import dev.teffun.calc.ui.components.ExpandedHeaderHeight
import dev.teffun.calc.ui.components.GroupCard
import dev.teffun.calc.ui.components.GroupGap
import dev.teffun.calc.ui.components.GroupOuterRadius
import dev.teffun.calc.ui.components.RollingNumericText
import dev.teffun.calc.ui.components.SectionLabel
import dev.teffun.calc.ui.components.SingleObjectCollapsingHeader
import dev.teffun.calc.ui.components.expressiveCollapse
import dev.teffun.calc.ui.components.expressiveExpand
import dev.teffun.calc.ui.components.groupShape
import dev.teffun.calc.ui.icons.CalcIcons
import dev.teffun.calc.ui.theme.CalcPalette
import dev.teffun.calc.update.GITHUB_REPO_URL
import dev.teffun.calc.update.InlineMarkdownSegment
import dev.teffun.calc.update.ParsedReleaseNotes
import dev.teffun.calc.update.ReleaseFeedState
import dev.teffun.calc.update.ReleaseInfo
import dev.teffun.calc.update.ReleaseNotesParser
import dev.teffun.calc.update.ReleaseSection
import dev.teffun.calc.update.ReleaseSectionKind
import dev.teffun.calc.update.UpdateChecker
import dev.teffun.calc.update.UpdateErrorReason
import dev.teffun.calc.update.UpdateState
import kotlin.math.roundToInt

@Composable
fun AboutScreen(
    settings: CalcSettings,
    updateState: UpdateState,
    releasesState: ReleaseFeedState,
    haptics: HapticEngine,
    onBack: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (ReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onInstallReady: () -> Unit,
    onRetryUpdate: () -> Unit,
    onRetryReleases: () -> Unit,
    modifier: Modifier = Modifier,
    onLoadMore: () -> Unit = {},
    currentVersion: String = BuildConfig.VERSION_NAME,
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

    val loadMore by rememberUpdatedState(onLoadMore)
    val feed = releasesState as? ReleaseFeedState.Loaded
    if (feed?.nextPage != null && !feed.loadingMore && feed.appendError == null) {
        LaunchedEffect(listState, feed.nextPage) {
            snapshotFlow {
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
            }.first { it }
            loadMore()
        }
    }

    val showStatusCard = updateState is UpdateState.Available ||
        updateState is UpdateState.Downloading ||
        updateState is UpdateState.PermissionRequired ||
        updateState is UpdateState.ReadyToInstall ||
        updateState is UpdateState.Installing ||
        updateState is UpdateState.Error

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CalcPalette.Background)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().testTag("releaseList"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = statusBarTop + ExpandedHeaderHeight + 8.dp,
                bottom = navBarBottom + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(GroupGap)
        ) {
            item(key = "about_hero_and_status") {
                Column {
                    AboutHeroCard(
                        currentVersion = currentVersion,
                        updateState = updateState,
                        onPrimaryAction = {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            when (updateState) {
                                UpdateState.Idle,
                                is UpdateState.UpToDate -> onCheckUpdates()
                                UpdateState.Checking,
                                is UpdateState.Installing -> Unit
                                is UpdateState.Available -> onDownloadUpdate(updateState.release)
                                is UpdateState.Downloading -> onCancelDownload()
                                is UpdateState.PermissionRequired -> onOpenInstallPermission()
                                is UpdateState.ReadyToInstall -> onInstallReady()
                                is UpdateState.Error -> onRetryUpdate()
                            }
                        }
                    )

                    AnimatedVisibility(
                        visible = showStatusCard,
                        enter = expressiveExpand(),
                        exit = expressiveCollapse()
                    ) {
                        UpdateStatusCard(
                            updateState = updateState,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    }
                }
            }

            item(key = "changelog_section") {
                Column(Modifier.padding(top = 18.dp)) {
                    SectionLabel(stringResource(R.string.changelog_section_title))

                    when (releasesState) {
                        ReleaseFeedState.Idle,
                        ReleaseFeedState.Loading -> {
                            GroupCard(shape = RoundedCornerShape(GroupOuterRadius)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = CalcPalette.TextSecondary,
                                        strokeWidth = 2.dp
                                    )
                                    Text(
                                        text = stringResource(R.string.changelog_loading),
                                        color = CalcPalette.TextSecondary,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Default,
                                            fontSize = 14.sp
                                        )
                                    )
                                }
                            }
                        }

                        is ReleaseFeedState.Error -> {
                            GroupCard(shape = RoundedCornerShape(GroupOuterRadius)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.changelog_error_title),
                                            color = CalcPalette.TextPrimary,
                                            style = TextStyle(
                                                fontFamily = FontFamily.Default,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        )
                                        Text(
                                            text = updateErrorMessage(releasesState.reason, releasesState.httpCode),
                                            color = CalcPalette.TextSecondary,
                                            style = TextStyle(
                                                fontFamily = FontFamily.Default,
                                                fontSize = 12.5.sp
                                            )
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            haptics.trigger(view, settings, HapticRole.CONTROL)
                                            onRetryReleases()
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = CalcPalette.KeyOperator,
                                            contentColor = CalcPalette.TextPrimary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.changelog_retry),
                                            maxLines = 1,
                                            softWrap = false,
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

                        is ReleaseFeedState.Loaded -> Unit
                    }
                }
            }

            if (feed != null) {
                itemsIndexed(feed.releases, key = { _, release -> "release_${release.tagName}" },
                    contentType = { _, _ -> "release" }) { index, release ->
                    val cmp = UpdateChecker.compareVersions(release.version, currentVersion)
                    ReleaseCard(
                        release = release,
                        isNewer = cmp > 0,
                        isInstalled = cmp == 0,
                        shape = groupShape(index, feed.releases.size),
                        onToggle = { haptics.trigger(view, settings, HapticRole.CONTROL) },
                        onOpenRelease = {
                            haptics.trigger(view, settings, HapticRole.CONTROL)
                            openUrl(release.htmlUrl)
                        },
                        modifier = Modifier.animateItem(placementSpec = null)
                    )
                }
                if (feed.nextPage != null) {
                    item(key = "next_page") {
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically) {
                            val error = feed.appendError
                            if (error != null) {
                                Text(updateErrorMessage(error.reason, error.httpCode),
                                    color = CalcPalette.TextSecondary, modifier = Modifier.weight(1f))
                                FilledTonalButton(onClick = {
                                    haptics.trigger(view, settings, HapticRole.CONTROL)
                                    loadMore()
                                }) { Text(stringResource(R.string.changelog_retry)) }
                            } else {
                                CircularProgressIndicator(Modifier.size(18.dp),
                                    color = CalcPalette.TextSecondary, strokeWidth = 2.dp)
                            }
                        }
                    }
                }
            }

            item(key = "about_github_footer") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                haptics.trigger(view, settings, HapticRole.CONTROL)
                                openUrl(GITHUB_REPO_URL)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.about_github_link),
                            color = CalcPalette.TextSecondary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                        Icon(
                            imageVector = CalcIcons.ArrowOut,
                            contentDescription = stringResource(R.string.cd_open_github),
                            tint = CalcPalette.TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        SingleObjectCollapsingHeader(
            title = stringResource(R.string.about_title),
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
private fun AboutHeroCard(
    currentVersion: String,
    updateState: UpdateState,
    onPrimaryAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = CalcPalette.CardContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CalcAppIconBadge(size = 88.dp, elevated = true)

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = stringResource(R.string.app_name),
                color = CalcPalette.TextPrimary,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = FontFamily.Default,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.about_description),
                color = CalcPalette.TextSecondary,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = FontFamily.Default,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp
                )
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.about_version_value, currentVersion),
                    color = CalcPalette.TextPrimary,
                    style = TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum, lnum"
                    ),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(CalcPalette.KeyDigit)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
                Text(
                    text = stringResource(R.string.about_developer),
                    color = CalcPalette.TextMuted,
                    style = TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            UpdatePrimaryActionButton(
                updateState = updateState,
                onClick = onPrimaryAction
            )
        }
    }
}

private enum class PrimaryActionMode {
    CHECK,
    CHECKING,
    UP_TO_DATE,
    UPDATE,
    CANCEL,
    OPEN_SETTINGS,
    INSTALL,
    INSTALLING,
    RETRY
}

@Composable
private fun UpdatePrimaryActionButton(
    updateState: UpdateState,
    onClick: () -> Unit
) {
    val mode = when (updateState) {
        UpdateState.Idle -> PrimaryActionMode.CHECK
        UpdateState.Checking -> PrimaryActionMode.CHECKING
        is UpdateState.UpToDate -> PrimaryActionMode.UP_TO_DATE
        is UpdateState.Available -> PrimaryActionMode.UPDATE
        is UpdateState.Downloading -> PrimaryActionMode.CANCEL
        is UpdateState.PermissionRequired -> PrimaryActionMode.OPEN_SETTINGS
        is UpdateState.ReadyToInstall -> PrimaryActionMode.INSTALL
        is UpdateState.Installing -> PrimaryActionMode.INSTALLING
        is UpdateState.Error -> PrimaryActionMode.RETRY
    }

    val isPrimaryFilled = mode == PrimaryActionMode.CHECK ||
        mode == PrimaryActionMode.UPDATE ||
        mode == PrimaryActionMode.OPEN_SETTINGS ||
        mode == PrimaryActionMode.INSTALL ||
        mode == PrimaryActionMode.RETRY

    val enabled = mode != PrimaryActionMode.CHECKING && mode != PrimaryActionMode.INSTALLING

    val containerColor by animateColorAsState(
        targetValue = when {
            isPrimaryFilled -> CalcPalette.KeyEquals
            mode == PrimaryActionMode.CANCEL -> CalcPalette.KeyOperator
            else -> CalcPalette.KeyDigit
        },
        animationSpec = tween(durationMillis = 180),
        label = "updateBtnBg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            isPrimaryFilled -> CalcPalette.KeyEqualsInk
            enabled -> CalcPalette.TextPrimary
            else -> CalcPalette.TextSecondary
        },
        animationSpec = tween(durationMillis = 180),
        label = "updateBtnFg"
    )

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    fadeIn(tween(150)) togetherWith fadeOut(tween(110))
                },
                label = "updateBtnContent"
            ) { activeMode ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    when (activeMode) {
                        PrimaryActionMode.CHECKING,
                        PrimaryActionMode.INSTALLING -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = contentColor,
                                strokeWidth = 2.dp
                            )
                        }
                        PrimaryActionMode.CHECK,
                        PrimaryActionMode.RETRY -> {
                            Icon(
                                imageVector = CalcIcons.Refresh,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        PrimaryActionMode.UP_TO_DATE -> {
                            Icon(
                                imageVector = CalcIcons.Check,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        PrimaryActionMode.UPDATE,
                        PrimaryActionMode.INSTALL -> {
                            Icon(
                                imageVector = CalcIcons.Download,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        PrimaryActionMode.CANCEL -> {
                            Icon(
                                imageVector = CalcIcons.Close,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        PrimaryActionMode.OPEN_SETTINGS -> {
                            Icon(
                                imageVector = CalcIcons.Settings,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    val label = when (activeMode) {
                        PrimaryActionMode.CHECK -> stringResource(R.string.updates_check_button)
                        PrimaryActionMode.CHECKING -> stringResource(R.string.updates_checking_button)
                        PrimaryActionMode.UP_TO_DATE -> stringResource(R.string.updates_uptodate_button)
                        PrimaryActionMode.UPDATE -> stringResource(R.string.updates_update_button)
                        PrimaryActionMode.CANCEL -> stringResource(R.string.updates_cancel_button)
                        PrimaryActionMode.OPEN_SETTINGS -> stringResource(R.string.updates_open_settings_button)
                        PrimaryActionMode.INSTALL -> stringResource(R.string.updates_install_button)
                        PrimaryActionMode.INSTALLING -> stringResource(R.string.updates_installing_button)
                        PrimaryActionMode.RETRY -> stringResource(R.string.updates_retry_button)
                    }

                    Text(
                        text = label,
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                        style = TextStyle(
                            fontFamily = FontFamily.Default,
                            fontSize = 14.5.sp,
                            fontWeight = if (isPrimaryFilled) FontWeight.SemiBold else FontWeight.Medium
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateStatusCard(
    updateState: UpdateState,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(GroupOuterRadius),
        color = CalcPalette.CardContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CalcPalette.DisplayBorder, RoundedCornerShape(GroupOuterRadius))
    ) {
        AnimatedContent(
            targetState = updateState,
            contentKey = { st -> st::class },
            transitionSpec = {
                fadeIn(tween(170)) togetherWith fadeOut(tween(110))
            },
            label = "updateStatusCard"
        ) { state ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (state) {
                    is UpdateState.Available -> {
                        val sizeText = UpdateChecker.formatSizeRu(state.apkAsset.sizeBytes)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.updates_available_title, state.release.version),
                                color = CalcPalette.TextPrimary,
                                style = TextStyle(
                                    fontFamily = FontFamily.Default,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum, lnum"
                                )
                            )
                            if (sizeText.isNotEmpty()) {
                                Text(
                                    text = sizeText,
                                    color = CalcPalette.TextSecondary,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Default,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum, lnum"
                                    )
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.updates_available_subtitle),
                            color = CalcPalette.TextSecondary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        )
                    }

                    is UpdateState.Downloading -> {
                        val animatedProgress by animateFloatAsState(
                            targetValue = state.progress.coerceIn(0f, 1f),
                            animationSpec = spring(stiffness = 380f, dampingRatio = 0.9f),
                            label = "downloadProgress"
                        )
                        val hasKnownTotal = state.totalBytes > 0L
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.updates_downloading_title, state.release.version),
                                color = CalcPalette.TextPrimary,
                                style = TextStyle(
                                    fontFamily = FontFamily.Default,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum, lnum"
                                )
                            )
                            if (hasKnownTotal) {
                                RollingNumericText(
                                    value = (state.progress.coerceIn(0f, 1f) * 100f).roundToInt(),
                                    suffix = "%",
                                    color = CalcPalette.TextPrimary
                                )
                            }
                        }

                        if (hasKnownTotal) {
                            LinearWavyProgressIndicator(
                                progress = { animatedProgress },
                                color = CalcPalette.KeyEquals,
                                trackColor = Color(0xFF3A3F47),
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearWavyProgressIndicator(
                                color = CalcPalette.KeyEquals,
                                trackColor = Color(0xFF3A3F47),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        val downloadedLabel = UpdateChecker.formatSizeRu(state.bytesDownloaded).ifEmpty { "0 КБ" }
                        val progressCaption = if (hasKnownTotal) {
                            stringResource(
                                R.string.updates_downloading_progress,
                                downloadedLabel,
                                UpdateChecker.formatSizeRu(state.totalBytes)
                            )
                        } else {
                            stringResource(R.string.updates_downloading_progress_unknown, downloadedLabel)
                        }
                        Text(
                            text = progressCaption,
                            color = CalcPalette.TextSecondary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 12.5.sp,
                                fontFeatureSettings = "tnum, lnum"
                            )
                        )
                    }

                    is UpdateState.PermissionRequired -> {
                        Text(
                            text = stringResource(R.string.updates_permission_title),
                            color = CalcPalette.TextPrimary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = stringResource(R.string.updates_permission_subtitle),
                            color = CalcPalette.TextSecondary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        )
                    }

                    is UpdateState.ReadyToInstall -> {
                        val sizeText = UpdateChecker.formatSizeRu(state.apkAsset.sizeBytes)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.updates_ready_title),
                                color = CalcPalette.TextPrimary,
                                style = TextStyle(
                                    fontFamily = FontFamily.Default,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            if (sizeText.isNotEmpty()) {
                                Text(
                                    text = sizeText,
                                    color = CalcPalette.TextSecondary,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Default,
                                        fontSize = 12.5.sp,
                                        fontFeatureSettings = "tnum, lnum"
                                    )
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.updates_ready_subtitle, state.release.version),
                            color = CalcPalette.TextSecondary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 13.sp,
                                fontFeatureSettings = "tnum, lnum"
                            )
                        )
                    }

                    is UpdateState.Installing -> {
                        Text(
                            text = stringResource(R.string.updates_installing_title),
                            color = CalcPalette.TextPrimary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = stringResource(R.string.updates_installing_subtitle),
                            color = CalcPalette.TextSecondary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        )
                    }

                    is UpdateState.Error -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = CalcIcons.AlertCircle,
                                contentDescription = null,
                                tint = CalcPalette.TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.updates_error_title),
                                color = CalcPalette.TextPrimary,
                                style = TextStyle(
                                    fontFamily = FontFamily.Default,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                        Text(
                            text = updateErrorMessage(state.reason, state.httpCode),
                            color = CalcPalette.TextSecondary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        )
                    }

                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun ReleaseCard(
    release: ReleaseInfo,
    isNewer: Boolean,
    isInstalled: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    onOpenRelease: () -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier
) {
    val dateLabel = remember(release.publishedAt) {
        ReleaseNotesParser.formatRussianDate(release.publishedAt)
    }

    GroupCard(shape = shape, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.about_version_short, release.version),
                            color = CalcPalette.TextPrimary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum, lnum"
                            )
                        )
                        if (isNewer) {
                            StatusChip(
                                text = stringResource(R.string.changelog_badge_new),
                                containerColor = CalcPalette.KeyEquals,
                                contentColor = CalcPalette.KeyEqualsInk
                            )
                        } else if (isInstalled) {
                            StatusChip(
                                text = stringResource(R.string.changelog_badge_installed),
                                containerColor = CalcPalette.KeyOperator,
                                contentColor = CalcPalette.TextPrimary
                            )
                        }
                    }
                    if (dateLabel.isNotEmpty()) {
                        Text(
                            text = dateLabel,
                            color = CalcPalette.TextMuted,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 12.5.sp,
                                fontFeatureSettings = "tnum, lnum"
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(CalcPalette.KeyDigit)
                        .clickable(onClick = onOpenRelease),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CalcIcons.ArrowOut,
                        contentDescription = stringResource(R.string.changelog_open_release),
                        tint = CalcPalette.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            val preview = release.parsedNotes.preview
            if (preview == null) {
                ParsedReleaseNotesView(notes = release.parsedNotes)
            } else {
                var expanded by rememberSaveable(release.tagName) { mutableStateOf(false) }
                AnimatedContent(
                    targetState = expanded,
                    transitionSpec = {
                        (fadeIn(tween(175, 65)) togetherWith fadeOut(tween(105)))
                            .using(SizeTransform { _, _ -> ExpressiveSizeSpring })
                    },
                    label = "releaseNotes"
                ) { full ->
                    if (full) ParsedReleaseNotesView(release.parsedNotes)
                    else Text(preview, color = CalcPalette.TextSecondary,
                        style = TextStyle(fontSize = 13.5.sp, lineHeight = 19.sp))
                }
                val angle by animateFloatAsState(if (expanded) -90f else 90f,
                    spring(0.85f, 520f), label = "toggleNotes")
                Row(
                    Modifier.clip(CircleShape).background(CalcPalette.KeyDigit)
                        .testTag("toggle_${release.tagName}")
                        .clickable { onToggle(); expanded = !expanded }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(stringResource(if (expanded) R.string.changelog_collapse else R.string.changelog_expand),
                        color = CalcPalette.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Icon(CalcIcons.ChevronRight, null, Modifier.size(16.dp).rotate(angle),
                        tint = CalcPalette.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun ParsedReleaseNotesView(notes: ParsedReleaseNotes) {
    if (notes.isEmpty) {
        Text(
            text = stringResource(R.string.changelog_empty_notes),
            color = CalcPalette.TextMuted,
            style = TextStyle(
                fontFamily = FontFamily.Default,
                fontSize = 13.5.sp
            )
        )
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        notes.sections.forEach { section ->
            ReleaseSectionView(section = section)
        }
    }
}

@Composable
private fun ReleaseSectionView(section: ReleaseSection) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (section.kind) {
            ReleaseSectionKind.ADDED -> SectionBadge(
                label = stringResource(R.string.changelog_kind_added),
                icon = CalcIcons.Plus,
                containerColor = Color(0xFF2E3339),
                contentColor = CalcPalette.TextPrimary
            )
            ReleaseSectionKind.CHANGED -> SectionBadge(
                label = stringResource(R.string.changelog_kind_changed),
                icon = CalcIcons.Swap,
                containerColor = Color(0xFF262A30),
                contentColor = Color(0xFFD5DAE1)
            )
            ReleaseSectionKind.FIXED -> SectionBadge(
                label = stringResource(R.string.changelog_kind_fixed),
                icon = CalcIcons.Check,
                containerColor = Color(0xFF24282E),
                contentColor = Color(0xFFC2C8D1)
            )
            ReleaseSectionKind.REMOVED -> SectionBadge(
                label = stringResource(R.string.changelog_kind_removed),
                icon = CalcIcons.Minus,
                containerColor = Color(0xFF1F2227),
                contentColor = CalcPalette.TextSecondary
            )
            ReleaseSectionKind.OTHER -> {
                if (!section.title.isNullOrBlank()) {
                    Text(
                        text = section.title,
                        color = CalcPalette.TextPrimary,
                        style = TextStyle(
                            fontFamily = FontFamily.Default,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }

        if (section.kind == ReleaseSectionKind.OTHER && section.title == null && section.items.size == 1) {
            Text(
                text = formatInlineMarkdown(section.items.first()),
                color = CalcPalette.TextSecondary,
                style = TextStyle(
                    fontFamily = FontFamily.Default,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                section.items.forEach { bullet ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(CalcPalette.TextMuted)
                        )
                        Text(
                            text = formatInlineMarkdown(bullet),
                            color = CalcPalette.TextSecondary,
                            style = TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionBadge(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                fontFamily = FontFamily.Default,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp
            )
        )
    }
}

@Composable
private fun StatusChip(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Text(
        text = text,
        color = contentColor,
        maxLines = 1,
        softWrap = false,
        style = TextStyle(
            fontFamily = FontFamily.Default,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
        ),
        modifier = Modifier
            .clip(CircleShape)
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

@Composable
private fun formatInlineMarkdown(raw: String): AnnotatedString = remember(raw) {
    val segments = ReleaseNotesParser.parseInlineMarkdown(raw)
    buildAnnotatedString {
        segments.forEach { segment ->
            when (segment) {
                is InlineMarkdownSegment.Plain -> append(segment.text)
                is InlineMarkdownSegment.Bold -> {
                    pushStyle(SpanStyle(color = CalcPalette.TextPrimary, fontWeight = FontWeight.SemiBold))
                    append(segment.text)
                    pop()
                }
                is InlineMarkdownSegment.Code -> {
                    pushStyle(
                        SpanStyle(
                            color = CalcPalette.TextPrimary,
                            background = CalcPalette.KeyDigit,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    append(segment.text)
                    pop()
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
    UpdateErrorReason.NO_APK_ASSET -> stringResource(R.string.updates_error_no_apk)
    UpdateErrorReason.PARSE_ERROR -> stringResource(R.string.updates_error_parse)
    UpdateErrorReason.NETWORK_ERROR -> stringResource(R.string.updates_error_network)
    UpdateErrorReason.DOWNLOAD_FAILED -> stringResource(R.string.updates_error_download)
    UpdateErrorReason.INSUFFICIENT_STORAGE -> stringResource(R.string.updates_error_storage)
    UpdateErrorReason.PACKAGE_CONFLICT -> stringResource(R.string.updates_error_conflict)
    UpdateErrorReason.PACKAGE_INVALID -> stringResource(R.string.updates_error_invalid_package)
    UpdateErrorReason.INSTALL_ABORTED -> stringResource(R.string.updates_error_aborted)
    UpdateErrorReason.INSTALL_FAILED -> stringResource(R.string.updates_error_install)
}
