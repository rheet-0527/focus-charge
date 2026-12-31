package com.myhome.focuscharge.ui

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

/** 记录页：累计数据 + 打卡 + 各关最佳成绩 + 最近 10 局。 */
@Composable
internal fun RecordScreen(vm: GameViewModel, palette: UiPalette, profile: Profile) {
    val packs = vm.content.packs
    val warp = vm.shapeWarpRatio
    val records = ProfilePresentation.recordViews(profile, packs, vm.difficulty)
    val runs = ProfilePresentation.recentRunViews(profile, packs, vm.difficulty)

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "训练记录",
            palette = palette,
            backText = "返回首页",
            onBack = { vm.navigateBack() },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            OrganicCard(
                id = "records-overview",
                palette = palette,
                modifier = Modifier.fillMaxWidth(),
                warpRatio = warp * 0.55f,
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        RecordStatCell("累计星数", ProfilePresentation.totalStars(profile).toString(), palette, Modifier.weight(1f))
                        RecordStatCell("完成局数", ProfilePresentation.totalRuns(profile).toString(), palette, Modifier.weight(1f))
                        RecordStatCell("打卡天数", profile.checkin.days.toString(), palette, Modifier.weight(1f))
                        RecordStatCell("连续打卡", profile.checkin.streak.toString(), palette, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (profile.checkin.lastDate.isNotEmpty()) {
                            "最近打卡：${profile.checkin.lastDate}"
                        } else {
                            "最近打卡：尚未打卡"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.cardDoneText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            SectionTitle("最佳记录", palette)
            Spacer(Modifier.height(4.dp))
            if (records.isEmpty()) {
                HintCard("records-empty", "还没有训练记录，完成第一局后会出现在这里", palette, warp)
            } else {
                records.forEach { view ->
                    OrganicCard(
                        id = "record-${view.key}",
                        palette = palette,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        warpRatio = warp * 0.55f,
                    ) {
                        Column(Modifier.padding(horizontal = 18.dp, vertical = 11.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    view.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.cardText,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "${view.record.bestStars}★",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.accent,
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "最佳 ${ProfilePresentation.formatSeconds(view.record.bestTime)} · 失误 ${view.record.bestErrors} 次 · 共 ${view.record.playCount} 局",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.accent,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "最近 10 局均时 ${ProfilePresentation.formatSeconds(view.record.avgTimeLast10)} · 更新 ${ProfilePresentation.formatRunAt(view.record.updatedAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.cardDoneText,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            SectionTitle("最近训练", palette)
            Spacer(Modifier.height(4.dp))
            if (runs.isEmpty()) {
                HintCard("runs-empty", "暂无最近训练", palette, warp)
            } else {
                runs.forEachIndexed { index, run ->
                    OrganicCard(
                        id = "run-$index-${run.key}",
                        palette = palette,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        warpRatio = warp * 0.4f,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(run.title, style = MaterialTheme.typography.bodyMedium, color = palette.cardText)
                                Text(
                                    "${run.run.stars}★ · 原始 ${ProfilePresentation.formatSeconds(run.run.timeSec)} · 失误 ${run.run.errors}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.accent,
                                )
                            }
                            Text(
                                ProfilePresentation.formatRunAt(run.run.at),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.cardDoneText,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordStatCell(label: String, value: String, palette: UiPalette, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = palette.cardText)
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.cardDoneText)
    }
}
