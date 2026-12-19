package dev.teffun.calc.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed interface DownloadOutcome {
    data class Success(val file: File) : DownloadOutcome
    data object Cancelled : DownloadOutcome
    data class Error(
        val reason: UpdateErrorReason,
        val httpCode: Int? = null,
        val detail: String? = null
    ) : DownloadOutcome
}

sealed interface InstallOutcome {
    data object Started : InstallOutcome
    data object PermissionRequired : InstallOutcome
    data class Error(
        val reason: UpdateErrorReason,
        val detail: String? = null
    ) : InstallOutcome
}

object ApkInstaller {
    private const val UPDATES_DIR = "updates"
    private const val BUFFER_SIZE = 32 * 1024
    private const val MAX_REDIRECTS = 5
    private const val MIN_PROGRESS_INTERVAL_MS = 75L

    fun updatesCacheDir(context: Context): File =
        File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }

    fun cleanupStaleApks(dir: File, keepFileName: String? = null) {
        val children = dir.listFiles() ?: return
        for (file in children) {
            if (!file.isFile) continue
            val isUpdateArtifact = file.name.endsWith(".apk", ignoreCase = true) ||
                file.name.endsWith(".part", ignoreCase = true)
            if (isUpdateArtifact && file.name != keepFileName) {
                file.delete()
            }
        }
    }

    fun findValidCachedApk(context: Context, asset: ReleaseAsset): File? {
        val dir = updatesCacheDir(context)
        val safeName = sanitizeFileName(asset.name)
        val file = File(dir, safeName)
        if (!file.isFile || file.length() <= 0L) return null
        if (asset.sizeBytes > 0L && file.length() != asset.sizeBytes) return null
        return if (validateApkArchive(context, file) == null) file else null
    }

    fun canRequestPackageInstalls(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun createUnknownSourcesIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${context.packageName}".toUri()
        )

    suspend fun downloadApk(
        context: Context,
        asset: ReleaseAsset,
        userAgent: String,
        onProgress: (bytesDownloaded: Long, totalBytes: Long, progress: Float) -> Unit
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        val dir = updatesCacheDir(context)
        val safeName = sanitizeFileName(asset.name)
        cleanupStaleApks(dir, keepFileName = safeName)

        val targetFile = File(dir, safeName)
        val partFile = File(dir, "$safeName.part")
        partFile.delete()

        if (asset.sizeBytes > 0L && dir.usableSpace in 1L..(asset.sizeBytes + 4L * 1024L * 1024L)) {
            return@withContext DownloadOutcome.Error(UpdateErrorReason.INSUFFICIENT_STORAGE)
        }

        var connection: HttpURLConnection? = null
        try {
            connection = openFollowingRedirects(asset.downloadUrl, userAgent)
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext DownloadOutcome.Error(UpdateErrorReason.HTTP_ERROR, httpCode = code)
            }

            val headerLength = connection.contentLengthLong
            val expectedTotal = when {
                headerLength > 0L -> headerLength
                asset.sizeBytes > 0L -> asset.sizeBytes
                else -> -1L
            }
            if (expectedTotal > 0L && dir.usableSpace in 1L..(expectedTotal + 4L * 1024L * 1024L)) {
                return@withContext DownloadOutcome.Error(UpdateErrorReason.INSUFFICIENT_STORAGE)
            }

            var downloaded = 0L
            var lastEmitTime = 0L
            var lastEmitPercent = -1

            onProgress(0L, expectedTotal, UpdateChecker.downloadProgress(0L, expectedTotal))

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        val progress = UpdateChecker.downloadProgress(downloaded, expectedTotal)
                        val pct = if (progress >= 0f) (progress * 100f).toInt() else -1
                        if (now - lastEmitTime >= MIN_PROGRESS_INTERVAL_MS || (pct >= 0 && pct != lastEmitPercent)) {
                            lastEmitTime = now
                            lastEmitPercent = pct
                            onProgress(downloaded, expectedTotal, progress)
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded <= 0L || (headerLength > 0L && downloaded != headerLength)) {
                partFile.delete()
                return@withContext DownloadOutcome.Error(UpdateErrorReason.DOWNLOAD_FAILED)
            }

            targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }

            val validationError = validateApkArchive(context, targetFile)
            if (validationError != null) {
                targetFile.delete()
                return@withContext DownloadOutcome.Error(validationError)
            }

            onProgress(downloaded, if (expectedTotal > 0L) expectedTotal else downloaded, 1f)
            DownloadOutcome.Success(targetFile)
        } catch (_: CancellationException) {
            partFile.delete()
            DownloadOutcome.Cancelled
        } catch (e: IOException) {
            partFile.delete()
            val reason = if (isStorageFull(e)) {
                UpdateErrorReason.INSUFFICIENT_STORAGE
            } else {
                UpdateErrorReason.NETWORK_ERROR
            }
            DownloadOutcome.Error(reason, detail = e.message)
        } catch (e: Exception) {
            partFile.delete()
            DownloadOutcome.Error(UpdateErrorReason.DOWNLOAD_FAILED, detail = e.message)
        } finally {
            connection?.disconnect()
        }
    }

    fun validateApkArchive(context: Context, apkFile: File): UpdateErrorReason? {
        if (!apkFile.isFile || apkFile.length() <= 0L) return UpdateErrorReason.PACKAGE_INVALID
        val pm = context.packageManager
        val archiveInfo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
        } catch (_: Exception) {
            return UpdateErrorReason.PACKAGE_INVALID
        } ?: return UpdateErrorReason.PACKAGE_INVALID

        if (archiveInfo.packageName != context.packageName) {
            return UpdateErrorReason.PACKAGE_INVALID
        }
        val appInfo = archiveInfo.applicationInfo
        if (appInfo != null && appInfo.minSdkVersion > Build.VERSION.SDK_INT) {
            return UpdateErrorReason.PACKAGE_INVALID
        }
        return null
    }

    suspend fun installApk(context: Context, apkFile: File): InstallOutcome = withContext(Dispatchers.IO) {
        if (!canRequestPackageInstalls(context)) {
            return@withContext InstallOutcome.PermissionRequired
        }
        val validationError = validateApkArchive(context, apkFile)
        if (validationError != null) {
            return@withContext InstallOutcome.Error(validationError)
        }

        val sessionOutcome = tryInstallViaPackageInstaller(context, apkFile)
        if (sessionOutcome is InstallOutcome.Started) {
            return@withContext sessionOutcome
        }
        // Only fall back to FileProvider if PackageInstaller threw unexpectedly on a specific ROM
        if (sessionOutcome is InstallOutcome.Error && sessionOutcome.reason == UpdateErrorReason.INSTALL_FAILED) {
            return@withContext tryInstallViaFileProvider(context, apkFile)
        }
        sessionOutcome
    }

    private fun tryInstallViaPackageInstaller(context: Context, apkFile: File): InstallOutcome {
        val installer = context.packageManager.packageInstaller
        var session: PackageInstaller.Session? = null
        var sessionId = -1
        return try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
                }
            }
            sessionId = installer.createSession(params)
            session = installer.openSession(sessionId)

            FileInputStream(apkFile).use { input ->
                session.openWrite("calc-update", 0L, apkFile.length()).use { output ->
                    input.copyTo(output, BUFFER_SIZE)
                    session.fsync(output)
                }
            }

            val callbackIntent = Intent(context, InstallResultReceiver::class.java).apply {
                action = InstallResultReceiver.ACTION_INSTALL_RESULT
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags)
            session.commit(pendingIntent.intentSender)
            session.close()
            session = null
            InstallOutcome.Started
        } catch (e: IOException) {
            abandonQuietly(installer, session, sessionId)
            val reason = if (isStorageFull(e)) UpdateErrorReason.INSUFFICIENT_STORAGE else UpdateErrorReason.INSTALL_FAILED
            InstallOutcome.Error(reason, e.message)
        } catch (e: Exception) {
            abandonQuietly(installer, session, sessionId)
            InstallOutcome.Error(UpdateErrorReason.INSTALL_FAILED, e.message)
        }
    }

    private fun abandonQuietly(
        installer: PackageInstaller,
        session: PackageInstaller.Session?,
        sessionId: Int
    ) {
        try {
            session?.abandon()
        } catch (_: Exception) {
        }
        if (sessionId >= 0) {
            try {
                installer.abandonSession(sessionId)
            } catch (_: Exception) {
            }
        }
    }

    private fun tryInstallViaFileProvider(context: Context, apkFile: File): InstallOutcome {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            InstallOutcome.Started
        } catch (e: Exception) {
            InstallOutcome.Error(UpdateErrorReason.INSTALL_FAILED, e.message)
        }
    }

    private fun openFollowingRedirects(startUrl: String, userAgent: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS + 1) {
            if (!currentUrl.startsWith("https://", ignoreCase = true)) {
                throw IOException("Unsupported URL scheme")
            }
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 20000
                setRequestProperty("Accept", "application/octet-stream, $APK_MIME_TYPE")
                setRequestProperty("User-Agent", userAgent)
            }
            val code = connection.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) throw IOException("Missing redirect location")
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return connection
            }
        }
        throw IOException("Too many redirects")
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            .trim('_')
        return when {
            cleaned.isEmpty() -> "Calc-update.apk"
            cleaned.endsWith(".apk", ignoreCase = true) -> cleaned
            else -> "$cleaned.apk"
        }
    }

    private fun isStorageFull(error: IOException): Boolean {
        val msg = error.message?.lowercase().orEmpty()
        return msg.contains("enospc") || msg.contains("no space") || msg.contains("space left")
    }
}
