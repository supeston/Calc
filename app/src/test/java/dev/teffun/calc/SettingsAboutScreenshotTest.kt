package dev.teffun.calc

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.data.HapticScope
import dev.teffun.calc.haptics.HapticEngine
import dev.teffun.calc.ui.screens.AboutScreen
import dev.teffun.calc.ui.screens.SettingsScreen
import dev.teffun.calc.ui.theme.CalcTheme
import dev.teffun.calc.update.ReleaseAsset
import dev.teffun.calc.update.ReleaseFeedState
import dev.teffun.calc.update.ReleaseInfo
import dev.teffun.calc.update.ReleaseNotesParser
import dev.teffun.calc.update.UpdateErrorReason
import dev.teffun.calc.update.UpdateState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "ru-rRU-w412dp-h915dp-420dpi")
class SettingsAboutScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleAsset(version: String, sizeBytes: Long = 1_572_864L) = ReleaseAsset(
        name = "Calc-$version.apk",
        downloadUrl = "https://github.com/supeston/Calc/releases/download/v$version/Calc-$version.apk",
        sizeBytes = sizeBytes
    )

    private fun sampleReleases(): List<ReleaseInfo> {
        val v140Body = """
            ### Добавлено
            - Быстрый выбор темы в настройках
            - Экспорт истории в текстовый файл

            ### Изменено
            - Обновлён макет карточек в истории версий

            ### Исправлено
            - Повторное нажатие при слабом соединении

            ### Удалено
            - Лишние технические подписи
        """.trimIndent()
        val v130Body = """
            ### Добавлено
            - Отдельный экран «О приложении» с историей версий
            - Загрузка и установка обновлений прямо в приложении

            ### Изменено
            - Настройки разделены на четыре понятные категории
            - Подписи стали короче и проще

            ### Исправлено
            - Выравнивание кнопок на компактных экранах
        """.trimIndent()
        val v120Body = "Обновлён дисплей калькулятора. Курсор синхронизирован с вводом и удалением. Превью плавно переходит в результат."
        val v110Body = "Kotlin 2.5.0 / Gradle 9.9.4, Russian UI, system font, VS Code smooth caret."

        return listOf(
            ReleaseInfo(
                tagName = "v1.4.0",
                version = "1.4.0",
                name = "Calc v1.4.0",
                publishedAt = "2026-12-20T12:00:00Z",
                htmlUrl = "https://github.com/supeston/Calc/releases/tag/v1.4.0",
                body = v140Body,
                parsedNotes = ReleaseNotesParser.parse(v140Body),
                apkAsset = sampleAsset("1.4.0")
            ),
            ReleaseInfo(
                tagName = "v1.3.0",
                version = "1.3.0",
                name = "Calc v1.3.0",
                publishedAt = "2026-12-19T15:00:00Z",
                htmlUrl = "https://github.com/supeston/Calc/releases/tag/v1.3.0",
                body = v130Body,
                parsedNotes = ReleaseNotesParser.parse(v130Body),
                apkAsset = sampleAsset("1.3.0", 1_512_000L)
            ),
            ReleaseInfo(
                tagName = "v1.2.0",
                version = "1.2.0",
                name = "Calc v1.2.0",
                publishedAt = "2026-12-19T14:13:25Z",
                htmlUrl = "https://github.com/supeston/Calc/releases/tag/v1.2.0",
                body = v120Body,
                parsedNotes = ReleaseNotesParser.parse(v120Body),
                apkAsset = sampleAsset("1.2.0", 1_463_979L)
            ),
            ReleaseInfo(
                tagName = "v1.1.0",
                version = "1.1.0",
                name = "Calc v1.1.0",
                publishedAt = "2026-12-19T13:34:50Z",
                htmlUrl = "https://github.com/supeston/Calc/releases/tag/v1.1.0",
                body = v110Body,
                parsedNotes = ReleaseNotesParser.parse(v110Body),
                apkAsset = sampleAsset("1.1.0", 1_463_979L)
            )
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "ru-rRU-w360dp-h780dp-420dpi")
    fun captureSettings360Top() {
        composeRule.setContent {
            CalcTheme {
                SettingsScreen(
                    settings = CalcSettings(),
                    updateState = UpdateState.Idle,
                    haptics = HapticEngine(LocalContext.current),
                    onBack = {}, onOpenAbout = {},
                    onHapticScopeChange = {}, onHapticChannelChange = {},
                    onHapticStrengthChange = {}, onBypassTouchChange = {},
                    onDecimalSeparatorChange = {}, onRoundingChange = {},
                    onGroupingChange = {}, onSwipeToDeleteChange = {}, onSaveHistoryChange = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Настройки").assertCountEquals(1)
        composeRule.onAllNodesWithText("Работает на OriginOS при выключенной вибрации касаний").assertCountEquals(0)
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/10_settings_360_top.png")
    }

    @Test
    @Config(sdk = [36], qualifiers = "ru-rRU-w360dp-h780dp-420dpi")
    fun captureSettings360BottomWithUpdateBadge() {
        val newest = sampleReleases().first()
        composeRule.setContent {
            CalcTheme {
                SettingsScreen(
                    settings = CalcSettings(),
                    updateState = UpdateState.Available(newest, newest.apkAsset!!),
                    haptics = HapticEngine(LocalContext.current),
                    onBack = {}, onOpenAbout = {},
                    onHapticScopeChange = {}, onHapticChannelChange = {},
                    onHapticStrengthChange = {}, onBypassTouchChange = {},
                    onDecimalSeparatorChange = {}, onRoundingChange = {},
                    onGroupingChange = {}, onSwipeToDeleteChange = {}, onSaveHistoryChange = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToIndex(3)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/10b_settings_360_bottom.png")
    }

    @Test
    fun captureSettingsHapticsOffCollapsed() {
        composeRule.setContent {
            CalcTheme {
                SettingsScreen(
                    settings = CalcSettings(hapticScope = HapticScope.OFF),
                    updateState = UpdateState.Idle,
                    haptics = HapticEngine(LocalContext.current),
                    onBack = {}, onOpenAbout = {},
                    onHapticScopeChange = {}, onHapticChannelChange = {},
                    onHapticStrengthChange = {}, onBypassTouchChange = {},
                    onDecimalSeparatorChange = {}, onRoundingChange = {},
                    onGroupingChange = {}, onSwipeToDeleteChange = {}, onSaveHistoryChange = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Сила отклика").assertCountEquals(0)
        composeRule.onAllNodesWithText("Канал вибрации").assertCountEquals(0)
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/11_settings_haptics_off.png")
    }

    @Test
    fun captureSettingsBypassOffCollapsed() {
        composeRule.setContent {
            CalcTheme {
                SettingsScreen(
                    settings = CalcSettings(hapticScope = HapticScope.ALL, bypassTouchSetting = false),
                    updateState = UpdateState.Idle,
                    haptics = HapticEngine(LocalContext.current),
                    onBack = {}, onOpenAbout = {},
                    onHapticScopeChange = {}, onHapticChannelChange = {},
                    onHapticStrengthChange = {}, onBypassTouchChange = {},
                    onDecimalSeparatorChange = {}, onRoundingChange = {},
                    onGroupingChange = {}, onSwipeToDeleteChange = {}, onSaveHistoryChange = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Сила отклика")
        composeRule.onAllNodesWithText("Канал вибрации").assertCountEquals(0)
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/11b_settings_bypass_off.png")
    }

    @Test
    fun captureAboutHeroIdle412() {
        val releases = sampleReleases().drop(1)
        composeRule.setContent {
            CalcTheme {
                AboutScreen(
                    settings = CalcSettings(),
                    updateState = UpdateState.Idle,
                    releasesState = ReleaseFeedState.Loaded(releases),
                    haptics = HapticEngine(LocalContext.current),
                    onBack = {}, onCheckUpdates = {}, onDownloadUpdate = {},
                    onCancelDownload = {}, onOpenInstallPermission = {},
                    onInstallReady = {}, onRetryUpdate = {}, onRetryReleases = {},
                    currentVersion = "1.3.0"
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("О приложении").assertCountEquals(1)
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/12_about_hero_412.png")
    }

    @Test
    @Config(sdk = [36], qualifiers = "ru-rRU-w360dp-h780dp-420dpi")
    fun captureAboutUpdateAvailable360() {
        val releases = sampleReleases()
        val newest = releases.first()
        composeRule.setContent {
            CalcTheme {
                AboutScreen(
                    settings = CalcSettings(),
                    updateState = UpdateState.Available(newest, newest.apkAsset!!),
                    releasesState = ReleaseFeedState.Loaded(releases),
                    haptics = HapticEngine(LocalContext.current),
                    onBack = {}, onCheckUpdates = {}, onDownloadUpdate = {},
                    onCancelDownload = {}, onOpenInstallPermission = {},
                    onInstallReady = {}, onRetryUpdate = {}, onRetryReleases = {},
                    currentVersion = "1.3.0"
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/12b_about_available_360.png")
    }

    @Test
    fun captureAboutDownloading412() {
        val releases = sampleReleases()
        val newest = releases.first()
        val total = newest.apkAsset!!.sizeBytes
        val done = (total * 0.58).toLong()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CalcTheme {
                AboutScreen(
                    settings = CalcSettings(),
                    updateState = UpdateState.Downloading(
                        release = newest,
                        apkAsset = newest.apkAsset,
                        bytesDownloaded = done,
                        totalBytes = total,
                        progress = 0.58f
                    ),
                    releasesState = ReleaseFeedState.Loaded(releases),
                    haptics = HapticEngine(LocalContext.current),
                    onBack = {}, onCheckUpdates = {}, onDownloadUpdate = {},
                    onCancelDownload = {}, onOpenInstallPermission = {},
                    onInstallReady = {}, onRetryUpdate = {}, onRetryReleases = {},
                    currentVersion = "1.3.0"
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/13_about_downloading_412.png")
    }

    @Test
    @Config(sdk = [36], qualifiers = "ru-rRU-w360dp-h780dp-420dpi")
    fun captureAboutFeedScrolled360() {
        val releases = sampleReleases()
        composeRule.setContent {
            val listState = rememberLazyListState()
            LaunchedEffect(Unit) {
                listState.scrollToItem(1, 0)
            }
            CalcTheme {
                AboutScreen(
                    settings = CalcSettings(),
                    updateState = UpdateState.Available(releases.first(), releases.first().apkAsset!!),
                    releasesState = ReleaseFeedState.Loaded(releases),
                    haptics = HapticEngine(LocalContext.current),
                    onBack = {}, onCheckUpdates = {}, onDownloadUpdate = {},
                    onCancelDownload = {}, onOpenInstallPermission = {},
                    onInstallReady = {}, onRetryUpdate = {}, onRetryReleases = {},
                    currentVersion = "1.3.0",
                    listState = listState
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("О приложении").assertCountEquals(1)
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/14_about_feed_360.png")
    }

    @Test
    fun captureAboutPermissionAndError412() {
        val releases = sampleReleases()
        val newest = releases.first()
        composeRule.setContent {
            CalcTheme {
                AboutScreen(
                    settings = CalcSettings(),
                    updateState = UpdateState.PermissionRequired(newest, newest.apkAsset!!, "/tmp/fake.apk"),
                    releasesState = ReleaseFeedState.Loaded(releases),
                    haptics = HapticEngine(LocalContext.current),
                    onBack = {}, onCheckUpdates = {}, onDownloadUpdate = {},
                    onCancelDownload = {}, onOpenInstallPermission = {},
                    onInstallReady = {}, onRetryUpdate = {}, onRetryReleases = {},
                    currentVersion = "1.3.0"
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/15_about_permission_412.png")
    }

    @Test
    fun captureAboutError412() {
        val releases = sampleReleases()
        composeRule.setContent {
            CalcTheme {
                AboutScreen(
                    settings = CalcSettings(),
                    updateState = UpdateState.Error(UpdateErrorReason.NETWORK_ERROR),
                    releasesState = ReleaseFeedState.Loaded(releases),
                    haptics = HapticEngine(LocalContext.current),
                    onBack = {}, onCheckUpdates = {}, onDownloadUpdate = {},
                    onCancelDownload = {}, onOpenInstallPermission = {},
                    onInstallReady = {}, onRetryUpdate = {}, onRetryReleases = {},
                    currentVersion = "1.3.0"
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/15b_about_error_412.png")
    }

    @Test
    fun captureAboutFeedBottomLegacy412() {
        val releases = sampleReleases()
        composeRule.setContent {
            val listState = rememberLazyListState()
            LaunchedEffect(Unit) {
                listState.scrollToItem(2, 0)
            }
            CalcTheme {
                AboutScreen(
                    settings = CalcSettings(),
                    updateState = UpdateState.UpToDate("1.3.0"),
                    releasesState = ReleaseFeedState.Loaded(releases),
                    haptics = HapticEngine(LocalContext.current),
                    onBack = {}, onCheckUpdates = {}, onDownloadUpdate = {},
                    onCancelDownload = {}, onOpenInstallPermission = {},
                    onInstallReady = {}, onRetryUpdate = {}, onRetryReleases = {},
                    currentVersion = "1.3.0",
                    listState = listState
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/14b_about_bottom_legacy_412.png")
    }
}
