package com.cybermate.app.tile

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.cybermate.app.CyberMateApp
import com.cybermate.app.IncomingSharePayload
import com.cybermate.app.MainActivity
import com.cybermate.app.accessibility.CyberMateAccessibilityService
import com.cybermate.app.vision.LocalVisionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

class ScreenOcrTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        val accActive = CyberMateAccessibilityService.instance != null
        tile.state = if (accActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "阿米娅看屏"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (accActive) "点击看屏识字" else "需先开无障碍"
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val app = applicationContext as? CyberMateApp ?: return
        val service = CyberMateAccessibilityService.instance

        if (service == null) {
            app.emitIncomingShare(IncomingSharePayload(openPermissionsTab = true))
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(MainActivity.EXTRA_OPEN_PERMISSIONS, true)
            }
            launchActivityAndCollapseCompat(intent)
            return
        }

        unlockAndRun {
            app.appScope.launch(Dispatchers.IO) {
                service.dismissNotificationShade()
                delay(420L)

                val (bmp, pkgInfo) = service.captureScreenshotBitmap()
                val cfg = app.settingsRepository.getConfig()
                val textPrompt: String
                val imageUris: List<Uri>

                if (bmp != null) {
                    var uriList: List<Uri> = emptyList()
                    var ocrText = ""
                    try {
                        val res = LocalVisionHelper.analyzeBitmap(bmp)
                        ocrText = LocalVisionHelper.formatVisionSummary(
                            result = res,
                            includeCoords = false,
                            maskSensitive = cfg.privacyMaskEnabled,
                            maskOtpAndPhone = !cfg.exemptUserImageOtpMask
                        )
                        val dir = File(app.cacheDir, "attachments").apply { mkdirs() }
                        val shotFile = File(dir, "tile_${System.currentTimeMillis()}.jpg")
                        FileOutputStream(shotFile).use { out ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                        }
                        uriList = listOf(Uri.fromFile(shotFile))
                    } finally {
                        bmp.recycle()
                    }
                    textPrompt = "请帮我识别刚才截屏的内容（$pkgInfo）：\n$ocrText"
                    imageUris = uriList
                } else {
                    textPrompt = "看屏识字未采集到画面（$pkgInfo），请指导我排查或开启截屏权限。"
                    imageUris = emptyList()
                }

                app.emitIncomingShare(
                    IncomingSharePayload(
                        text = textPrompt.take(1500),
                        imageUris = imageUris,
                        autoPromptHint = "quick_screen_ocr"
                    )
                )

                val launchIntent = Intent(app, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                val launched = runCatching {
                    service.startActivity(launchIntent)
                    true
                }.getOrElse {
                    runCatching {
                        app.startActivity(launchIntent)
                        true
                    }.getOrDefault(false)
                }
                if (!launched) {
                    app.deviceHelper.sendNotification(
                        title = "阿米娅已提取当前屏幕内容",
                        body = textPrompt.take(120)
                    )
                }
            }
        }
    }

    private fun launchActivityAndCollapseCompat(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                1042,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
