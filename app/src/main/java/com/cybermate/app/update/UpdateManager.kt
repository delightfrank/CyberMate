package com.cybermate.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.cybermate.app.model.UpdateSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val changelog: String,
    val apkDownloadUrl: String,
    val htmlUrl: String
)

data class UpdateCheckResult(
    val hasUpdate: Boolean,
    val currentVersion: String,
    val latest: ReleaseInfo?
)

@Serializable
private data class ReleaseAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

@Serializable
private data class ReleaseApiDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<ReleaseAssetDto> = emptyList()
)

class UpdateManager {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkForUpdate(
        source: UpdateSource,
        repoSlug: String,
        currentVersion: String
    ): Result<UpdateCheckResult> = withContext(Dispatchers.IO) {
        val cleanRepo = repoSlug.trim().trim('/')
        if (!cleanRepo.contains("/")) {
            return@withContext Result.failure(IllegalArgumentException("仓库格式应为 owner/repo"))
        }

        val apiUrl = when (source) {
            UpdateSource.GITEE -> "https://gitee.com/api/v5/repos/$cleanRepo/releases/latest"
            UpdateSource.GITHUB -> "https://api.github.com/repos/$cleanRepo/releases/latest"
        }

        val req = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/json")
            .header("User-Agent", "CyberMate-Android")
            .get()
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    return@use UpdateCheckResult(false, currentVersion, null)
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("检查更新失败 (HTTP ${resp.code})")
                }
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank() || raw.trim() == "null") {
                    return@use UpdateCheckResult(false, currentVersion, null)
                }
                val release = parseReleaseJson(raw)
                val hasUpdate = compareVersions(currentVersion, release.versionName) < 0
                UpdateCheckResult(hasUpdate, currentVersion, release)
            }
        }
    }

    suspend fun downloadApk(
        context: Context,
        url: String,
        versionName: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (url.isBlank()) {
            return@withContext Result.failure(IllegalStateException("该 Release 未附带 .apk 安装包"))
        }
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val targetFile = File(updatesDir, "CyberMate-$versionName.apk")
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "CyberMate-Android")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("下载安装包失败 (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw IllegalStateException("安装包响应为空")
                val totalBytes = body.contentLength()
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                onProgress((downloaded.toFloat() / totalBytes).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                onProgress(1f)
                if (!isValidApkFile(targetFile)) {
                    targetFile.delete()
                    throw IllegalStateException("下载到的文件不是有效的 APK 安装包（可能被网络拦截或返回了登录页），请切换更新源后重试")
                }
                targetFile
            }
        }
    }

    fun installApk(context: Context, apkFile: File): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return "请先在系统设置中允许 CyberMate 安装未知应用，授权后再点一次安装。"
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        return null
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parseReleaseJson(rawJson: String): ReleaseInfo {
            val dto = json.decodeFromString<ReleaseApiDto>(rawJson)
            val version = dto.tagName.trim().removePrefix("v").removePrefix("V")
            val assetApkUrl = dto.assets.firstOrNull {
                it.name.endsWith(".apk", ignoreCase = true) ||
                    it.browserDownloadUrl.endsWith(".apk", ignoreCase = true)
            }?.browserDownloadUrl.orEmpty()
            val bodyApkUrl = if (assetApkUrl.isNotBlank()) "" else {
                Regex("""https://[^\s)]+\.apk""").find(dto.body)?.value.orEmpty()
            }
            val apkUrl = assetApkUrl.ifBlank { bodyApkUrl }

            return ReleaseInfo(
                tagName = dto.tagName,
                versionName = version,
                title = dto.name.ifBlank { dto.tagName },
                changelog = dto.body.ifBlank { "暂无更新说明" },
                apkDownloadUrl = apkUrl,
                htmlUrl = dto.htmlUrl
            )
        }

        fun isValidApkFile(file: File): Boolean {
            if (!file.exists() || file.length() < 4L) return false
            return runCatching {
                file.inputStream().use { input ->
                    val b0 = input.read()
                    val b1 = input.read()
                    b0 == 0x50 && b1 == 0x4B // 'P', 'K'
                }
            }.getOrDefault(false)
        }

        fun compareVersions(current: String, latest: String): Int {
            val cParts = current.trim().removePrefix("v").removePrefix("V")
                .split(".").map { it.toIntOrNull() ?: 0 }
            val lParts = latest.trim().removePrefix("v").removePrefix("V")
                .split(".").map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(cParts.size, lParts.size)
            for (i in 0 until maxLen) {
                val c = cParts.getOrElse(i) { 0 }
                val l = lParts.getOrElse(i) { 0 }
                if (c != l) return c.compareTo(l)
            }
            return 0
        }
    }
}
