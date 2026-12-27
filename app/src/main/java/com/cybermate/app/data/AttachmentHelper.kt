package com.cybermate.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import com.cybermate.app.model.ApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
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

    fun computeScaledDimensions(rawW: Int, rawH: Int, maxDim: Int): Pair<Int, Int> {
        if (rawW <= 0 || rawH <= 0 || maxDim <= 0) return rawW to rawH
        val longest = maxOf(rawW, rawH)
        if (longest <= maxDim) return rawW to rawH
        val ratio = maxDim.toFloat() / longest.toFloat()
        return (rawW * ratio).toInt().coerceAtLeast(1) to (rawH * ratio).toInt().coerceAtLeast(1)
    }

    fun computeSampleSize(rawW: Int, rawH: Int, maxDim: Int): Int {
        if (rawW <= 0 || rawH <= 0 || maxDim <= 0) return 1
        var sampleSize = 1
        while (rawW / sampleSize > maxDim * 2 || rawH / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }
        return sampleSize
    }

    fun isSafeImageSize(file: File): Boolean = file.exists() && file.length() > 0L

    private fun copyUriToTempFile(context: Context, uri: Uri): File {
        val resolver = context.contentResolver
        val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
        val tmpFile = File(dir, "tmp_${UUID.randomUUID().toString().take(8)}.img")
        var copied = false

        fun tryWriteFromStream(inp: java.io.InputStream?): Boolean {
            if (inp == null) return false
            inp.use { src ->
                FileOutputStream(tmpFile).use { dst ->
                    src.copyTo(dst)
                }
            }
            return isSafeImageSize(tmpFile)
        }

        // Strategy 1: Open typed image asset (supports Android 11+ PhotoPicker & HEIC auto-transcode)
        runCatching {
            copied = resolver.openTypedAssetFileDescriptor(uri, "image/*", null)?.use { afd ->
                tryWriteFromStream(afd.createInputStream())
            } == true
        }

        // Strategy 2: Standard contentResolver InputStream
        if (!copied) {
            runCatching {
                copied = resolver.openInputStream(uri)?.let { tryWriteFromStream(it) } == true
            }
        }

        // Strategy 3: Raw FileDescriptor fallback
        if (!copied) {
            runCatching {
                copied = resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    FileInputStream(pfd.fileDescriptor).let { tryWriteFromStream(it) }
                } == true
            }
        }

        if (!copied || !isSafeImageSize(tmpFile)) {
            tmpFile.delete()
            throw IllegalStateException("图片内容为空或尚未从云相册下载到本地 (scheme=${uri.scheme})")
        }
        return tmpFile
    }

    private fun decodeLocalImageFile(tmpFile: File, maxDim: Int): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decodedByDecoder = runCatching {
                val source = ImageDecoder.createSource(tmpFile)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val (tw, th) = computeScaledDimensions(info.size.width, info.size.height, maxDim)
                    if (tw > 0 && th > 0 && (tw != info.size.width || th != info.size.height)) {
                        decoder.setTargetSize(tw, th)
                    }
                }
            }.getOrNull()
            if (decodedByDecoder != null) return decodedByDecoder
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tmpFile.absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) {
            throw IllegalStateException("无法解析本地图片尺寸或格式不受支持")
        }
        val sampleSize = computeSampleSize(rawW, rawH, maxDim)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(tmpFile.absolutePath, decodeOpts)
            ?: throw IllegalStateException("图片解码返回空 (${rawW}x${rawH})")
    }

    suspend fun prepareImage(context: Context, uri: Uri, maxDim: Int = 2048): Result<PreparedImage> =
        withContext(Dispatchers.IO) {
            runCatching {
                val tmpFile = copyUriToTempFile(context, uri)
                val decoded = try {
                    decodeLocalImageFile(tmpFile, maxDim)
                } finally {
                    tmpFile.delete()
                }

                val ocrBitmap = try {
                    val (w, h) = computeScaledDimensions(decoded.width, decoded.height, maxDim)
                    if (w > 0 && h > 0 && (w != decoded.width || h != decoded.height)) {
                        Bitmap.createScaledBitmap(decoded, w, h, true).also {
                            if (it !== decoded) decoded.recycle()
                        }
                    } else {
                        decoded
                    }
                } catch (e: Throwable) {
                    decoded.recycle()
                    throw e
                }

                // 保存高分辨率本地文件供离线中文 OCR 精准识别小字号截屏
                val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
                val outFile = File(dir, "img_${UUID.randomUUID().toString().take(8)}.jpg")
                FileOutputStream(outFile).use { out ->
                    ocrBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }

                // 单独缩放为 <=1024px 生成 dataUrl，控制多模态请求耗时与流量
                val apiMaxDim = 1024
                val (apiW, apiH) = computeScaledDimensions(ocrBitmap.width, ocrBitmap.height, apiMaxDim)
                val apiBitmap = if (apiW != ocrBitmap.width || apiH != ocrBitmap.height) {
                    Bitmap.createScaledBitmap(ocrBitmap, apiW, apiH, true).also {
                        if (it !== ocrBitmap) ocrBitmap.recycle()
                    }
                } else {
                    ocrBitmap
                }

                val bytes = try {
                    val baos = ByteArrayOutputStream()
                    apiBitmap.compress(Bitmap.CompressFormat.JPEG, 78, baos)
                    baos.toByteArray()
                } finally {
                    apiBitmap.recycle()
                }

                val displayName = queryDisplayName(context, uri) ?: outFile.name
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                PreparedImage(
                    name = displayName,
                    localPath = outFile.absolutePath,
                    dataUrl = "data:image/jpeg;base64,$b64"
                )
            }.recoverCatching { err ->
                val detail = err.message?.takeIf { it.isNotBlank() } ?: err::class.java.simpleName
                throw IllegalStateException("无法读取所选图片（$detail）", err)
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
