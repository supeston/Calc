package dev.teffun.calc.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

const val GITHUB_OWNER = "supeston"
const val GITHUB_REPO = "Calc"
const val GITHUB_REPO_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
const val GITHUB_RELEASES_API = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=20"
const val APK_MIME_TYPE = "application/vnd.android.package-archive"

enum class UpdateErrorReason {
    NO_RELEASES,
    HTTP_ERROR,
    INVALID_METADATA,
    NO_APK_ASSET,
    PARSE_ERROR,
    NETWORK_ERROR,
    DOWNLOAD_FAILED,
    INSUFFICIENT_STORAGE,
    PACKAGE_CONFLICT,
    PACKAGE_INVALID,
    INSTALL_ABORTED,
    INSTALL_FAILED
}

data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

data class ReleaseInfo(
    val tagName: String,
    val version: String,
    val name: String,
    val publishedAt: String,
    val htmlUrl: String,
    val body: String,
    val parsedNotes: ParsedReleaseNotes,
    val apkAsset: ReleaseAsset?,
    val isPrerelease: Boolean = false
)

sealed interface ReleaseFeedState {
    data object Idle : ReleaseFeedState
    data object Loading : ReleaseFeedState
    data class Loaded(val releases: List<ReleaseInfo>) : ReleaseFeedState
    data class Error(
        val reason: UpdateErrorReason,
        val httpCode: Int? = null
    ) : ReleaseFeedState
}

sealed interface ReleasesFetchResult {
    data class Success(val releases: List<ReleaseInfo>) : ReleasesFetchResult
    data class Failure(
        val reason: UpdateErrorReason,
        val httpCode: Int? = null
    ) : ReleasesFetchResult
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val version: String) : UpdateState
    data class Available(
        val release: ReleaseInfo,
        val apkAsset: ReleaseAsset
    ) : UpdateState
    data class Downloading(
        val release: ReleaseInfo,
        val apkAsset: ReleaseAsset,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progress: Float
    ) : UpdateState
    data class PermissionRequired(
        val release: ReleaseInfo,
        val apkAsset: ReleaseAsset,
        val apkFilePath: String
    ) : UpdateState
    data class ReadyToInstall(
        val release: ReleaseInfo,
        val apkAsset: ReleaseAsset,
        val apkFilePath: String
    ) : UpdateState
    data class Installing(
        val release: ReleaseInfo,
        val apkAsset: ReleaseAsset
    ) : UpdateState
    data class Error(
        val reason: UpdateErrorReason,
        val httpCode: Int? = null,
        val detail: String? = null,
        val retryTarget: ReleaseInfo? = null
    ) : UpdateState
}

object UpdateChecker {
    private val PreferredApkRegex = Regex("""^Calc-.*\.apk$""", RegexOption.IGNORE_CASE)

    suspend fun fetchReleases(currentVersion: String): ReleasesFetchResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(GITHUB_RELEASES_API)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Calc/$currentVersion")
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext ReleasesFetchResult.Failure(UpdateErrorReason.NO_RELEASES)
            }
            if (code !in 200..299) {
                return@withContext ReleasesFetchResult.Failure(UpdateErrorReason.HTTP_ERROR, httpCode = code)
            }

            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val releases = parseReleasesJson(body)
            if (releases.isEmpty()) {
                ReleasesFetchResult.Failure(UpdateErrorReason.NO_RELEASES)
            } else {
                ReleasesFetchResult.Success(releases)
            }
        } catch (_: IllegalArgumentException) {
            ReleasesFetchResult.Failure(UpdateErrorReason.PARSE_ERROR)
        } catch (_: Exception) {
            ReleasesFetchResult.Failure(UpdateErrorReason.NETWORK_ERROR)
        } finally {
            connection?.disconnect()
        }
    }

    fun evaluateLatestUpdate(releases: List<ReleaseInfo>, currentVersion: String): UpdateState {
        val candidates = releases.filterNot { it.isPrerelease }
        if (candidates.isEmpty()) {
            return UpdateState.Error(UpdateErrorReason.NO_RELEASES)
        }
        val latest = candidates.maxWithOrNull { left, right ->
            compareVersions(left.version, right.version)
        } ?: return UpdateState.Error(UpdateErrorReason.NO_RELEASES)

        val normalizedCurrent = normalizeVersion(currentVersion)
        if (compareVersions(latest.version, normalizedCurrent) <= 0) {
            return UpdateState.UpToDate(normalizedCurrent)
        }
        val asset = latest.apkAsset
            ?: return UpdateState.Error(UpdateErrorReason.NO_APK_ASSET, retryTarget = latest)
        return UpdateState.Available(release = latest, apkAsset = asset)
    }

    fun parseReleasesJson(jsonBody: String): List<ReleaseInfo> {
        val array = try {
            JSONArray(jsonBody)
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid releases JSON", e)
        }
        val parsed = mutableListOf<ReleaseInfo>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            if (obj.optBoolean("draft", false)) continue
            val release = parseReleaseObject(obj) ?: continue
            parsed.add(release)
        }
        return parsed.sortedWith { left, right ->
            compareVersions(right.version, left.version)
        }
    }

    internal fun parseReleaseObject(root: JSONObject): ReleaseInfo? {
        val tag = root.optString("tag_name").trim()
        if (tag.isEmpty()) return null

        val version = normalizeVersion(tag)
        val name = root.optString("name").trim().ifBlank { "Calc v$version" }
        val publishedAt = root.optString("published_at").trim()
        val htmlUrl = root.optString("html_url").trim().ifBlank { "$GITHUB_REPO_URL/releases/tag/$tag" }
        val body = root.optString("body").trim()
        val isPrerelease = root.optBoolean("prerelease", false)
        val asset = selectApkAsset(root.optJSONArray("assets"))

        return ReleaseInfo(
            tagName = tag,
            version = version,
            name = name,
            publishedAt = publishedAt,
            htmlUrl = htmlUrl,
            body = body,
            parsedNotes = ReleaseNotesParser.parse(body),
            apkAsset = asset,
            isPrerelease = isPrerelease
        )
    }

    internal fun selectApkAsset(assets: JSONArray?): ReleaseAsset? {
        if (assets == null) return null
        var fallback: ReleaseAsset? = null
        for (i in 0 until assets.length()) {
            val obj = assets.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            val url = obj.optString("browser_download_url").trim()
            if (url.isEmpty() || !url.startsWith("https://", ignoreCase = true)) continue
            val contentType = obj.optString("content_type").trim()
            val sizeBytes = obj.optLong("size", -1L)

            val isPreferredName = PreferredApkRegex.matches(name)
            val isApk = name.endsWith(".apk", ignoreCase = true) ||
                contentType.equals(APK_MIME_TYPE, ignoreCase = true)

            if (isPreferredName) {
                return ReleaseAsset(name = name, downloadUrl = url, sizeBytes = sizeBytes)
            }
            if (isApk && fallback == null) {
                fallback = ReleaseAsset(name = name, downloadUrl = url, sizeBytes = sizeBytes)
            }
        }
        return fallback
    }

    internal fun compareVersions(left: String, right: String): Int {
        val a = parseVersionParts(left)
        val b = parseVersionParts(right)
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    fun downloadProgress(bytesDownloaded: Long, totalBytes: Long): Float {
        if (totalBytes <= 0L) return -1f
        return (bytesDownloaded.coerceAtLeast(0L).toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    }

    fun formatSizeRu(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 0.1) {
            String.format(java.util.Locale.ROOT, "%.1f МБ", mb).replace('.', ',')
        } else {
            val kb = (bytes / 1024.0).coerceAtLeast(1.0).toLong()
            "$kb КБ"
        }
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val clean = normalizeVersion(raw).substringBefore('-')
        if (clean.isEmpty()) return listOf(0)
        return clean.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    }
}
