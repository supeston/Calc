package dev.teffun.calc.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

const val GITHUB_OWNER = "supeston"
const val GITHUB_REPO = "Calc"
const val GITHUB_REPO_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
const val GITHUB_LATEST_RELEASE_API = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

enum class UpdateErrorReason {
    NO_RELEASES,
    HTTP_ERROR,
    INVALID_METADATA,
    PARSE_ERROR,
    NETWORK_ERROR
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val version: String) : UpdateState
    data class Available(
        val version: String,
        val downloadUrl: String,
        val releaseUrl: String,
        val notes: String
    ) : UpdateState
    data class Error(
        val reason: UpdateErrorReason,
        val httpCode: Int? = null
    ) : UpdateState
}

object UpdateChecker {
    suspend fun checkLatest(currentVersion: String): UpdateState = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(GITHUB_LATEST_RELEASE_API)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Calc/$currentVersion")
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateState.Error(UpdateErrorReason.NO_RELEASES)
            }
            if (code !in 200..299) {
                return@withContext UpdateState.Error(UpdateErrorReason.HTTP_ERROR, httpCode = code)
            }

            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseReleaseJson(body, currentVersion)
        } catch (_: Exception) {
            UpdateState.Error(UpdateErrorReason.NETWORK_ERROR)
        } finally {
            connection?.disconnect()
        }
    }

    internal fun parseReleaseJson(jsonBody: String, currentVersion: String): UpdateState {
        return try {
            val root = JSONObject(jsonBody)
            val tag = root.optString("tag_name").trim()
            if (tag.isEmpty()) {
                return UpdateState.Error(UpdateErrorReason.INVALID_METADATA)
            }
            val htmlUrl = root.optString("html_url").ifBlank { "$GITHUB_REPO_URL/releases/latest" }
            val notes = root.optString("body").trim()
            var apkUrl: String? = null
            val assets = root.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                        break
                    }
                }
            }
            val normalizedLatest = tag.removePrefix("v").removePrefix("V")
            if (compareVersions(normalizedLatest, currentVersion) > 0) {
                UpdateState.Available(
                    version = normalizedLatest,
                    downloadUrl = apkUrl ?: htmlUrl,
                    releaseUrl = htmlUrl,
                    notes = notes
                )
            } else {
                UpdateState.UpToDate(currentVersion.removePrefix("v").removePrefix("V"))
            }
        } catch (_: Exception) {
            UpdateState.Error(UpdateErrorReason.PARSE_ERROR)
        }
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

    private fun parseVersionParts(raw: String): List<Int> {
        val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        if (clean.isEmpty()) return listOf(0)
        return clean.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    }
}
