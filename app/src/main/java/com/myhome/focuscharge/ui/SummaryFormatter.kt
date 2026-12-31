package com.myhome.focuscharge.ui

import com.myhome.focuscharge.data.Profile

/** P1/P2 骨架页文案拼装：纯函数，供 JVM 单测覆盖，避免 Result 直接插值成 Success(9)。 */
object SummaryFormatter {
    fun format(configVersion: String?, packCount: Result<Int>): String =
        "配置版本：${configVersion ?: "?"}\n注册表内容包：${packCount.getOrDefault(0)}"

    fun formatProfileLine(profile: Profile): String =
        "本地存档：schema v${profile.schemaVersion} · 打卡 ${profile.checkin.days} 天"
}
