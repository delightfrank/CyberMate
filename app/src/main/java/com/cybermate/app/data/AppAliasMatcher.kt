package com.cybermate.app.data

import java.util.Locale

object AppAliasMatcher {
    private val aliasMap: Map<String, List<String>> = mapOf(
        "b站" to listOf("哔哩哔哩", "bilibili", "tv.danmaku.bili"),
        "bilibili" to listOf("哔哩哔哩", "tv.danmaku.bili"),
        "微信" to listOf("微信", "wechat", "com.tencent.mm"),
        "qq" to listOf("qq", "com.tencent.mobileqq"),
        "小红书" to listOf("小红书", "xhs", "com.xingin.xhs"),
        "抖音" to listOf("抖音", "aweme", "com.ss.android.ugc.aweme"),
        "快手" to listOf("快手", "gifmaker", "com.smile.gifmaker"),
        "网易云" to listOf("网易云音乐", "cloudmusic", "com.netease.cloudmusic"),
        "qq音乐" to listOf("qq音乐", "qqmusic", "com.tencent.qqmusic"),
        "酷狗" to listOf("酷狗音乐", "kugou"),
        "高德" to listOf("高德地图", "autonavi", "minimap"),
        "百度地图" to listOf("百度地图", "baidumap"),
        "支付宝" to listOf("支付宝", "alipay", "com.eg.android.alipaygphone"),
        "淘宝" to listOf("淘宝", "taobao", "com.taobao.taobao"),
        "京东" to listOf("京东", "jingdong", "com.jingdong.app.mall"),
        "拼多多" to listOf("拼多多", "pinduoduo", "com.xunmeng.pinduoduo"),
        "闲鱼" to listOf("闲鱼", "idlefish", "com.taobao.idlefish"),
        "美团" to listOf("美团", "meituan", "com.sankuai.meituan"),
        "饿了么" to listOf("饿了么", "eleme"),
        "知乎" to listOf("知乎", "zhihu", "com.zhihu.android"),
        "微博" to listOf("微博", "weibo", "com.sina.weibo"),
        "豆瓣" to listOf("豆瓣", "douban"),
        "飞书" to listOf("飞书", "lark", "feishu"),
        "钉钉" to listOf("钉钉", "dingtalk", "com.alibaba.android.rimet"),
        "企业微信" to listOf("企业微信", "wework"),
        "浏览器" to listOf("浏览器", "chrome", "browser", "edge", "quark", "夸克"),
        "夸克" to listOf("夸克", "quark"),
        "相机" to listOf("相机", "camera"),
        "相册" to listOf("相册", "图库", "photos", "gallery"),
        "设置" to listOf("设置", "settings", "com.android.settings"),
        "闹钟" to listOf("时钟", "闹钟", "clock", "deskclock"),
        "时钟" to listOf("时钟", "clock", "deskclock"),
        "日历" to listOf("日历", "calendar"),
        "备忘录" to listOf("便签", "备忘录", "notes"),
        "短信" to listOf("信息", "短信", "messaging", "mms"),
        "电话" to listOf("电话", "拨号", "dialer", "contacts")
    )

    fun expandQueries(rawQuery: String): List<String> {
        val clean = rawQuery.trim()
        if (clean.isEmpty()) return emptyList()
        val lower = clean.lowercase(Locale.getDefault())
        val expanded = linkedSetOf(lower)
        aliasMap[lower]?.forEach { expanded.add(it.lowercase(Locale.getDefault())) }
        aliasMap.entries.forEach { (key, values) ->
            if (lower.contains(key)) {
                values.forEach { expanded.add(it.lowercase(Locale.getDefault())) }
            }
        }
        return expanded.toList()
    }
}
