package com.cybermate.app

import com.cybermate.app.agent.HtmlTextExtractor
import com.cybermate.app.data.MemoryRepository
import com.cybermate.app.data.PetRepository
import com.cybermate.app.model.MemoryCategory
import com.cybermate.app.model.MemoryItem
import com.cybermate.app.model.PetMood
import com.cybermate.app.model.UpdateSource
import com.cybermate.app.model.UserProfile
import com.cybermate.app.update.UpdateManager
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CyberMateCoreTest {

    @Test
    fun htmlTextExtractor_stripsScriptsAndTags() {
        val html = """
            <html>
              <head><style>body { color: red; }</style></head>
              <body>
                <script>alert('xss');</script>
                <h1>今日科技早报</h1>
                <p>第一条：AI &amp; 开源生态持续演进。</p>
              </body>
            </html>
        """.trimIndent()
        val text = HtmlTextExtractor.extractReadableText(html)
        assertTrue(text.contains("今日科技早报"))
        assertTrue(text.contains("AI & 开源生态持续演进。"))
        assertFalse(text.contains("alert"))
        assertFalse(text.contains("color: red"))
    }

    @Test
    fun petMood_reactsToBatteryChargingAndNight() {
        val (chargingMood, _) = PetRepository.computeMoodAndBubble(batteryPct = 15, isCharging = true, hourOfDay = 14)
        assertEquals(PetMood.EXCITED, chargingMood)

        val (hungryMood, _) = PetRepository.computeMoodAndBubble(batteryPct = 12, isCharging = false, hourOfDay = 14)
        assertEquals(PetMood.HUNGRY, hungryMood)

        val (sleepyMood, _) = PetRepository.computeMoodAndBubble(batteryPct = 80, isCharging = false, hourOfDay = 23)
        assertEquals(PetMood.SLEEPY, sleepyMood)
    }

    @Test
    fun memoryContext_formatsProfileAndMemories() {
        val profile = UserProfile(nickname = "博士", sleepHabit = "23:30前休息")
        val memories = listOf(MemoryItem(id = "1", category = MemoryCategory.PREFERENCE, content = "喜欢美式不加糖"))
        val block = MemoryRepository.formatContextBlock(profile, memories)
        assertTrue(block.contains("称呼: 博士"))
        assertTrue(block.contains("23:30前休息"))
        assertTrue(block.contains("[偏好] 喜欢美式不加糖"))
    }

    @Test
    fun updateManager_comparesVersionsAndParsesReleaseJson() {
        assertTrue(UpdateManager.compareVersions("0.1.0", "0.2.0") < 0)
        assertTrue(UpdateManager.compareVersions("v0.2.0", "v0.2.0") == 0)
        assertTrue(UpdateManager.compareVersions("1.0.0", "0.9.9") > 0)

        val sampleJson = """
            {
              "tag_name": "v0.2.0",
              "name": "CyberMate v0.2.0",
              "body": "新增在线更新功能",
              "html_url": "https://gitee.com/delightfrank/CyberMate/releases/tag/v0.2.0",
              "assets": [
                {
                  "name": "CyberMate-v0.2.0.apk",
                  "browser_download_url": "https://gitee.com/delightfrank/CyberMate/releases/download/v0.2.0/CyberMate-v0.2.0.apk"
                }
              ]
            }
        """.trimIndent()
        val info = UpdateManager.parseReleaseJson(sampleJson)
        assertEquals("0.2.0", info.versionName)
        assertTrue(info.apkDownloadUrl.endsWith(".apk"))
        assertEquals("struggle2025/CyberMate", UpdateSource.GITEE.defaultRepo)
        assertEquals("delightfrank/CyberMate", UpdateSource.GITHUB.defaultRepo)

        val bodyFallbackJson = """
            {
              "tag_name": "v0.1.6",
              "name": "CyberMate v0.1.6",
              "body": "备用下载（GitHub）：https://github.com/delightfrank/CyberMate/releases/download/v0.1.6/CyberMate-v0.1.6.apk",
              "html_url": "https://gitee.com/struggle2025/CyberMate/releases/tag/v0.1.6",
              "assets": []
            }
        """.trimIndent()
        val fallbackInfo = UpdateManager.parseReleaseJson(bodyFallbackJson)
        assertEquals("0.1.6", fallbackInfo.versionName)
        assertTrue(fallbackInfo.apkDownloadUrl.endsWith("CyberMate-v0.1.6.apk"))

        val validApk = File.createTempFile("valid_test", ".apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
            deleteOnExit()
        }
        val htmlFake = File.createTempFile("fake_html", ".apk").apply {
            writeText("<html>login</html>")
            deleteOnExit()
        }
        assertTrue(UpdateManager.isValidApkFile(validApk))
        assertFalse(UpdateManager.isValidApkFile(htmlFake))
    }
}
