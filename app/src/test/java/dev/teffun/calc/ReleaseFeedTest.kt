package dev.teffun.calc

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.teffun.calc.data.CalcSettings
import dev.teffun.calc.haptics.HapticEngine
import dev.teffun.calc.ui.screens.AboutScreen
import dev.teffun.calc.ui.theme.CalcTheme
import dev.teffun.calc.update.ReleaseFeedState
import dev.teffun.calc.update.ReleaseNotesParser
import dev.teffun.calc.update.ReleasesFetchResult
import dev.teffun.calc.update.UpdateChecker
import dev.teffun.calc.update.UpdateErrorReason
import dev.teffun.calc.update.UpdateState
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "ru-rRU-w360dp-h780dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReleaseFeedTest {
    @get:Rule val rule = createComposeRule()
    private fun page(first: Int, count: Int, page: Int, more: Boolean): ReleasesFetchResult.Success {
        val data = JSONArray()
        repeat(count) { index ->
            val body = if (index == 0 && page == 1) File("../RELEASES.md").readText(Charsets.UTF_8)
                .substringAfter("## Calc v1.4.0").trim() else "Изменения в истории вычислений."
            data.put(JSONObject().put("tag_name", "v1.${(first - index).coerceAtLeast(0)}.${(index - first).coerceAtLeast(0)}").put("body", body))
        }
        return UpdateChecker.parsePage(data.toString(), page,
            if (more) "<https://api.github.com/next>; rel=\"next\"" else null) as ReleasesFetchResult.Success
    }

    @Test fun thresholdCountsWordsAcrossSectionsAndIgnoresHiddenUrls() {
        val body = "### Добавлено\n- " + "слово ".repeat(50) +
            "\n### Изменено\n- " + "**текст** ".repeat(49) + "[ссылка](https://example.org/page)"
        assertNull(ReleaseNotesParser.parse(body).preview)
        val preview = ReleaseNotesParser.parse("$body ещё").preview!!
        assertTrue(preview.endsWith("…"))
        assertTrue(preview.length < body.length)
        assertNull(ReleaseNotesParser.parse("word ".repeat(100)).preview)
        assertNotNull(ReleaseNotesParser.parse("word ".repeat(101)).preview)
    }

    @Test fun pageBoundariesDuplicatesRetryAndEnd() {
        assertTrue(UpdateChecker.pageUrl(1).endsWith("?per_page=10&page=1"))
        assertTrue(UpdateChecker.pageUrl(2).endsWith("?per_page=10&page=2"))
        val first = page(25, 10, 1, true)
        val feed = ReleaseFeedState.Loaded(first.releases, first.nextPage)
        assertEquals(10, feed.releases.size)
        assertEquals(2, feed.nextPage)
        val failed = feed.append(ReleasesFetchResult.Failure(UpdateErrorReason.HTTP_ERROR, 503))
        assertEquals(503, failed.appendError?.httpCode)
        assertEquals(feed.releases, failed.releases)
        assertEquals(2, failed.nextPage)
        val second = failed.append(page(16, 10, 2, true))
        assertEquals(19, second.releases.size)
        assertEquals(3, second.nextPage)
        assertNull(second.appendError)
        val end = second.append(page(6, 6, 3, false))
        assertEquals(25, end.releases.size)
        assertNull(end.nextPage)
        assertNull(page(10, 10, 1, false).nextPage)
    }

    @Test fun longNotesExpandAndOnlyScrollingRequestsTheNextPage() {
        val first = page(4, 10, 1, true)
        var feed by mutableStateOf(ReleaseFeedState.Loaded(first.releases, first.nextPage))
        var calls = 0
        rule.setContent {
            CalcTheme {
                AboutScreen(CalcSettings(), UpdateState.Idle, feed, HapticEngine(LocalContext.current),
                    {}, {}, {}, {}, {}, {}, {}, {}, onLoadMore = {
                        calls++
                        feed = feed.append(page(-6, 4, 2, false))
                    })
            }
        }
        val list = rule.onNodeWithTag("releaseList")
        rule.waitForIdle()
        assertEquals(0, calls)
        list.performScrollToIndex(1)
        rule.onNodeWithText("Читать полностью").assertIsDisplayed()
        rule.onRoot().captureRoboImage("build/display-frames/new/notes-collapsed.png")
        rule.onNodeWithTag("toggle_v1.4.0").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/display-frames/new/notes-open.png")
        rule.onNodeWithText("Свернуть").performScrollTo().performClick()
        rule.onNodeWithText("Читать полностью").assertIsDisplayed()
        assertEquals(0, calls)
        list.performScrollToIndex(11)
        rule.waitForIdle()
        assertEquals(1, calls)
        assertEquals(14, feed.releases.size)
        list.performScrollToIndex(15)
        rule.waitForIdle()
        assertEquals(1, calls)
    }
}
