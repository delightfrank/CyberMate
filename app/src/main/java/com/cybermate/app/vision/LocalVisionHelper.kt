package com.cybermate.app.vision

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.cybermate.app.security.PrivacyGuard
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

data class OcrLineBlock(
    val text: String,
    val centerX: Int,
    val centerY: Int
)

data class LocalVisionResult(
    val fullText: String,
    val lines: List<OcrLineBlock>,
    val qrCodes: List<String>,
    val imageWidth: Int,
    val imageHeight: Int,
    val ocrError: String? = null
)

object LocalVisionHelper {

    private val recognizer: TextRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    suspend fun analyzeImageFile(localPath: String): LocalVisionResult? = withContext(Dispatchers.IO) {
        if (localPath.isBlank()) return@withContext null
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(localPath, opts) ?: return@withContext null
        try {
            analyzeBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun analyzeBitmap(bitmap: Bitmap): LocalVisionResult = withContext(Dispatchers.Default) {
        val softBitmap = if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        }
        val needRecycleSoft = softBitmap !== bitmap
        try {
            val (lines, ocrError) = runMlKitOcr(softBitmap)
            val qrCodes = decodeBarcodes(softBitmap)
            val fullText = lines.joinToString("\n") { it.text }.trim()
            LocalVisionResult(
                fullText = fullText,
                lines = lines,
                qrCodes = qrCodes,
                imageWidth = softBitmap.width,
                imageHeight = softBitmap.height,
                ocrError = ocrError
            )
        } finally {
            if (needRecycleSoft) softBitmap.recycle()
        }
    }

    fun encodeBitmapToDataUrl(bitmap: Bitmap, maxDim: Int = 1024, quality: Int = 75): String {
        val longest = maxOf(bitmap.width, bitmap.height)
        val scaled = if (longest > maxDim && longest > 0) {
            val ratio = maxDim.toFloat() / longest.toFloat()
            val newW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
            val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, newW, newH, true)
        } else {
            bitmap
        }
        val needRecycleScaled = scaled !== bitmap
        return try {
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 95), baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            "data:image/jpeg;base64,$b64"
        } finally {
            if (needRecycleScaled) scaled.recycle()
        }
    }

    fun formatVisionSummary(
        result: LocalVisionResult,
        includeCoords: Boolean = false,
        maskSensitive: Boolean = true,
        maskOtpAndPhone: Boolean = true
    ): String {
        val sb = StringBuilder()
        sb.appendLine("图像分辨率: ${result.imageWidth}x${result.imageHeight}")

        if (result.qrCodes.isNotEmpty()) {
            sb.appendLine("【二维码 / 条形码识别】")
            result.qrCodes.forEachIndexed { idx, code ->
                val clean = if (maskSensitive) PrivacyGuard.maskSensitiveText(code, maskOtpAndPhone) else code
                sb.appendLine("${idx + 1}. $clean")
            }
        }

        if (!result.ocrError.isNullOrBlank()) {
            sb.appendLine("【本地离线 OCR 异常】${result.ocrError}")
        } else if (result.lines.isEmpty()) {
            sb.appendLine("【本地离线 OCR 文字识别】未检测到清晰文字。")
        } else {
            sb.appendLine("【本地离线 OCR 文字识别（共 ${result.lines.size} 行）】")
            result.lines.take(80).forEach { line ->
                val text = if (maskSensitive) PrivacyGuard.maskSensitiveText(line.text, maskOtpAndPhone) else line.text
                if (includeCoords) {
                    sb.appendLine("- \"$text\" @(${line.centerX},${line.centerY})")
                } else {
                    sb.appendLine("- $text")
                }
            }
            if (result.lines.size > 80) {
                sb.appendLine("…（已截断剩余 ${result.lines.size - 80} 行）")
            }
        }
        return sb.toString().trim()
    }

    private suspend fun runMlKitOcr(bitmap: Bitmap): Pair<List<OcrLineBlock>, String?> {
        val result = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<Pair<List<OcrLineBlock>, String?>> { cont ->
                val input = InputImage.fromBitmap(bitmap, 0)
                recognizer.process(input)
                    .addOnSuccessListener { visionText ->
                        val out = mutableListOf<OcrLineBlock>()
                        visionText.textBlocks.forEach { block ->
                            block.lines.forEach { line ->
                                val raw = line.text.trim()
                                if (raw.isNotEmpty()) {
                                    val box = line.boundingBox
                                    val cx = box?.centerX() ?: 0
                                    val cy = box?.centerY() ?: 0
                                    out.add(OcrLineBlock(text = raw, centerX = cx, centerY = cy))
                                }
                            }
                        }
                        if (cont.isActive) cont.resume(out to null)
                    }
                    .addOnFailureListener { err ->
                        val msg = err.message?.takeIf { it.isNotBlank() } ?: err::class.java.simpleName
                        if (cont.isActive) cont.resume(emptyList<OcrLineBlock>() to msg)
                    }
            }
        }
        return result ?: (emptyList<OcrLineBlock>() to "本地 OCR 识别超时（12s）")
    }

    private fun decodeBarcodes(bitmap: Bitmap): List<String> {
        val longest = maxOf(bitmap.width, bitmap.height)
        val target = if (longest > 1280 && longest > 0) {
            val ratio = 1280f / longest.toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val needRecycle = target !== bitmap
        return try {
            val w = target.width
            val h = target.height
            if (w <= 0 || h <= 0) return emptyList()
            val pixels = IntArray(w * h)
            target.getPixels(pixels, 0, w, 0, 0, w, h)
            val source = RGBLuminanceSource(w, h, pixels)
            val binary = BinaryBitmap(HybridBinarizer(source))
            val reader = MultiFormatReader().apply {
                setHints(
                    mapOf(
                        DecodeHintType.TRY_HARDER to true,
                        DecodeHintType.POSSIBLE_FORMATS to listOf(
                            BarcodeFormat.QR_CODE,
                            BarcodeFormat.CODE_128,
                            BarcodeFormat.EAN_13,
                            BarcodeFormat.DATA_MATRIX
                        )
                    )
                )
            }
            val res = runCatching { reader.decode(binary) }.getOrNull()
            val text = res?.text?.trim().orEmpty()
            if (text.isNotEmpty()) listOf(text) else emptyList()
        } finally {
            if (needRecycle) target.recycle()
        }
    }
}
