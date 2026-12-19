package dev.teffun.calc

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.teffun.calc.update.UpdateChecker
import dev.teffun.calc.update.UpdateState
import org.junit.Assert.assertEquals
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
        assertEquals(0, UpdateChecker.compareVersions("v1.0.0", "1.0.0"))
        assertTrue(UpdateChecker.compareVersions("1.0.0", "1.2.0") < 0)
    }

    @Test
    fun parsesReleaseAssetApkUrl() {
        val json = """
            {
              "tag_name": "v1.1.0",
              "html_url": "https://github.com/supeston/Calc/releases/tag/v1.1.0",
              "body": "Bug fixes",
              "assets": [
                {
                  "name": "Calc-1.1.0.apk",
                  "browser_download_url": "https://github.com/supeston/Calc/releases/download/v1.1.0/Calc-1.1.0.apk"
                }
              ]
            }
        """.trimIndent()

        val result = UpdateChecker.parseReleaseJson(json, "1.0.0")
        assertTrue(result is UpdateState.Available)
        val avail = result as UpdateState.Available
        assertEquals("1.1.0", avail.version)
        assertEquals("https://github.com/supeston/Calc/releases/download/v1.1.0/Calc-1.1.0.apk", avail.downloadUrl)
    }

    @Test
    fun reportsUpToDateWhenSameOrOlder() {
        val json = """
            {
              "tag_name": "v1.0.0",
              "html_url": "https://github.com/supeston/Calc/releases/tag/v1.0.0",
              "body": "",
              "assets": []
            }
        """.trimIndent()

        val result = UpdateChecker.parseReleaseJson(json, "1.0.0")
        assertTrue(result is UpdateState.UpToDate)
    }
}
