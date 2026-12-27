package com.cybermate.app.data

import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.io.File
import java.util.Locale

class VoiceAssistantHelper(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeakText: String? = null

    fun isNativeSpeechAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startFallbackRecording(): Result<File> = runCatching {
        stopAndCleanupRecorder(deleteFile = true)
        val outFile = File(context.cacheDir, "voice_rec_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.setAudioSource(MediaRecorder.AudioSource.MIC)
        mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mr.setAudioSamplingRate(16_000)
        mr.setAudioEncodingBitRate(64_000)
        mr.setOutputFile(outFile.absolutePath)
        mr.prepare()
        mr.start()
        recorder = mr
        recordingFile = outFile
        outFile
    }

    fun stopFallbackRecording(): File? {
        val mr = recorder ?: return null
        val file = recordingFile
        recorder = null
        recordingFile = null
        runCatching { mr.stop() }
        runCatching { mr.release() }
        return file?.takeIf { it.exists() && it.length() > 0L }
    }

    private fun stopAndCleanupRecorder(deleteFile: Boolean) {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        if (deleteFile) {
            recordingFile?.delete()
        }
        recordingFile = null
    }

    fun startListening(
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("当前系统未安装可用的语音识别服务")
            return
        }
        destroyRecognizer()

        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isNotBlank()) onPartial(text)
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                destroyRecognizer()
                onFinal(text)
            }

            override fun onError(error: Int) {
                destroyRecognizer()
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "录音失败，请检查麦克风占用"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "缺少麦克风录音权限"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "语音识别网络异常"
                    SpeechRecognizer.ERROR_NO_MATCH -> "未听清语音内容，请重试"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "未检测到说话"
                    else -> "语音识别失败 ($error)"
                }
                onError(msg)
            }
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.CHINA.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { sr.startListening(intent) }.onFailure {
            destroyRecognizer()
            onError("无法启动语音识别：${it.message}")
        }
    }

    fun stopListening() {
        runCatching { recognizer?.stopListening() }
    }

    private fun destroyRecognizer() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    fun speak(rawText: String) {
        val clean = sanitizeForSpeech(rawText)
        if (clean.isBlank()) return
        if (tts == null) {
            pendingSpeakText = clean
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.SIMPLIFIED_CHINESE
                    ttsReady = true
                    pendingSpeakText?.let { queued ->
                        pendingSpeakText = null
                        tts?.speak(queued, TextToSpeech.QUEUE_FLUSH, null, "cybermate_tts")
                    }
                } else {
                    ttsReady = false
                    pendingSpeakText = null
                }
            }
        } else if (ttsReady) {
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "cybermate_tts")
        } else {
            pendingSpeakText = clean
        }
    }

    fun stopSpeaking() {
        pendingSpeakText = null
        runCatching { tts?.stop() }
    }

    fun release() {
        destroyRecognizer()
        stopAndCleanupRecorder(deleteFile = true)
        pendingSpeakText = null
        ttsReady = false
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }

    private fun sanitizeForSpeech(text: String): String {
        return text
            .replace(Regex("```[\\s\\S]*?```"), " 代码块略 ")
            .replace(Regex("[`*#>]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(500)
    }
}
