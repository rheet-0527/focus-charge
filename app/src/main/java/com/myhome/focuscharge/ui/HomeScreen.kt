package com.myhome.focuscharge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myhome.focuscharge.data.Profile

/** 首页：总览数据 + 最近训练 + 开始训练 / 记录 / 设置入口。 */
@Composable
internal fun HomeScreen(vm: GameViewModel, palette: UiPalette, profile: Profile) {
    val packs = vm.content.packs
    val totalStars = ProfilePresentation.totalStars(profile)
    val totalRuns = ProfilePresentation.totalRuns(profile)
    val latest = ProfilePresentation.latestRun(profile, packs, vm.difficulty)
    val warp = vm.shapeWarpRatio

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(18.dp))
        Text("专注力训练", style = MaterialTheme.typography.labelLarge, color = palette.accent)
        Spacer(Modifier.height(4.dp))
        Text("焦点冲锋", style = MaterialTheme.typography.displaySmall, color = palette.cardText)
        Text("记住顺序 · 专注点击", style = MaterialTheme.typography.bodyMedium, color = palette.cardDoneText)
        Spacer(Modifier.height(20.dp))

        OrganicCard(id = "home-stats", palette = palette, modifier = Modifier.fillMaxWidth(), warpRatio = warp * 0.55f) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    StatCell("累计星数", totalStars.toString(), palette, Modifier.weight(1f))
                    StatCell("完成局数", totalRuns.toString(), palette, Modifier.weight(1f))
                    StatCell("打卡天数", profile.checkin.days.toString(), palette, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "连续打卡 ${profile.checkin.streak} 天 · " +
                        if (profile.checkin.lastDate.isNotEmpty()) "最近打卡 ${profile.checkin.lastDate}"
                        else "今天就开始第一局",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.cardDoneText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        if (latest != null) {
            OrganicCard(id = "home-latest", palette = palette, modifier = Modifier.fillMaxWidth(), warpRatio = warp * 0.55f) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                    Text("最近训练", style = MaterialTheme.typography.labelLarge, color = palette.cardDoneText)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            latest.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.cardText,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${latest.run.stars}★ · ${ProfilePresentation.formatSeconds(latest.run.timeSec)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.accent,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "原始用时 · 失误 ${latest.run.errors} 次 · ${ProfilePresentation.formatRunAt(latest.run.at)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.cardDoneText,
                    )
                }
            }
        } else {
            HintCard("home-empty", "完成第一局，点亮你的专注记录", palette, warp)
        }
        Spacer(Modifier.height(20.dp))

        OrganicButton(
            id = "home-start",
            text = "开始训练",
            palette = palette,
            modifier = Modifier.fillMaxWidth(),
            primary = true,
        ) { vm.navigateTo(AppScreen.Packs) }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OrganicButton(id = "home-records", text = "记录", palette = palette, modifier = Modifier.weight(1f)) {
                vm.navigateTo(AppScreen.Records)
            }
            OrganicButton(id = "home-achievements", text = "成就", palette = palette, modifier = Modifier.weight(1f)) {
                vm.navigateTo(AppScreen.Achievements)
            }
            OrganicButton(id = "home-settings", text = "设置", palette = palette, modifier = Modifier.weight(1f)) {
                vm.navigateTo(AppScreen.Settings)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "v${vm.appVersion} · 内容包 ${packs.size} 个",
            style = MaterialTheme.typography.bodySmall,
            color = palette.cardDoneText,
        )
    }
}

@Composable
private fun StatCell(label: String, value: String, palette: UiPalette, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = palette.cardText)
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.cardDoneText)
    }
}
