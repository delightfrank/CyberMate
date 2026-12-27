package com.cybermate.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import com.cybermate.app.model.ApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class PreparedImage(
    val name: String,
    val localPath: String,
    val dataUrl: String
)

data class PreparedFile(
    val name: String,
    val content: String
)

object AttachmentHelper {

    fun isLikelyTextOnlyModel(modelName: String): Boolean {
        val lower = modelName.trim().lowercase()
        if (lower.isEmpty()) return false
        val visionMarkers = listOf(
            "vl", "vision", "4v", "4.1v", "4o", "4.1", "4.5", "gemini",
            "claude-3", "claude-sonnet-4", "claude-opus-4",
            "omni", "qvq", "pixtral", "grok-2-vision",
            "glm-4v", "glm-4.1v", "minicpm-v", "internvl", "step-1v", "ocr"
        )
        if (visionMarkers.any { lower.contains(it) }) return false
        val textOnlyMarkers = listOf(
            "deepseek", "moonshot", "kimi", "glm-4-flash", "glm-4-air", "glm-4-plus",
            "glm-4-long", "doubao", "ernie", "hunyuan", "baichuan", "yi-",
            "qwen-plus", "qwen-turbo", "qwen-max", "qwen-long", "qwen2.5-", "qwen3-",
            "llama", "mistral"
        )
        return textOnlyMarkers.any { lower.contains(it) }
    }

    fun resolveVisionApiConfig(config: ApiConfig): ApiConfig? {
        if (config.visionModelName.isNotBlank()) {
            val resolvedKey = config.visionApiKey.ifBlank { config.apiKey }
            val resolvedBase = config.visionBaseUrl.ifBlank { config.baseUrl }
            if (resolvedKey.isNotBlank() && resolvedBase.isNotBlank()) {
                return config.copy(
                    baseUrl = resolvedBase,
                    apiKey = resolvedKey,
                    modelName = config.visionModelName
                )
            }
        }
        return if (!isLikelyTextOnlyModel(config.modelName) && config.apiKey.isNotBlank() && config.baseUrl.isNotBlank()) {
            config
        } else {
            null
        }
    }

    fun createTempCameraFileAndUri(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
        val photoFile = File(dir, "cam_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
        return photoFile to uri
    }

    suspend fun prepareImage(context: Context, uri: Uri, maxDim: Int = 2048): Result<PreparedImage> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    ?: throw IllegalStateException("无法读取所选图片")

                val rawW = bounds.outWidth
                val rawH = bounds.outHeight
                if (rawW <= 0 || rawH <= 0) throw IllegalStateException("图片尺寸无效或格式不支持")

                var sampleSize = 1
                while (rawW / sampleSize > maxDim * 2 || rawH / sampleSize > maxDim * 2) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val sampled = resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                } ?: throw IllegalStateException("图片解码失败")

                val longest = maxOf(sampled.width, sampled.height)
                val ocrBitmap = if (longest > maxDim) {
                    val ratio = maxDim.toFloat() / longest.toFloat()
                    val newW = (sampled.width * ratio).toInt().coerceAtLeast(1)
                    val newH = (sampled.height * ratio).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(sampled, newW, newH, true).also {
                        if (it !== sampled) sampled.recycle()
                    }
                } else {
                    sampled
                }

                // 保存高分辨率本地文件供离线中文 OCR 精准识别小字号截屏
                val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
                val outFile = File(dir, "img_${UUID.randomUUID().toString().take(8)}.jpg")
                FileOutputStream(outFile).use { out ->
                    ocrBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }

                // 单独缩放为 <=1024px 生成 dataUrl，控制多模态请求耗时与流量
                val apiMaxDim = 1024
                val apiLongest = maxOf(ocrBitmap.width, ocrBitmap.height)
                val apiBitmap = if (apiLongest > apiMaxDim) {
                    val r = apiMaxDim.toFloat() / apiLongest.toFloat()
                    Bitmap.createScaledBitmap(
                        ocrBitmap,
                        (ocrBitmap.width * r).toInt().coerceAtLeast(1),
                        (ocrBitmap.height * r).toInt().coerceAtLeast(1),
                        true
                    ).also {
                        if (it !== ocrBitmap) ocrBitmap.recycle()
                    }
                } else {
                    ocrBitmap
                }

                val baos = ByteArrayOutputStream()
                apiBitmap.compress(Bitmap.CompressFormat.JPEG, 78, baos)
                apiBitmap.recycle()
                val bytes = baos.toByteArray()

                val displayName = queryDisplayName(context, uri) ?: outFile.name
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                PreparedImage(
                    name = displayName,
                    localPath = outFile.absolutePath,
                    dataUrl = "data:image/jpeg;base64,$b64"
                )
            }
        }

    suspend fun readTextFile(context: Context, uri: Uri, maxChars: Int = 12000): Result<PreparedFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val name = queryDisplayName(context, uri) ?: "document.txt"
                val text = resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                    val buf = CharArray(maxChars + 1)
                    val read = reader.read(buf)
                    if (read <= 0) {
                        ""
                    } else if (read > maxChars) {
                        String(buf, 0, maxChars) + "\n…（文件内容过长，已安全截断前 $maxChars 字符）"
                    } else {
                        String(buf, 0, read)
                    }
                } ?: throw IllegalStateException("无法读取该文件内容")

                if (text.isBlank()) throw IllegalStateException("文件内容为空或非纯文本格式")
                PreparedFile(name = name, content = text)
            }
        }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
