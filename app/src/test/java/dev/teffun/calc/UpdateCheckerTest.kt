package dev.teffun.calc

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.teffun.calc.update.APK_MIME_TYPE
import dev.teffun.calc.update.ReleaseSectionKind
import dev.teffun.calc.update.UpdateChecker
import dev.teffun.calc.update.UpdateErrorReason
import dev.teffun.calc.update.UpdateState
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class UpdateCheckerTest {

    @Test
    fun comparesSemanticVersionsProperly() {
        assertTrue(UpdateChecker.compareVersions("1.0.1", "1.0.0") > 0)
        assertTrue(UpdateChecker.compareVersions("v2.0", "1.9.9") > 0)
        assertTrue(UpdateChecker.compareVersions("1.10.0", "1.2.9") > 0)
        assertEquals(0, UpdateChecker.compareVersions("v1.3.0", "1.3.0"))
        assertTrue(UpdateChecker.compareVersions("1.2.0", "1.3.0") < 0)
    }

    @Test
    fun parsesMultipleReleasesFiltersDraftsAndSortsNewestFirst() {
        val json = """
            [
              {
                "tag_name": "v1.0.0",
                "name": "Calc v1.0.0",
                "published_at": "2026-12-19T13:07:01Z",
                "html_url": "https://github.com/supeston/Calc/releases/tag/v1.0.0",
                "body": "Initial release.",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "Calc-1.0.0.apk",
                    "browser_download_url": "https://github.com/supeston/Calc/releases/download/v1.0.0/Calc-1.0.0.apk",
                    "content_type": "$APK_MIME_TYPE",
                    "size": 3274563
                  }
                ]
              },
              {
                "tag_name": "v1.4.0",
                "name": "Draft",
                "draft": true,
                "assets": []
              },
              {
                "tag_name": "v1.3.0",
                "name": "Calc v1.3.0",
                "published_at": "2026-12-19T15:00:00Z",
                "html_url": "https://github.com/supeston/Calc/releases/tag/v1.3.0",
                "body": "### Добавлено\n- Новый экран\n\n### Исправлено\n- Мелкий баг",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "notes.txt",
                    "browser_download_url": "https://github.com/supeston/Calc/releases/download/v1.3.0/notes.txt",
                    "content_type": "text/plain",
                    "size": 120
                  },
                  {
                    "name": "Calc-1.3.0.apk",
                    "browser_download_url": "https://github.com/supeston/Calc/releases/download/v1.3.0/Calc-1.3.0.apk",
                    "content_type": "$APK_MIME_TYPE",
                    "size": 1520435
                  }
                ]
              }
            ]
        """.trimIndent()

        val releases = UpdateChecker.parseReleasesJson(json)
        assertEquals(2, releases.size)
        assertEquals("1.3.0", releases[0].version)
        assertEquals("1.0.0", releases[1].version)
        assertEquals(ReleaseSectionKind.ADDED, releases[0].parsedNotes.sections[0].kind)
        assertEquals(1520435L, releases[0].apkAsset?.sizeBytes)

        val updateState = UpdateChecker.evaluateLatestUpdate(releases, "1.2.0")
        assertTrue(updateState is UpdateState.Available)
        val avail = updateState as UpdateState.Available
        assertEquals("1.3.0", avail.release.version)
        assertEquals("Calc-1.3.0.apk", avail.apkAsset.name)
    }

    @Test
    fun reportsUpToDateAndIgnoresPrereleaseForUpdateCheck() {
        val json = """
            [
              {
                "tag_name": "v1.4.0-beta.1",
                "prerelease": true,
                "body": "### Добавлено\n- Бета",
                "assets": [
                  {
                    "name": "Calc-1.4.0-beta.1.apk",
                    "browser_download_url": "https://github.com/supeston/Calc/releases/download/v1.4.0-beta.1/Calc-1.4.0-beta.1.apk",
                    "size": 1000
                  }
                ]
              },
              {
                "tag_name": "v1.3.0",
                "prerelease": false,
                "body": "### Изменено\n- Стабильный релиз",
                "assets": []
              }
            ]
        """.trimIndent()

        val releases = UpdateChecker.parseReleasesJson(json)
        val result = UpdateChecker.evaluateLatestUpdate(releases, "1.3.0")
        assertTrue(result is UpdateState.UpToDate)
        assertEquals("1.3.0", (result as UpdateState.UpToDate).version)
    }

    @Test
    fun reportsMissingApkAssetInsteadOfBrowserUrl() {
        val json = """
            [
              {
                "tag_name": "v1.5.0",
                "html_url": "https://github.com/supeston/Calc/releases/tag/v1.5.0",
                "body": "### Добавлено\n- Без APK",
                "assets": [
                  {
                    "name": "source.zip",
                    "browser_download_url": "https://github.com/supeston/Calc/releases/download/v1.5.0/source.zip",
                    "content_type": "application/zip",
                    "size": 4000
                  }
                ]
              }
            ]
        """.trimIndent()

        val releases = UpdateChecker.parseReleasesJson(json)
        val result = UpdateChecker.evaluateLatestUpdate(releases, "1.3.0")
        assertTrue(result is UpdateState.Error)
        assertEquals(UpdateErrorReason.NO_APK_ASSET, (result as UpdateState.Error).reason)
    }

    @Test
    fun selectsPreferredCalcApkOverGenericApkAndRejectsInsecureUrls() {
        val assets = JSONArray(
            """
            [
              {
                "name": "insecure.apk",
                "browser_download_url": "http://example.com/insecure.apk",
                "content_type": "$APK_MIME_TYPE",
                "size": 100
              },
              {
                "name": "other-build.apk",
                "browser_download_url": "https://github.com/supeston/Calc/releases/download/v1.3.0/other-build.apk",
                "content_type": "application/octet-stream",
                "size": 200
              },
              {
                "name": "Calc-1.3.0.apk",
                "browser_download_url": "https://github.com/supeston/Calc/releases/download/v1.3.0/Calc-1.3.0.apk",
                "content_type": "$APK_MIME_TYPE",
                "size": 300
              }
            ]
            """.trimIndent()
        )
        val selected = UpdateChecker.selectApkAsset(assets)
        assertNotNull(selected)
        assertEquals("Calc-1.3.0.apk", selected?.name)
        assertEquals(300L, selected?.sizeBytes)

        val insecureOnly = JSONArray(
            """[{"name":"Calc-1.3.0.apk","browser_download_url":"http://example.com/a.apk","size":10}]"""
        )
        assertNull(UpdateChecker.selectApkAsset(insecureOnly))
    }

    @Test
    fun calculatesProgressAndFormatsSizesInRussian() {
        assertEquals(-1f, UpdateChecker.downloadProgress(100L, 0L), 0.001f)
        assertEquals(0f, UpdateChecker.downloadProgress(-5L, 100L), 0.001f)
        assertEquals(0.5f, UpdateChecker.downloadProgress(50L, 100L), 0.001f)
        assertEquals(1f, UpdateChecker.downloadProgress(150L, 100L), 0.001f)

        assertEquals("1,5 МБ", UpdateChecker.formatSizeRu(1_572_864L))
        assertEquals("0,5 МБ", UpdateChecker.formatSizeRu(524_288L))
        assertEquals("64 КБ", UpdateChecker.formatSizeRu(65_536L))
        assertEquals("", UpdateChecker.formatSizeRu(0L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun throwsOnMalformedReleasesJson() {
        UpdateChecker.parseReleasesJson("{not-an-array")
    }
}
