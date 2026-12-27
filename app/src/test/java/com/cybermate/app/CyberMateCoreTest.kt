package com.cybermate.app

import com.cybermate.app.accessibility.ActionSafetyGuard
import com.cybermate.app.accessibility.RiskLevel
import com.cybermate.app.accessibility.ScreenNodeInfo
import com.cybermate.app.agent.AgentEngine
import com.cybermate.app.agent.HtmlTextExtractor
import com.cybermate.app.agent.OpenAiClient
import com.cybermate.app.agent.ToolRegistry
import com.cybermate.app.automation.AutomationScheduler
import com.cybermate.app.data.AppAliasMatcher
import com.cybermate.app.data.AttachmentHelper
import com.cybermate.app.data.AutomationRepository
import com.cybermate.app.data.BackupManager
import com.cybermate.app.data.ChatRepository
import com.cybermate.app.data.EvolutionRepository
import com.cybermate.app.data.MemoryRepository
import com.cybermate.app.data.NotificationDispatchResult
import com.cybermate.app.data.NotificationRepository
import com.cybermate.app.data.PetRepository
import com.cybermate.app.data.PlanRepository
import com.cybermate.app.data.SkillRepository
import com.cybermate.app.data.UsageRepository
import com.cybermate.app.data.UsageStats
import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.AttachmentKind
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.model.CapturedNotification
import com.cybermate.app.model.ChatAttachment
import com.cybermate.app.model.ChatMessage
import com.cybermate.app.model.CustomSkill
import com.cybermate.app.model.EvolutionLesson
import com.cybermate.app.model.LessonCategory
import com.cybermate.app.model.MemoryCategory
import com.cybermate.app.model.MemoryItem
import com.cybermate.app.model.NotificationTag
import com.cybermate.app.model.OpenAiChatRequest
import com.cybermate.app.model.OpenAiDeltaDto
import com.cybermate.app.model.OpenAiFunctionDefDto
import com.cybermate.app.model.OpenAiFunctionDeltaDto
import com.cybermate.app.model.OpenAiMessageDto
import com.cybermate.app.model.OpenAiStreamChoiceDto
import com.cybermate.app.model.OpenAiStreamChunkDto
import com.cybermate.app.model.OpenAiToolCallDeltaDto
import com.cybermate.app.model.OpenAiToolDefDto
import com.cybermate.app.model.PetMood
import com.cybermate.app.model.PlanStepStatus
import com.cybermate.app.model.SkillType
import com.cybermate.app.model.ThemeSkin
import com.cybermate.app.model.TriggerType
import com.cybermate.app.model.UpdateSource
import com.cybermate.app.model.UserProfile
import com.cybermate.app.notification.NotificationClassifier
import kotlinx.serialization.json.JsonObject
import com.cybermate.app.security.PrivacyGuard
import com.cybermate.app.security.QuietHoursGuard
import com.cybermate.app.ui.components.MdSegment
import com.cybermate.app.ui.components.parseMarkdownSegments
import com.cybermate.app.ui.theme.resolvePalette
import com.cybermate.app.update.UpdateManager
import com.cybermate.app.vision.LocalVisionHelper
import com.cybermate.app.vision.LocalVisionResult
import com.cybermate.app.vision.OcrLineBlock
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test
    fun actionSafetyGuard_blocksPaymentAndFormatsNodes() {
        val blocked = ActionSafetyGuard.isHighRiskAction("立即支付", "com.eg.android.AlipayGphone")
        assertTrue(blocked != null && blocked.contains("安全护栏拦截"))
        val safe = ActionSafetyGuard.isHighRiskAction("搜索", "com.android.settings")
        assertEquals(null, safe)

        val deduped = ActionSafetyGuard.deduplicateAndSort(
            listOf(
                ScreenNodeInfo(text = "搜索框", contentDesc = "", resourceId = "search_et", shortClass = "EditText", clickable = true, editable = true, centerX = 540, centerY = 220),
                ScreenNodeInfo(text = "搜索框", contentDesc = "", resourceId = "search_et", shortClass = "EditText", clickable = true, editable = true, centerX = 542, centerY = 222),
                ScreenNodeInfo(text = "", contentDesc = "", resourceId = "", shortClass = "View", clickable = false, editable = false, centerX = 0, centerY = 0)
            )
        )
        assertEquals(1, deduped.size)
        assertEquals(1, deduped[0].index)

        val formatted = ActionSafetyGuard.formatScreenNodes("com.example.demo", deduped)
        assertTrue(formatted.contains("com.example.demo"))
        assertTrue(formatted.contains("#1[点|输] \"搜索框\" (540,220)"))
        assertFalse(formatted.contains("(id=search_et)")) // resourceId omitted when text label exists

        val iconFormatted = ActionSafetyGuard.formatScreenNodes(
            "com.example.demo",
            listOf(ScreenNodeInfo(index = 1, text = "", contentDesc = "", resourceId = "btn_back", shortClass = "ImageButton", clickable = true, editable = false, centerX = 60, centerY = 100))
        )
        assertTrue(iconFormatted.contains("(id=btn_back)")) // resourceId kept for icon-only buttons

        val fp1 = ActionSafetyGuard.computeScreenFingerprint("com.example.demo", deduped)
        assertTrue(fp1.startsWith("com.example.demo#1#"))
    }

    @Test
    fun appAliasMatcher_expandsChineseAliases() {
        val bili = AppAliasMatcher.expandQueries("B站")
        assertTrue(bili.contains("哔哩哔哩"))
        assertTrue(bili.contains("tv.danmaku.bili"))

        val wx = AppAliasMatcher.expandQueries("微信")
        assertTrue(wx.contains("wechat"))
        assertTrue(wx.contains("com.tencent.mm"))

        val wyy = AppAliasMatcher.expandQueries("网易云")
        assertTrue(wyy.contains("网易云音乐"))
    }

    @Test
    fun agentEngine_compressesStaleScreenSnapshots() {
        val msgs = listOf(
            OpenAiMessageDto(role = "system", content = "sys"),
            OpenAiMessageDto(role = "tool", name = "open_app", content = "已打开\n\n[最新屏幕状态]\n页面1内容"),
            OpenAiMessageDto(role = "tool", name = "click_node", content = "已点击\n\n[最新屏幕状态]\n页面2内容"),
            OpenAiMessageDto(role = "tool", name = "input_text", content = "已输入\n\n[最新屏幕状态]\n页面3内容")
        )
        val compressed = AgentEngine.compressStaleScreenSnapshots(msgs, keepLatest = 2)
        assertTrue(compressed[1].content!!.contains("历史屏幕快照已折叠"))
        assertFalse(compressed[1].content!!.contains("页面1内容"))
        assertTrue(compressed[2].content!!.contains("页面2内容"))
        assertTrue(compressed[3].content!!.contains("页面3内容"))
    }

    @Test
    fun notificationClassifier_detectsPickupCodeVerificationAndPayment() {
        val (tag1, code1) = NotificationClassifier.classify("菜鸟驿站", "您的包裹已到站，取件码：12-3-4567")
        assertEquals(NotificationTag.PICKUP_CODE, tag1)
        assertEquals("12-3-4567", code1)

        val (tag2, code2) = NotificationClassifier.classify("短信", "您的登录验证码为 839201，5分钟内有效")
        assertEquals(NotificationTag.VERIFICATION, tag2)
        assertEquals("839201", code2)

        val (tag3, amt3) = NotificationClassifier.classify("微信支付", "您向瑞幸咖啡付款 18.50元")
        assertEquals(NotificationTag.PAYMENT, tag3)
        assertEquals("¥18.50", amt3)
    }

    @Test
    fun skillRepository_rendersTemplatePlaceholders() {
        val tpl = "https://wttr.in/{{ city }}?tone={{Tone}}&keep={{missing}}"
        val rendered = SkillRepository.renderTemplate(tpl, mapOf("city" to "Beijing", "tone" to "礼貌"))
        assertEquals("https://wttr.in/Beijing?tone=礼貌&keep={{missing}}", rendered)
    }

    @Test
    fun evolutionRepository_formatsPlaybookOrderedByHits() {
        val lessons = listOf(
            EvolutionLesson(id = "a", category = LessonCategory.PITFALL, content = "开屏先点跳过", hitCount = 1),
            EvolutionLesson(id = "b", category = LessonCategory.STYLE_PREF, content = "回复保持简短", hitCount = 4)
        )
        val block = EvolutionRepository.formatPlaybookBlock(lessons)
        assertTrue(block.contains("自我进化经验库"))
        assertTrue(block.indexOf("回复保持简短") < block.indexOf("开屏先点跳过"))
        assertTrue(block.contains("已验证4次"))
    }

    @Test
    fun themePalette_supportsLightAndDarkAcrossAllSkins() {
        ThemeSkin.entries.forEach { skin ->
            val light = resolvePalette(skin, darkTheme = false)
            val dark = resolvePalette(skin, darkTheme = true)
            assertFalse(light.isDark)
            assertTrue(dark.isDark)
            assertTrue(light.bg != dark.bg)
            assertTrue(light.textPrimary != light.bg)
            assertTrue(dark.textPrimary != dark.bg)
        }
    }

    @Test
    fun markdownParser_parsesBoldAndInlineCodeSafely() {
        val segments = parseMarkdownSegments("请点击 **确认** 并运行 `run_skill` 完成`测试")
        assertTrue(segments.any { it == MdSegment.Bold("确认") })
        assertTrue(segments.any { it == MdSegment.Code("run_skill") })
        assertTrue(segments.last() is MdSegment.Plain)
    }

    @Test
    fun skillRepository_coldStartSeedsWithoutCrashAndPersists() {
        val tempDir = File.createTempFile("skill_repo_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val skillsFile = File(tempDir, "custom_skills.json").apply { deleteOnExit() }

        val repo = SkillRepository(skillsFile)
        assertEquals(3, repo.skills.value.size)
        assertTrue(skillsFile.exists())

        val created = repo.createOrUpdateSkill(
            name = "汇率速查",
            description = "查美元兑人民币汇率",
            type = SkillType.HTTP_TEMPLATE,
            parametersSchema = "base",
            content = "https://open.er-api.com/v6/latest/{{base}}"
        )
        assertEquals(1, created.version)

        val updated = repo.createOrUpdateSkill(
            name = "汇率速查",
            description = "查实时汇率",
            type = SkillType.HTTP_TEMPLATE,
            parametersSchema = "base",
            content = "https://open.er-api.com/v6/latest/{{base}}"
        )
        assertEquals(2, updated.version)

        val reloaded = SkillRepository(skillsFile)
        assertEquals(4, reloaded.skills.value.size)
        assertTrue(reloaded.findByNameOrId("汇率速查")?.version == 2)
    }

    @Test
    fun evolutionRepository_coldStartAndPersistence() {
        val tempDir = File.createTempFile("evo_repo_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val playbookFile = File(tempDir, "playbook.json").apply { deleteOnExit() }

        val repo = EvolutionRepository(playbookFile)
        assertTrue(repo.lessons.value.isEmpty())

        repo.addLesson(LessonCategory.STYLE_PREF, "结论优先", source = "user_feedback")
        repo.addLesson(LessonCategory.STYLE_PREF, "结论优先", source = "user_feedback")
        repo.addLesson(LessonCategory.PITFALL, "遇到广告先点跳过", source = "agent")

        val reloaded = EvolutionRepository(playbookFile)
        assertEquals(2, reloaded.lessons.value.size)
        assertEquals(2, reloaded.lessons.value.first { it.content == "结论优先" }.hitCount)
    }

    @Test
    fun chatRepository_migratesLegacyAndManagesMultipleSessions() {
        val tempDir = File.createTempFile("chat_sess_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val sessionsFile = File(tempDir, "chat_sessions.json").apply { deleteOnExit() }
        val legacyFile = File(tempDir, "chat_history.json").apply {
            writeText("""[{"id":"m1","role":"user","content":"查今日汇率与黄金价格","toolLogs":[],"timestamp":1000}]""")
            deleteOnExit()
        }

        val repo = ChatRepository(sessionsFile, legacyFile)
        assertEquals(1, repo.sessions.value.size)
        assertEquals("查今日汇率与黄金价格", repo.sessions.value.first().title)
        assertEquals(1, repo.messages.value.size)

        val second = repo.newSession()
        assertEquals(2, repo.sessions.value.size)
        repo.append(ChatMessage(id = "u2", role = "user", content = "写个总结"))
        repo.append(ChatMessage(id = "a2", role = "assistant", content = "初稿内容"))

        val promptToRetry = repo.removeLastAssistantAndGetLastUserPrompt()
        assertEquals("写个总结", promptToRetry)
        assertEquals(1, repo.messages.value.size)

        repo.deleteSession(second.id)
        assertEquals(1, repo.sessions.value.size)
        assertEquals(1, repo.messages.value.size)
    }

    @Test
    fun openAiClient_sseAccumulatorMergesTextReasoningAndToolCalls() {
        val acc = OpenAiClient.SseStreamAccumulator()
        acc.ingest(
            OpenAiStreamChunkDto(
                choices = listOf(
                    OpenAiStreamChoiceDto(
                        delta = OpenAiDeltaDto(role = "assistant", reasoningContent = "先查状态，")
                    )
                )
            )
        )
        acc.ingest(
            OpenAiStreamChunkDto(
                choices = listOf(
                    OpenAiStreamChoiceDto(
                        delta = OpenAiDeltaDto(reasoningContent = "再做总结", content = "结果")
                    )
                )
            )
        )
        acc.ingest(
            OpenAiStreamChunkDto(
                choices = listOf(
                    OpenAiStreamChoiceDto(
                        delta = OpenAiDeltaDto(
                            content = "如下",
                            toolCalls = listOf(
                                OpenAiToolCallDeltaDto(
                                    index = 0,
                                    id = "call_1",
                                    function = OpenAiFunctionDeltaDto(name = "run_", arguments = "{\"name\":")
                                )
                            )
                        )
                    )
                )
            )
        )
        acc.ingest(
            OpenAiStreamChunkDto(
                choices = listOf(
                    OpenAiStreamChoiceDto(
                        delta = OpenAiDeltaDto(
                            toolCalls = listOf(
                                OpenAiToolCallDeltaDto(
                                    index = 0,
                                    function = OpenAiFunctionDeltaDto(name = "skill", arguments = "\"weather\"}")
                                )
                            )
                        )
                    )
                )
            )
        )

        val merged = acc.buildMessage()
        assertEquals("assistant", merged.role)
        assertEquals("先查状态，再做总结", merged.reasoningContent)
        assertEquals("结果如下", merged.content)
        assertEquals(1, merged.toolCalls?.size)
        assertEquals("call_1", merged.toolCalls?.first()?.id)
        assertEquals("run_skill", merged.toolCalls?.first()?.function?.name)
        assertEquals("{\"name\":\"weather\"}", merged.toolCalls?.first()?.function?.arguments)
    }

    @Test
    fun agentEngine_parsesReflectionLessons() {
        assertEquals(null, AgentEngine.parseReflectionLesson("NONE"))
        assertEquals(null, AgentEngine.parseReflectionLesson("invalid text"))
        val parsed = AgentEngine.parseReflectionLesson("PITFALL|遇到B站开屏广告优先点右上角跳过")
        assertEquals(LessonCategory.PITFALL, parsed?.first)
        assertEquals("遇到B站开屏广告优先点右上角跳过", parsed?.second)
    }

    @Test
    fun privacyGuard_masksSensitiveInfoAndDetectsSensitiveApps() {
        assertTrue(PrivacyGuard.isSensitivePackage("com.eg.android.AlipayGphone"))
        assertTrue(PrivacyGuard.isSensitivePackage("com.example.mobilebank"))
        assertFalse(PrivacyGuard.isSensitivePackage("com.android.settings"))

        val raw = "验证码为 582914，联系手机 13812345678，身份证 11010119900101123X，银行卡 6222021234567890"
        val masked = PrivacyGuard.maskSensitiveText(raw)
        assertFalse(masked.contains("582914"))
        assertFalse(masked.contains("13812345678"))
        assertFalse(masked.contains("11010119900101123X"))
        assertFalse(masked.contains("6222021234567890"))
        assertTrue(masked.contains("[已脱敏验证码]"))
        assertTrue(masked.contains("138****5678"))
    }

    @Test
    fun automationScheduler_computesNextDailyTrigger() {
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 26, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val sameDayTrigger = AutomationScheduler.computeNextDailyTriggerMillis("14:30", cal.timeInMillis)
        val sameDayCal = java.util.Calendar.getInstance().apply { timeInMillis = sameDayTrigger }
        assertEquals(26, sameDayCal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(14, sameDayCal.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(30, sameDayCal.get(java.util.Calendar.MINUTE))

        val nextDayTrigger = AutomationScheduler.computeNextDailyTriggerMillis("08:15", cal.timeInMillis)
        val nextDayCal = java.util.Calendar.getInstance().apply { timeInMillis = nextDayTrigger }
        assertEquals(27, nextDayCal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(8, nextDayCal.get(java.util.Calendar.HOUR_OF_DAY))

        val label = AutomationScheduler.formatNextTriggerLabel(TriggerType.DAILY_TIME, "08:30", cal.timeInMillis)
        assertTrue(label.startsWith("下次："))
    }

    @Test
    fun openAiClient_serializesMultimodalVisionPayload() {
        val req = OpenAiChatRequest(
            model = "gpt-4o",
            messages = listOf(
                OpenAiMessageDto(role = "system", content = "sys"),
                OpenAiMessageDto(
                    role = "user",
                    content = "图里有什么",
                    imageDataUrls = listOf("data:image/jpeg;base64,AAAA")
                )
            ),
            stream = true
        )
        val serialized = OpenAiClient.serializeRequestJson(req)
        assertTrue(serialized.contains("\"type\":\"image_url\""))
        assertTrue(serialized.contains("\"url\":\"data:image/jpeg;base64,AAAA\""))
        assertTrue(serialized.contains("\"type\":\"text\""))
        assertTrue(serialized.contains("图里有什么"))
    }

    @Test
    fun attachmentHelper_detectsTextOnlyModels() {
        assertTrue(AttachmentHelper.isLikelyTextOnlyModel("deepseek-chat"))
        assertTrue(AttachmentHelper.isLikelyTextOnlyModel("qwen-plus"))
        assertFalse(AttachmentHelper.isLikelyTextOnlyModel("gpt-4o-mini"))
        assertFalse(AttachmentHelper.isLikelyTextOnlyModel("qwen-vl-max"))
    }

    @Test
    fun automation_oneShotAndTerminationConditions() {
        val tempDir = File.createTempFile("auto_repo_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val repo = AutomationRepository(tempDir)
        val oneShot = AutomationRule(
            id = "r_one",
            name = "半小时后喝水",
            triggerType = TriggerType.ONE_SHOT_TIME,
            triggerValue = "+30m",
            actionPrompt = "提醒喝水",
            enabled = true
        )
        repo.addRule(oneShot)
        val disabled1 = repo.recordExecution("r_one", "半小时后喝水", true, "已提醒")
        assertTrue(disabled1)
        assertFalse(repo.getRule("r_one")!!.enabled)
        assertEquals(1, repo.getRule("r_one")!!.runCount)
        assertTrue(repo.queryLogs("半小时", 5).first().summary.contains("自动停用"))

        val maxRunRule = AutomationRule(
            id = "r_max",
            name = "限次规则",
            triggerType = TriggerType.DAILY_TIME,
            triggerValue = "09:00",
            actionPrompt = "测试",
            enabled = true,
            maxRuns = 2
        )
        repo.addRule(maxRunRule)
        assertFalse(repo.recordExecution("r_max", "限次规则", true, "第1次"))
        assertTrue(repo.getRule("r_max")!!.enabled)
        assertTrue(repo.recordExecution("r_max", "限次规则", true, "第2次"))
        assertFalse(repo.getRule("r_max")!!.enabled)

        val baseNow = 1_798_272_000_000L
        val thirtyMinTrigger = AutomationScheduler.computeOneShotTriggerMillis("+30m", baseNow)
        assertEquals(baseNow + 30 * 60_000L, thirtyMinTrigger)
    }

    @Test
    fun memoryRepository_auditTrailAndDeletion() {
        val tempDir = File.createTempFile("mem_audit_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val repo = MemoryRepository(tempDir)
        val m1 = repo.addMemory("喝美式不加糖", MemoryCategory.PREFERENCE, reason = "用户在对话中提到")
        repo.addMemory("每周三踢球", MemoryCategory.EVENT, reason = "日程规划")
        repo.updateProfileField("sleepHabit", "23:30前休息", reason = "作息沟通")

        val audit = repo.formatAuditSnapshot()
        assertTrue(audit.contains("作息沟通"))
        assertTrue(audit.contains("用户在对话中提到"))
        assertTrue(audit.contains(m1.id))

        val removed = repo.deleteMemoryByIdOrKeyword("美式")
        assertEquals(1, removed.size)
        assertEquals(1, repo.memories.value.size)

        repo.clearProfileField("sleepHabit", reason = "博士要求清除")
        assertEquals("待观察", repo.profile.value.sleepHabit)
        assertEquals(2, repo.profile.value.auditTrail.size)
    }

    @Test
    fun planRepository_coldStartCreateUpdateAndPromptBlock() {
        val tempDir = File.createTempFile("plan_repo_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val file = File(tempDir, "agent_plans.json").apply { deleteOnExit() }
        val repo = PlanRepository(file)
        val plan = repo.createPlan("查天气并安排提醒", listOf("查北京天气", "设明早提醒"))
        assertEquals("ACTIVE", plan.status)
        assertTrue(repo.buildActivePlanPromptBlock().contains("查北京天气"))

        val updated1 = repo.updateStep(plan.id, 1, PlanStepStatus.DONE, "晴 5°C")
        assertEquals("ACTIVE", updated1?.status)
        val updated2 = repo.updateStep(plan.id, 2, PlanStepStatus.DONE, "已建明早08:00定时")
        assertEquals("COMPLETED", updated2?.status)

        val reloaded = PlanRepository(file)
        assertEquals(1, reloaded.plans.value.size)
        assertEquals("COMPLETED", reloaded.plans.value.first().status)
    }

    @Test
    fun usageRepository_tracksTokensAndEstimatesCost() {
        val tempDir = File.createTempFile("usage_repo_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val file = File(tempDir, "usage_stats.json").apply { deleteOnExit() }
        val repo = UsageRepository(file)
        val s1 = repo.recordUsage(1000, 500, dateKey = "2026-12-27")
        assertEquals(1, s1.todayRequests)
        assertEquals(1500L, s1.todayTotalTokens)

        val s2 = repo.recordUsage(500, 250, dateKey = "2026-12-28")
        assertEquals(1, s2.todayRequests)
        assertEquals(750L, s2.todayTotalTokens)
        assertEquals(2, s2.totalRequests)
        assertEquals(2250L, s2.totalTokens)
        assertTrue(UsageRepository.estimateCostCny("deepseek-chat", 1_000_000, 1_000_000) > 9.0)
    }

    @Test
    fun actionSafetyGuard_classifiesThreeRiskLevels() {
        assertEquals(RiskLevel.SAFE, ActionSafetyGuard.classifyActionRisk("搜索", "com.android.settings").first)
        assertEquals(
            RiskLevel.REQUIRE_CONFIRMATION,
            ActionSafetyGuard.classifyActionRisk("立即支付", "com.taobao.taobao").first
        )
        assertEquals(
            RiskLevel.HARD_BLOCK,
            ActionSafetyGuard.classifyActionRisk("转账", "com.eg.android.AlipayGphone").first
        )
    }

    @Test
    fun quietHoursGuard_handlesOvernightAndDaytimeRanges() {
        assertTrue(QuietHoursGuard.isInQuietHours(hourOfDay = 23, startHour = 23, endHour = 7))
        assertTrue(QuietHoursGuard.isInQuietHours(hourOfDay = 3, startHour = 23, endHour = 7))
        assertFalse(QuietHoursGuard.isInQuietHours(hourOfDay = 7, startHour = 23, endHour = 7))
        assertFalse(QuietHoursGuard.isInQuietHours(hourOfDay = 14, startHour = 23, endHour = 7))

        assertTrue(QuietHoursGuard.isInQuietHours(hourOfDay = 13, startHour = 12, endHour = 14))
        assertFalse(QuietHoursGuard.isInQuietHours(hourOfDay = 15, startHour = 12, endHour = 14))
        assertFalse(QuietHoursGuard.isInQuietHours(hourOfDay = 10, startHour = 10, endHour = 10))
        assertEquals("23:00 - 07:00", QuietHoursGuard.formatQuietRange(23, 7))
    }

    @Test
    fun memoryRepository_eventExpiryAutoHibernatesAndPrunes() {
        val tempDir = File.createTempFile("mem_expiry_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val repo = MemoryRepository(tempDir)
        val now = System.currentTimeMillis()
        val pastItem = repo.addMemory(
            content = "已设叫醒",
            category = MemoryCategory.EVENT,
            expiresAt = now - 60_000L
        )
        val futureItem = repo.addMemory(
            content = "明天开会",
            category = MemoryCategory.EVENT,
            expiresAt = now + 3_600_000L
        )
        assertTrue(pastItem.isExpired(now))
        assertFalse(futureItem.isExpired(now))

        val contextBlock = MemoryRepository.formatContextBlock(UserProfile(), repo.memories.value, now)
        assertFalse(contextBlock.contains("已设叫醒"))
        assertTrue(contextBlock.contains("明天开会"))

        val pruned = repo.pruneExpiredMemories(now)
        assertEquals(1, pruned)
        assertEquals(1, repo.memories.value.size)
        assertEquals("明天开会", repo.memories.value.first().content)
    }

    @Test
    fun automationRepository_detectsConflictsAndRetryAutoDisable() {
        val tempDir = File.createTempFile("auto_retry_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val repo = AutomationRepository(tempDir)
        val morning = AutomationRule(
            id = "r1",
            name = "早间提醒",
            triggerType = TriggerType.DAILY_TIME,
            triggerValue = "08:00",
            actionPrompt = "汇报天气",
            maxRetries = 1,
            retryDelayMinutes = 3
        )
        repo.addRule(morning)

        val candidateSameTime = AutomationRule(
            id = "r2",
            name = "第二早报",
            triggerType = TriggerType.DAILY_TIME,
            triggerValue = "08:02",
            actionPrompt = "新闻"
        )
        assertEquals(1, repo.detectConflicts(candidateSameTime).size)

        val firstFail = repo.recordFailureWithRetryPolicy("r1", "早间提醒", "网络超时")
        assertTrue(firstFail.shouldRetry)
        assertFalse(firstFail.autoDisabled)
        assertEquals(3, firstFail.retryDelayMinutes)
        assertTrue(repo.getRule("r1")?.enabled == true)

        val secondFail = repo.recordFailureWithRetryPolicy("r1", "早间提醒", "仍无网络")
        assertFalse(secondFail.shouldRetry)
        assertTrue(secondFail.autoDisabled)
        assertFalse(repo.getRule("r1")?.enabled == true)
    }

    @Test
    fun automationScheduler_detectsAmbiguousDateText() {
        assertTrue(AutomationScheduler.containsAmbiguousDateText("明天 08:00"))
        assertTrue(AutomationScheduler.containsAmbiguousDateText("8号 08:00"))
        assertFalse(AutomationScheduler.containsAmbiguousDateText("2026-12-28 08:00"))
        assertFalse(AutomationScheduler.containsAmbiguousDateText("+30m"))
        val nowMillis = java.util.Calendar.getInstance().apply {
            set(2026, 11, 27, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val resolved = AutomationScheduler.formatExactResolvedDateTime(
            TriggerType.ONE_SHOT_TIME,
            "2026-12-28 08:00",
            nowMillis = nowMillis
        )
        assertTrue(resolved.contains("2026-12-28"))
        assertTrue(resolved.contains("08:00"))
        assertTrue(resolved.contains("周"))
    }

    @Test
    fun actionSafetyGuard_coordinateFallbackWhenEmptyAndTrustKey() {
        val fallback = ActionSafetyGuard.formatScreenNodes(
            packageName = "com.example.webview",
            nodes = emptyList(),
            screenWidth = 1080,
            screenHeight = 2400
        )
        assertTrue(fallback.contains("坐标与截图回退指引"))
        assertTrue(fallback.contains("tap_screen"))

        val key = ActionSafetyGuard.buildActionTrustKey("立即支付 99 元", "com.taobao.taobao")
        assertEquals("com.taobao.taobao|立即支付", key)
    }

    @Test
    fun automationScheduler_rejectsPastOneShotAndNormalizesFormats() {
        val nowCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 27, 10, 20, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val now = nowCal.timeInMillis

        // Past year/date must NEVER clamp to now + 5s!
        val pastRes = AutomationScheduler.parseOneShotTrigger("2025-12-28 08:00", now)
        assertEquals(null, pastRes.triggerAtMillis)
        assertTrue(pastRes.error?.contains("早于当前时间") == true)
        assertEquals(-1L, AutomationScheduler.computeOneShotTriggerMillis("2025-12-28 08:00", now))

        // Invalid text must fail instead of falling back to daily time
        val invalidRes = AutomationScheduler.parseOneShotTrigger("下礼拜早点叫我", now)
        assertEquals(null, invalidRes.triggerAtMillis)
        assertTrue(invalidRes.error?.contains("无法解析") == true)

        // ISO T-separator & seconds should normalize cleanly for future datetime
        val isoRes = AutomationScheduler.parseOneShotTrigger("2026-12-28T08:00:00", now)
        assertEquals(null, isoRes.error)
        assertEquals("2026-12-28 08:00", isoRes.normalizedValue)
        assertTrue((isoRes.triggerAtMillis ?: 0L) > now + 20 * 3_600_000L)

        // Relative +30m should resolve to 10:50 on same day
        val relRes = AutomationScheduler.parseOneShotTrigger("+30m", now)
        assertEquals(null, relRes.error)
        assertEquals("2026-12-27 10:50", relRes.normalizedValue)
    }

    @Test
    fun automationRepository_preventsDuplicateConcurrentExecutionAndPreservesRuleOnTestRun() {
        val tempDir = File.createTempFile("dup_guard_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val repo = AutomationRepository(tempDir)
        val oneShot = AutomationRule(
            id = "r_wake",
            name = "明早叫醒",
            triggerType = TriggerType.ONE_SHOT_TIME,
            triggerValue = "2026-12-28 08:00",
            scheduledTriggerAt = 2_000_000_000_000L,
            actionPrompt = "叫醒博士",
            enabled = true,
            maxRuns = 1,
            stopOnSuccess = true
        )
        repo.addRule(oneShot)

        // Test run must NOT consume runCount or disable the formal one-shot rule
        val testAcquired = repo.tryBeginExecution("r_wake", isTestRun = true)
        assertTrue(testAcquired != null)
        // Concurrent acquisition while in-flight must be blocked
        assertEquals(null, repo.tryBeginExecution("r_wake", isTestRun = false))
        repo.recordTestExecution("r_wake", "明早叫醒", true, "通道正常")
        repo.finishExecution("r_wake")

        assertTrue(repo.getRule("r_wake")?.enabled == true)
        assertEquals(0, repo.getRule("r_wake")?.runCount)

        // Real execution pre-disables one-shot rule atomically
        val realAcquired = repo.tryBeginExecution("r_wake", isTestRun = false)
        assertTrue(realAcquired != null)
        assertFalse(repo.getRule("r_wake")?.enabled == true)
        repo.recordExecution("r_wake", "明早叫醒", true, "已发送叫醒")
        repo.finishExecution("r_wake")
        assertEquals(1, repo.getRule("r_wake")?.runCount)

        // Subsequent trigger attempts are blocked
        assertEquals(null, repo.tryBeginExecution("r_wake", isTestRun = false))
    }

    @Test
    fun memoryRepository_autoExpiresDateMemoriesAnyCategoryAndOnRuleDelete() {
        val tempDir = File.createTempFile("mem_rule_sync_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val repo = MemoryRepository(tempDir)
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 27, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val item = repo.addMemory(
            content = "当前已设：一次性叫醒 12-28 08:00",
            category = MemoryCategory.FACT,
            reason = "设置叫醒",
            relatedRuleId = "r_wake"
        )
        // Even as FACT, explicit MM-dd HH:mm should auto-assign expiry ~ 2h after target time
        assertTrue(item.expiresAt != null)

        // Deleting/disabling rule immediately expires linked memories
        val expiredCount = repo.expireMemoriesForRule("r_wake", "一次性叫醒", cal.timeInMillis)
        assertEquals(1, expiredCount)
        assertTrue(repo.memories.value.first().isExpired(cal.timeInMillis))
        val promptBlock = MemoryRepository.formatContextBlock(UserProfile(), repo.memories.value, cal.timeInMillis)
        assertFalse(promptBlock.contains("一次性叫醒"))
    }

    @Test
    fun localVisionHelper_formatsOcrAndQrWithMaskingAndVisionRouting() {
        val result = LocalVisionResult(
            fullText = "验证码 482910\n顺丰取件码 12-34",
            lines = listOf(
                OcrLineBlock("验证码 482910", 540, 620),
                OcrLineBlock("手机 13812345678", 540, 720)
            ),
            qrCodes = listOf("https://example.com/qr?token=abc"),
            imageWidth = 1080,
            imageHeight = 2400
        )
        val summary = LocalVisionHelper.formatVisionSummary(result, includeCoords = true, maskSensitive = true)
        assertTrue(summary.contains("二维码"))
        assertTrue(summary.contains("https://example.com/qr?token=abc"))
        assertTrue(summary.contains("@(540,620)"))
        assertFalse(summary.contains("482910"))
        assertFalse(summary.contains("13812345678"))
        assertTrue(summary.contains("[已脱敏验证码]"))
        assertTrue(summary.contains("138****5678"))

        // DeepSeek text-only with optional vision model configured -> routes to vision model
        val dsWithVision = ApiConfig(
            baseUrl = "https://api.deepseek.com/v1",
            apiKey = "sk-main",
            modelName = "deepseek-chat",
            visionBaseUrl = "https://open.bigmodel.cn/api/paas/v4",
            visionApiKey = "sk-vis",
            visionModelName = "glm-4v-flash"
        )
        val routed = AttachmentHelper.resolveVisionApiConfig(dsWithVision)
        assertEquals("glm-4v-flash", routed?.modelName)
        assertEquals("https://open.bigmodel.cn/api/paas/v4", routed?.baseUrl)

        // DeepSeek without auxiliary vision model -> returns null (uses local OCR)
        val dsNoVision = ApiConfig(baseUrl = "https://api.deepseek.com/v1", apiKey = "sk-main", modelName = "deepseek-chat")
        assertEquals(null, AttachmentHelper.resolveVisionApiConfig(dsNoVision))

        // GPT-4o primary model -> resolves directly to primary config
        val gpt4o = ApiConfig(baseUrl = "https://api.openai.com/v1", apiKey = "sk-oa", modelName = "gpt-4o-mini")
        assertEquals("gpt-4o-mini", AttachmentHelper.resolveVisionApiConfig(gpt4o)?.modelName)
    }

    @Test
    fun attachmentHelper_expandedTextOnlyModelDetection() {
        assertTrue(AttachmentHelper.isLikelyTextOnlyModel("deepseek-v3-250324"))
        assertTrue(AttachmentHelper.isLikelyTextOnlyModel("kimi-k2"))
        assertTrue(AttachmentHelper.isLikelyTextOnlyModel("glm-4-flash"))
        assertTrue(AttachmentHelper.isLikelyTextOnlyModel("doubao-pro-32k"))
        assertTrue(AttachmentHelper.isLikelyTextOnlyModel("Qwen/Qwen2.5-72B-Instruct"))
        assertFalse(AttachmentHelper.isLikelyTextOnlyModel("glm-4v-flash"))
        assertFalse(AttachmentHelper.isLikelyTextOnlyModel("Qwen/Qwen2.5-VL-72B-Instruct"))
        assertFalse(AttachmentHelper.isLikelyTextOnlyModel("gpt-4o"))
        assertFalse(AttachmentHelper.isLikelyTextOnlyModel("gemini-2.5-flash"))
    }

    @Test
    fun chatRepository_updatesAttachmentPreviewAndListsRecentImages() {
        val tempDir = File.createTempFile("chat_attach_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val sessionsFile = File(tempDir, "chat_sessions.json").apply { deleteOnExit() }
        val repo = ChatRepository(sessionsFile)
        val userMsg = ChatMessage(
            id = "u1",
            role = "user",
            content = "看下这两张图",
            attachments = listOf(
                ChatAttachment(AttachmentKind.IMAGE, "first.jpg", localPath = "/tmp/first.jpg"),
                ChatAttachment(AttachmentKind.IMAGE, "second.jpg", localPath = "/tmp/second.jpg")
            )
        )
        repo.append(userMsg)
        repo.updateMessageAttachments(
            "u1",
            listOf(
                ChatAttachment(AttachmentKind.IMAGE, "first.jpg", previewText = "OCR_FIRST", localPath = "/tmp/first.jpg"),
                ChatAttachment(AttachmentKind.IMAGE, "second.jpg", previewText = "OCR_SECOND", localPath = "/tmp/second.jpg")
            )
        )

        val reloaded = ChatRepository(sessionsFile)
        val recentImgs = reloaded.findRecentImageAttachments()
        assertEquals(2, recentImgs.size)
        assertEquals("second.jpg", recentImgs.first().name)
        assertEquals("OCR_SECOND", recentImgs.first().previewText)
        assertEquals("OCR_FIRST", recentImgs[1].previewText)
    }

    @Test
    fun localVisionHelper_surfacesOcrErrorTransparently() {
        val errResult = LocalVisionResult(
            fullText = "",
            lines = emptyList(),
            qrCodes = emptyList(),
            imageWidth = 1080,
            imageHeight = 2400,
            ocrError = "模型加载失败"
        )
        val summary = LocalVisionHelper.formatVisionSummary(errResult, includeCoords = false, maskSensitive = true)
        assertTrue(summary.contains("【本地离线 OCR 异常】模型加载失败"))
    }

    @Test
    fun attachmentHelper_computesScaledDimensionsAndSampleSize() {
        // Tall 1080x2400 screenshot under 2048px preserves readable 921px width
        val (w2048, h2048) = AttachmentHelper.computeScaledDimensions(1080, 2400, 2048)
        assertEquals(921, w2048)
        assertEquals(2048, h2048)

        // Under 1024px for API payload
        val (w1024, h1024) = AttachmentHelper.computeScaledDimensions(1080, 2400, 1024)
        assertEquals(460, w1024)
        assertEquals(1024, h1024)

        // Small image stays untouched
        assertEquals(800 to 600, AttachmentHelper.computeScaledDimensions(800, 600, 2048))
        assertEquals(1, AttachmentHelper.computeSampleSize(1080, 2400, 2048))
        assertEquals(2, AttachmentHelper.computeSampleSize(4500, 6000, 2048))
    }

    @Test
    fun agentEngine_compactsOlderHistoryWhilePreservingRecentTurnsAndImagePaths() {
        val longOldText = "A".repeat(900)
        val longOldOcr = "OCR_LINE_".repeat(50)
        val recentText = "B".repeat(900)
        val msgs = listOf(
            ChatMessage(
                id = "u0",
                role = "user",
                content = longOldText,
                attachments = listOf(
                    ChatAttachment(
                        kind = AttachmentKind.IMAGE,
                        name = "old_shot.jpg",
                        previewText = longOldOcr,
                        localPath = "/cache/old_shot.jpg"
                    )
                )
            ),
            ChatMessage(id = "a0", role = "assistant", content = longOldText),
            ChatMessage(id = "u1", role = "user", content = recentText),
            ChatMessage(id = "a1", role = "assistant", content = recentText)
        )
        val compacted = AgentEngine.compactHistoryMessages(
            recent = msgs,
            currentUserMsgId = null,
            visionAugmentations = "",
            currentFiles = emptyList(),
            currentImages = emptyList(),
            primarySupportsVision = false
        )
        assertEquals(4, compacted.size)
        // Older turns compacted, while keeping /cache/old_shot.jpg path for read_image
        assertTrue(compacted[0].content!!.contains("较早对话已精简"))
        assertTrue(compacted[0].content!!.contains("/cache/old_shot.jpg"))
        assertTrue(compacted[0].content!!.contains("历史图片文字已折叠"))
        assertTrue(compacted[1].content!!.contains("较早对话已精简"))
        // Latest 2 messages remain untruncated
        assertEquals(900, compacted[2].content!!.length)
        assertEquals(900, compacted[3].content!!.length)
    }

    @Test
    fun memoryRepository_reconcilesStaleRuleMemoriesAndSupportsPersonalityFields() {
        val tempDir = File.createTempFile("mem_reconcile_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val repo = MemoryRepository(tempDir)
        repo.addMemory("当前已设：一次性叫醒 12-28 08:00", MemoryCategory.EVENT, relatedRuleId = "r_missing")
        repo.addMemory("只要一次性叫醒偏好", MemoryCategory.PREFERENCE)
        repo.updateProfileField("personality", "INTJ-A", reason = "用户告知 MBTI")
        repo.updateProfileField("customTags", "夜猫子,工程控", reason = "个人标签")

        assertEquals("INTJ-A", repo.profile.value.personality)
        assertEquals("夜猫子,工程控", repo.profile.value.customTags)

        // 0 active rules -> stale scheduled memory must auto-expire while pure preference stays active
        val expiredCount = repo.reconcileWithActiveRules(emptyList())
        assertEquals(1, expiredCount)
        val tiered = repo.buildTieredContextBlock("明天穿搭建议")
        assertFalse(tiered.contains("12-28 08:00"))
        assertTrue(tiered.contains("只要一次性叫醒偏好"))
        assertTrue(tiered.contains("INTJ-A"))
        assertTrue(tiered.contains("夜猫子,工程控"))
    }

    @Test
    fun evolutionRepository_selectsQueryRelevantLessonsToSaveTokens() {
        val lessons = listOf(
            EvolutionLesson("l1", LessonCategory.STYLE_PREF, "回复直接给要点不啰嗦", hitCount = 3),
            EvolutionLesson("l2", LessonCategory.ACTION_TIP, "打开B站先点右上角跳过广告"),
            EvolutionLesson("l3", LessonCategory.PITFALL, "高德地图搜索框需要点一次再输入"),
            EvolutionLesson("l4", LessonCategory.ACTION_TIP, "网易云音乐每日推荐入口在首页"),
            EvolutionLesson("l5", LessonCategory.PITFALL, "外卖软件弹窗先点暂不更新"),
            EvolutionLesson("l6", LessonCategory.ACTION_TIP, "淘宝购物车结算前先核对地址"),
            EvolutionLesson("l7", LessonCategory.ACTION_TIP, "相册打不开图片可用截屏读字替代")
        )
        val selected = EvolutionRepository.selectRelevantLessons(lessons, "帮我打开B站跳过广告", maxItems = 4)
        assertEquals(4, selected.size)
        assertTrue(selected.any { it.id == "l1" }) // top STYLE_PREF kept
        assertTrue(selected.any { it.id == "l2" }) // query-relevant B站 hit
    }

    @Test
    fun automationRepository_archivesOneShotOnSuccessAndArchivesAllDisabled() {
        val tempDir = File.createTempFile("auto_archive_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val repo = AutomationRepository(tempDir)
        repo.addRule(
            AutomationRule(
                id = "r_once",
                name = "一次性早起",
                triggerType = TriggerType.ONE_SHOT_TIME,
                triggerValue = "2026-12-28 08:00",
                actionPrompt = "叫醒"
            )
        )
        repo.addRule(
            AutomationRule(
                id = "r_off",
                name = "停用规则A",
                triggerType = TriggerType.DAILY_TIME,
                triggerValue = "09:00",
                actionPrompt = "a",
                enabled = false
            )
        )
        repo.addRule(
            AutomationRule(
                id = "r_on",
                name = "启用规则B",
                triggerType = TriggerType.DAILY_TIME,
                triggerValue = "10:00",
                actionPrompt = "b",
                enabled = true
            )
        )

        // One-shot rule auto-archives on success
        repo.recordExecution("r_once", "一次性早起", success = true, summary = "已唤醒")
        assertTrue(repo.getRule("r_once")?.archived == true)
        assertFalse(repo.getRule("r_once")?.enabled == true)

        // Archiving disabled rules archives default/disabled rules while keeping active rules untouched
        val archivedCount = repo.archiveAllDisabled()
        assertTrue(archivedCount >= 1)
        assertTrue(repo.getRule("r_off")?.archived == true)
        assertFalse(repo.getRule("r_on")?.archived == true)
        assertTrue(repo.buildActiveRulesPromptBlock().contains("启用规则B"))
        assertFalse(repo.buildActiveRulesPromptBlock().contains("一次性早起"))
    }

    @Test
    fun skillRepository_matchesTriggerKeywordsForDiscovery() {
        val skills = listOf(
            CustomSkill(
                id = "s_weather",
                name = "城市实时天气速查",
                description = "查天气气温",
                type = SkillType.HTTP_TEMPLATE,
                triggerKeywords = "天气,气温,穿搭,下雨",
                content = "https://wttr.in/{{city}}"
            ),
            CustomSkill(
                id = "s_reply",
                name = "高情商回复润色",
                description = "婉拒和润色",
                type = SkillType.PROMPT_TOOL,
                triggerKeywords = "润色,婉拒,高情商,回复",
                content = "润色"
            )
        )
        val weatherMatches = SkillRepository.matchSkillsForQuery(skills, "今天北京天气适合什么穿搭", limit = 2)
        assertEquals(1, weatherMatches.size)
        assertEquals("s_weather", weatherMatches.first().id)

        val replyMatches = SkillRepository.matchSkillsForQuery(skills, "帮我高情商婉拒一下同事", limit = 2)
        assertEquals(1, replyMatches.size)
        assertEquals("s_reply", replyMatches.first().id)
    }

    @Test
    fun automationRepository_cascadesRuleDisableAndDeleteToMemoryAndRecordsReason() {
        val tempDir = File.createTempFile("cascade_rule_mem_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val autoRepo = AutomationRepository(tempDir)
        val memRepo = MemoryRepository(tempDir)
        autoRepo.onRulesChanged = { rules -> memRepo.reconcileWithActiveRules(rules) }

        val r1 = autoRepo.addRule(
            AutomationRule(
                id = "rule_wake_1",
                name = "一次性早八提醒",
                triggerType = TriggerType.ONE_SHOT_TIME,
                triggerValue = "2026-12-28 08:00",
                actionPrompt = "叫醒博士"
            )
        )
        memRepo.addMemory(
            content = "已设 12-28 08:00 早起提醒",
            category = MemoryCategory.EVENT,
            reason = "用户设定叫醒",
            relatedRuleId = r1.id
        )
        assertFalse(memRepo.memories.value.first().isExpired())

        // Disabling rule records disabledReason, logs event, and cascades expiry to linked memory
        autoRepo.toggleRule(r1.id, false, reason = "用户临时取消")
        assertEquals("用户临时取消", autoRepo.getRule(r1.id)?.disabledReason)
        assertTrue(autoRepo.logs.value.any { it.ruleId == r1.id && it.summary.contains("用户临时取消") })
        val expiredMem = memRepo.memories.value.first()
        assertTrue(expiredMem.isExpired())
        assertTrue(expiredMem.reason.contains("关联规则已删除/停用"))

        // Re-enable rule and test delete cascade as well
        autoRepo.toggleRule(r1.id, true)
        assertEquals("", autoRepo.getRule(r1.id)?.disabledReason)
        memRepo.addMemory("第二条关联提醒", MemoryCategory.EVENT, relatedRuleId = r1.id)
        autoRepo.deleteRule(r1.id)
        assertTrue(memRepo.memories.value.all { it.isExpired() })
    }

    @Test
    fun memoryRepository_deduplicatesSimilarMemoriesAndSkipsProfileDuplicates() {
        val tempDir = File.createTempFile("mem_dedup_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        // Seed duplicate legacy memories directly in memory.json
        val rawJson = """
            [
              {"id":"m1","category":"FACT","content":"用户MBTI性格是ENTP，思维跳跃","reason":"对话提及","createdAt":4000},
              {"id":"m2","category":"FACT","content":"MBTI是ENTP型人格","reason":"画像补充","createdAt":3000},
              {"id":"m3","category":"PREFERENCE","content":"平时喜欢用网易云听摇滚和纯音乐","reason":"聊到歌单","createdAt":2000},
              {"id":"m4","category":"PREFERENCE","content":"平时喜欢用网易云听纯音乐","reason":"闲聊","createdAt":1000}
            ]
        """.trimIndent()
        File(tempDir, "memory.json").writeText(rawJson)

        val repo = MemoryRepository(tempDir)
        assertEquals(4, repo.memories.value.size)

        val mergedCount = repo.deduplicateAndMergeMemories()
        assertEquals(2, mergedCount)
        assertEquals(2, repo.memories.value.size)

        // Adding another overlapping memory merges in-place instead of growing count
        repo.addMemory("MBTI为ENTP型", MemoryCategory.FACT, reason = "再次确认")
        assertEquals(2, repo.memories.value.size)

        // Once personality & interests are stored on profile, tiered context skips double-injecting those memories
        repo.updateProfileField("personality", "ENTP", reason = "整理画像")
        repo.updateProfileField("interests", "平时喜欢用网易云听摇滚和纯音乐", reason = "整理画像")
        repo.addMemory("对咖啡因敏感，下午不喝浓缩", MemoryCategory.PREFERENCE)

        val contextBlock = repo.buildTieredContextBlock("推荐今晚听的歌", maxMemories = 8)
        assertTrue(contextBlock.contains("ENTP")) // present in profile summary
        assertTrue(contextBlock.contains("对咖啡因敏感")) // non-duplicate memory kept
        assertFalse(contextBlock.contains("MBTI性格是ENTP")) // duplicate skipped
    }

    @Test
    fun toolRegistry_prunesToolsByIntentAndLiteModeControlsContext() {
        val dummyNames = listOf(
            "get_device_status", "save_memory", "update_user_profile", "delete_memory",
            "list_memories_and_profile", "send_notification", "create_automation_rule",
            "list_automation_rules", "run_skill", "list_skills", "get_usage_stats",
            "open_app", "click_node", "read_screen", "read_image", "capture_screen_ocr",
            "fetch_webpage", "create_skill", "archive_automation_rule", "update_quiet_hours"
        )
        val allDefs = dummyNames.map {
            OpenAiToolDefDto(function = OpenAiFunctionDefDto(name = it, description = "desc", parameters = JsonObject(emptyMap())))
        }

        val casualLite = ToolRegistry.selectToolsForContext(
            allTools = allDefs,
            queryText = "晚安今天好累",
            hasImagesInConversation = false,
            hasGuiHistory = false,
            isLiteMode = true,
            isAutonomous = false
        ).map { it.function.name }
        assertTrue("get_device_status" in casualLite)
        assertFalse("click_node" in casualLite)
        assertFalse("read_image" in casualLite)

        val guiTools = ToolRegistry.selectToolsForContext(
            allTools = allDefs,
            queryText = "帮我打开微信查看消息",
            hasImagesInConversation = false,
            hasGuiHistory = false,
            isLiteMode = false,
            isAutonomous = false
        ).map { it.function.name }
        assertTrue("open_app" in guiTools)
        assertTrue("click_node" in guiTools)

        val cfg = ApiConfig(dailyBudgetCny = 2.0, autoLiteModeOnBudget = true, forceLiteMode = false)
        assertFalse(AgentEngine.isLiteModeActive(cfg, 1.5))
        assertTrue(AgentEngine.isLiteModeActive(cfg, 2.2))
        assertTrue(AgentEngine.isLiteModeActive(cfg.copy(forceLiteMode = true), 0.1))

        val messages = (1..5).map { i ->
            ChatMessage(id = "m$i", role = if (i % 2 == 1) "user" else "assistant", content = "第${i}轮" + "x".repeat(250))
        }
        val liteHistory = AgentEngine.compactHistoryMessages(
            recent = messages,
            currentUserMsgId = "m5",
            visionAugmentations = "",
            currentFiles = emptyList(),
            currentImages = emptyList(),
            primarySupportsVision = false,
            isLiteMode = true
        )
        // Older 3 turns collapsed into 1 rolling summary + 2 latest turns = 3 DTOs
        assertEquals(3, liteHistory.size)
        assertTrue(liteHistory.first().content!!.startsWith("[较早对话摘要]"))
    }

    @Test
    fun skillRepository_backfillsImageSkillAndExtractsCityFromProfile() {
        val tempDir = File.createTempFile("skill_backfill_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val skillsFile = File(tempDir, "custom_skills.json")
        val legacySkills = """
            [
              {
                "id": "skill_weather_wttr",
                "name": "城市实时天气速查",
                "description": "查天气",
                "type": "HTTP_TEMPLATE",
                "parametersSchema": "city (旧描述)",
                "content": "https://wttr.in/{{city}}?format=3&lang=zh",
                "version": 1
              },
              {
                "id": "skill_tactful_reply",
                "name": "高情商回复润色",
                "description": "润色",
                "type": "PROMPT_TOOL",
                "content": "润色 {{draft}}",
                "version": 1
              }
            ]
        """.trimIndent()
        skillsFile.writeText(legacySkills)

        val repo = SkillRepository(skillsFile)
        assertEquals(3, repo.skills.value.size)
        assertNotNull(repo.findByNameOrId("skill_image_extract"))
        assertTrue(repo.findByNameOrId("skill_weather_wttr")!!.parametersSchema.contains("常驻城市"))
        assertTrue(File(tempDir, "skills_builtin_ver.txt").readText().trim() == "2")

        // If user intentionally deletes the image skill later, next launch respects deletion
        assertTrue(repo.deleteSkill("skill_image_extract"))
        val reloaded = SkillRepository(skillsFile)
        assertEquals(2, reloaded.skills.value.size)
        assertNull(reloaded.findByNameOrId("skill_image_extract"))

        // City extraction helper
        assertNull(ToolRegistry.extractCityFromFrequentPlaces("待观察"))
        assertNull(ToolRegistry.extractCityFromFrequentPlaces("暂无"))
        assertEquals("上海", ToolRegistry.extractCityFromFrequentPlaces("上海, 家里"))
        assertEquals("杭州", ToolRegistry.extractCityFromFrequentPlaces("常驻杭州"))
    }

    @Test
    fun memoryRepository_addMemoryWithReceiptReportsCreateAndMergeDetails() {
        val tempDir = File.createTempFile("mem_receipt_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val repo = MemoryRepository(tempDir)
        val created = repo.addMemoryWithReceipt(
            content = "用户MBTI是ENTP",
            category = MemoryCategory.FACT,
            reason = "自我介绍"
        )
        assertFalse(created.merged)
        assertNull(created.mergedFromId)
        assertTrue(created.item.id.startsWith("mem_"))

        val merged = repo.addMemoryWithReceipt(
            content = "博士MBTI性格是ENTP，偏好开放探讨",
            category = MemoryCategory.FACT,
            reason = "补充细节"
        )
        assertTrue(merged.merged)
        assertEquals(created.item.id, merged.mergedFromId)
        assertEquals("用户MBTI是ENTP", merged.previousContent)
        assertEquals(1, repo.memories.value.size)
        assertTrue(merged.item.reason.contains("自我介绍"))
        assertTrue(merged.item.reason.contains("补充细节"))
    }

    @Test
    fun deviceStatusHelper_notificationReceiptIncludesDeliveredSuppressedReason() {
        val suppressedRes = NotificationDispatchResult(
            delivered = false,
            suppressed = true,
            reason = "quiet_hours_asleep",
            message = "处于安静免打扰时段 (23:00-07:00) 且屏幕已休眠，已静默记录未弹出通知：早报"
        )
        val receipt = suppressedRes.toToolReceipt()
        assertTrue(receipt.contains("delivered=false"))
        assertTrue(receipt.contains("suppressed=true"))
        assertTrue(receipt.contains("reason=quiet_hours_asleep"))

        val sentRes = NotificationDispatchResult(
            delivered = true,
            suppressed = false,
            reason = "delivered",
            message = "已发送系统通知：提醒 - 出门"
        )
        val sentReceipt = sentRes.toToolReceipt()
        assertTrue(sentReceipt.contains("delivered=true"))
        assertTrue(sentReceipt.contains("suppressed=false"))
        assertTrue(sentReceipt.contains("reason=delivered"))
    }

    @Test
    fun usageAndBudget_rolloverSnapshotHardFuseAndCompactSkillsIndex() {
        val stale = UsageStats(
            todayDate = "2020-01-01",
            todayRequests = 120,
            todayPromptTokens = 500_000L,
            todayCompletionTokens = 10_000L,
            totalRequests = 120,
            totalPromptTokens = 500_000L,
            totalCompletionTokens = 10_000L
        )
        val todayRolled = UsageRepository.snapshotForToday(stale)
        assertEquals(0, todayRolled.todayRequests)
        assertEquals(0L, todayRolled.todayTotalTokens)
        assertEquals(120, todayRolled.totalRequests)
        assertEquals("2.76", UsageRepository.formatCny(2.7636))
        assertEquals("0.0054", UsageRepository.formatCny(0.0054))

        val fuseOffCfg = ApiConfig(dailyBudgetCny = 2.0, hardBudgetFuseEnabled = false)
        assertFalse(AgentEngine.isHardBudgetFuseTripped(fuseOffCfg, 2.76))
        val fuseOnCfg = ApiConfig(dailyBudgetCny = 2.0, hardBudgetFuseEnabled = true)
        assertFalse(AgentEngine.isHardBudgetFuseTripped(fuseOnCfg, 1.99))
        assertTrue(AgentEngine.isHardBudgetFuseTripped(fuseOnCfg, 2.0))

        val tempDir = File.createTempFile("compact_skill_idx", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val skillRepo = SkillRepository(File(tempDir, "skills.json"))
        val compactIndex = skillRepo.buildCompactSkillsIndex()
        assertTrue(compactIndex.contains("skill_weather_wttr:城市实时天气速查(city)"))
        assertTrue(compactIndex.contains("skill_tactful_reply:高情商回复润色(draft,tone)"))
        assertTrue(compactIndex.contains("skill_image_extract:截图与图片信息提取(target)"))
    }

    @Test
    fun actionSafetyGuard_compactScreenFormatPrioritizesInteractiveNodes() {
        val nodes = (1..15).map { idx ->
            ScreenNodeInfo(
                index = idx,
                text = "静态标签$idx",
                contentDesc = "",
                resourceId = "tv_$idx",
                shortClass = "TextView",
                clickable = false,
                editable = false,
                centerX = 100,
                centerY = idx * 100
            )
        } + listOf(
            ScreenNodeInfo(
                index = 16,
                text = "立即提交",
                contentDesc = "",
                resourceId = "btn_submit",
                shortClass = "Button",
                clickable = true,
                editable = false,
                centerX = 540,
                centerY = 1800
            )
        )
        val trimmed = ActionSafetyGuard.formatScreenNodes("com.demo", nodes, maxItems = 5)
        assertTrue(trimmed.contains("#16[点] \"立即提交\" (540,1800)"))
        assertTrue(trimmed.contains("控件 5/16"))
    }

    @Test
    fun automationRepository_inFlightOneShotDoesNotPrematurelyExpireMemory() {
        val tempDir = File.createTempFile("inflight_oneshot_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val autoRepo = AutomationRepository(tempDir)
        val memRepo = MemoryRepository(tempDir)
        autoRepo.onRulesChanged = { rules -> memRepo.reconcileWithActiveRules(rules) }

        val rule = autoRepo.addRule(
            AutomationRule(
                id = "r_inflight",
                name = "一次性重试叫醒",
                triggerType = TriggerType.ONE_SHOT_TIME,
                triggerValue = "2026-12-28 08:30",
                actionPrompt = "提醒",
                maxRetries = 2
            )
        )
        memRepo.addMemory("已设 12-28 08:30 提醒", MemoryCategory.EVENT, relatedRuleId = rule.id)

        // Entering execution disables ONE_SHOT_TIME transiently without cascading expiry yet
        val begun = autoRepo.tryBeginExecution(rule.id, isTestRun = false)
        assertNotNull(begun)
        assertFalse(memRepo.memories.value.first().isExpired())

        // If execution fails within retry budget, rule stays enabled for retry & memory remains active
        val outcome = autoRepo.recordFailureWithRetryPolicy(rule.id, rule.name, "网络超时")
        assertTrue(outcome.shouldRetry)
        assertFalse(outcome.autoDisabled)
        assertTrue(autoRepo.getRule(rule.id)?.enabled == true)
        assertFalse(memRepo.memories.value.first().isExpired())
        autoRepo.finishExecution(rule.id)

        // Once final execution succeeds & disables rule, memory cascades to expired
        autoRepo.recordExecution(rule.id, rule.name, success = true, summary = "已送达")
        assertTrue(memRepo.memories.value.first().isExpired())
    }

    @Test
    fun privacyGuard_tieredMaskingPreservesOtpWhenExemptedButMasksFinancialIds() {
        val sample = "验证码：482910，手机号13812345678，身份证110101199001011234，银行卡6222021001112223334"

        val strict = PrivacyGuard.maskSensitiveText(sample, maskOtpAndPhone = true)
        assertTrue(strict.contains("[已脱敏验证码]"))
        assertFalse(strict.contains("482910"))
        assertFalse(strict.contains("13812345678"))
        assertFalse(strict.contains("19900101"))
        assertFalse(strict.contains("2100111"))

        val userImageMode = PrivacyGuard.maskSensitiveText(sample, maskOtpAndPhone = false)
        assertTrue(userImageMode.contains("482910"))
        assertTrue(userImageMode.contains("13812345678"))
        assertFalse(userImageMode.contains("19900101"))
        assertFalse(userImageMode.contains("2100111"))
    }

    @Test
    fun automationRepository_eventCooldownBlocksBurstWithinWindow() {
        val tempDir = File.createTempFile("cooldown_test", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val repo = AutomationRepository(tempDir)
        val t0 = 1_700_000_000_000L
        val rule = repo.addRule(
            AutomationRule(
                id = "r_notif_cd",
                name = "快递通知监控",
                triggerType = TriggerType.NOTIFICATION_RECEIVED,
                triggerValue = "取件码",
                actionPrompt = "提取通知",
                cooldownMinutes = 5,
                lastRunAt = t0
            )
        )

        // Within 5m cooldown -> blocked
        assertNull(repo.tryBeginExecution(rule.id, isTestRun = false, nowMillis = t0 + 120_000L))
        // Manual test run bypasses cooldown
        val testRun = repo.tryBeginExecution(rule.id, isTestRun = true, nowMillis = t0 + 120_000L)
        assertNotNull(testRun)
        repo.finishExecution(rule.id)

        // After 5m cooldown -> allowed
        val allowed = repo.tryBeginExecution(rule.id, isTestRun = false, nowMillis = t0 + 6 * 60_000L)
        assertNotNull(allowed)
        repo.finishExecution(rule.id)
    }

    @Test
    fun backupManager_exportsAndRestoresAllRepositoriesWithoutSecrets() {
        val srcDir = File.createTempFile("backup_src", "").apply {
            delete(); mkdirs(); deleteOnExit()
        }
        val dstDir = File.createTempFile("backup_dst", "").apply {
            delete(); mkdirs(); deleteOnExit()
        }
        val srcMem = MemoryRepository(srcDir)
        val srcAuto = AutomationRepository(srcDir)
        val srcSkill = SkillRepository(File(srcDir, "skills.json"))
        val srcEvo = EvolutionRepository(File(srcDir, "evo.json"))
        val srcPlan = PlanRepository(File(srcDir, "plans.json"))

        srcMem.updateProfileField("frequentPlaces", "上海", reason = "城市")
        srcMem.addMemory("美式不加糖", MemoryCategory.PREFERENCE)
        srcAuto.addRule(AutomationRule("r_b1", "早报", triggerType = TriggerType.DAILY_TIME, triggerValue = "08:30", actionPrompt = "新闻"))
        srcSkill.createOrUpdateSkill("天气测试", "查天气", SkillType.PROMPT_TOOL, "city", "查 {{city}}")
        srcEvo.addLesson(LessonCategory.ACTION_TIP, "优先用快轨道")
        srcPlan.createPlan("出行清单", listOf("查天气", "买车票"))

        val jsonStr = BackupManager.exportJson("0.14.0", srcMem, srcAuto, srcSkill, srcEvo, srcPlan)
        assertFalse(jsonStr.contains("apiKey", ignoreCase = true))
        assertTrue(jsonStr.contains("美式不加糖"))
        assertTrue(jsonStr.contains("上海"))

        val dstMem = MemoryRepository(dstDir)
        val dstAuto = AutomationRepository(dstDir)
        val dstSkill = SkillRepository(File(dstDir, "skills.json"))
        val dstEvo = EvolutionRepository(File(dstDir, "evo.json"))
        val dstPlan = PlanRepository(File(dstDir, "plans.json"))

        val restored = BackupManager.importJson(jsonStr, dstMem, dstAuto, dstSkill, dstEvo, dstPlan)
        assertTrue(restored.isSuccess)
        val summary = restored.getOrThrow()
        assertEquals(1, summary.memoryCount)
        assertEquals(1, summary.lessonCount)
        assertEquals(1, summary.planCount)
        assertEquals("上海", dstMem.profile.value.frequentPlaces)
        assertTrue(dstMem.memories.value.any { it.content == "美式不加糖" })
        assertTrue(dstAuto.rules.value.any { it.id == "r_b1" })
        assertNotNull(dstSkill.findByNameOrId("天气测试"))
        assertEquals("出行清单", dstPlan.plans.value.first().goal)
    }

    @Test
    fun toolRegistry_routesNativeAlarmAndCalendarTools() {
        val allNames = listOf(
            "get_device_status", "save_memory", "update_user_profile", "delete_memory",
            "list_memories_and_profile", "send_notification", "create_automation_rule",
            "list_automation_rules", "run_skill", "list_skills", "get_usage_stats",
            "set_system_alarm", "add_calendar_event", "read_screen"
        ).map {
            OpenAiToolDefDto(function = OpenAiFunctionDefDto(it, "d", JsonObject(emptyMap())))
        }

        val alarmQueryTools = ToolRegistry.selectToolsForContext(
            allTools = allNames,
            queryText = "帮我设一个明早7点的系统闹钟，顺便加到日历日程里",
            hasImagesInConversation = false,
            hasGuiHistory = false,
            isLiteMode = false,
            isAutonomous = false
        ).map { it.function.name }
        assertTrue("set_system_alarm" in alarmQueryTools)
        assertTrue("add_calendar_event" in alarmQueryTools)
        assertFalse("read_screen" in alarmQueryTools)
    }

    @Test
    fun openAiClient_parsesTranscriptionJsonAndSelectsDefaultSttModel() {
        val sfCfg = ApiConfig(baseUrl = "https://api.siliconflow.cn/v1", sttModelName = "")
        assertEquals("FunAudioLLM/SenseVoiceSmall", OpenAiClient.resolveSttModelName(sfCfg))

        val oaiCfg = ApiConfig(baseUrl = "https://api.openai.com/v1", sttModelName = "")
        assertEquals("whisper-1", OpenAiClient.resolveSttModelName(oaiCfg))

        val customCfg = oaiCfg.copy(sttModelName = "whisper-large-v3")
        assertEquals("whisper-large-v3", OpenAiClient.resolveSttModelName(customCfg))

        val parsed = OpenAiClient.parseTranscriptionResponse("""{"text":"  帮我设明天八点叫醒  "}""")
        assertEquals("帮我设明天八点叫醒", parsed)
    }

    @Test
    fun notificationRepository_filtersRecentPickupCodesForBriefing() {
        val now = 1_700_000_000_000L
        val items = listOf(
            CapturedNotification("n1", "pkg.cainiao", "菜鸟", "快递", "取件码 12-3-456", NotificationTag.PICKUP_CODE, "12-3-456", now - 2 * 3_600_000L),
            CapturedNotification("n2", "pkg.wx", "微信", "群消息", "晚上吃什么", NotificationTag.MESSAGE, null, now - 1 * 3_600_000L),
            CapturedNotification("n3", "pkg.sf", "顺丰", "旧快递", "取件码 99-8-777", NotificationTag.PICKUP_CODE, "99-8-777", now - 72 * 3_600_000L)
        )
        val filtered = NotificationRepository.filterRecentPickupCodes(items, hours = 24, nowMillis = now)
        assertEquals(1, filtered.size)
        assertEquals("n1", filtered.first().id)
    }

    @Test
    fun systemShortcutHelper_formatsAppCapabilitiesSummaryAccurately() {
        val snapshot = com.cybermate.app.data.AppCapabilitiesSnapshot(
            versionName = "0.14.1",
            versionCode = 26,
            pinnedWidgetCount = 1,
            pinWidgetSupported = true,
            quickTileRegistered = true,
            quickTileAddSupported = true,
            shareIntentRegistered = true,
            accessibilityOnline = false,
            backupSupported = true
        )
        val summary = snapshot.formatSummary()
        assertTrue(summary.contains("v0.14.1"))
        assertTrue(summary.contains("versionCode 26"))
        assertTrue(summary.contains("已添加 1 个"))
        assertTrue(summary.contains("阿米娅看屏"))
        assertTrue(summary.contains("已在清单注册"))
        assertTrue(summary.contains("发给阿米娅"))
        assertTrue(summary.contains("未开启或已被系统回收"))
        assertTrue(summary.contains("本地 JSON 整包备份/恢复"))
    }

    @Test
    fun toolRegistry_routesGetAppCapabilitiesForSystemFeatureQueries() {
        val allTools = listOf(
            "get_device_status", "get_app_capabilities", "get_usage_stats", "list_automation_rules"
        ).map { name ->
            OpenAiToolDefDto(
                function = OpenAiFunctionDefDto(
                    name = name,
                    description = name,
                    parameters = kotlinx.serialization.json.JsonObject(emptyMap())
                )
            )
        }
        val selectedNames = ToolRegistry.selectToolsForContext(
            allTools = allTools,
            queryText = "我找不到桌面小组件和快捷磁贴，分享功能装上了吗",
            hasImagesInConversation = false,
            hasGuiHistory = false,
            isLiteMode = false,
            isAutonomous = false
        ).map { it.function.name }

        assertTrue(selectedNames.contains("get_app_capabilities"))

        val casualNames = ToolRegistry.selectToolsForContext(
            allTools = allTools,
            queryText = "你好",
            hasImagesInConversation = false,
            hasGuiHistory = false,
            isLiteMode = false,
            isAutonomous = false
        ).map { it.function.name }

        assertFalse(casualNames.contains("get_app_capabilities"))
    }
}
