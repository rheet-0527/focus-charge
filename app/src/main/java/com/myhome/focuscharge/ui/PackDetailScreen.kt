package com.myhome.focuscharge.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myhome.focuscharge.core.SequenceRoundBuilder
import com.myhome.focuscharge.data.Profile

/** 包详情：数字包展示 6 档难度，静态包展示题目列表；点击即开局。 */
@Composable
internal fun PackDetailScreen(vm: GameViewModel, palette: UiPalette, profile: Profile, packId: String) {
    val pack = vm.content.pack(packId)
    val warp = vm.shapeWarpRatio
    Column(modifier = Modifier.fillMaxSize()) {
        if (pack == null) {
            ScreenHeader(
                title = "内容包不可用",
                palette = palette,
                backText = "返回选包",
                onBack = { vm.navigateBack() },
            )
            HintCard("detail-missing", "未找到内容包 $packId，请检查注册表配置", palette, warp)
            return@Column
        }
        val manifest = pack.manifest
        ScreenHeader(
            title = manifest.packName,
            subtitle = manifest.description,
            palette = palette,
            backText = "返回选包",
            onBack = { vm.navigateBack() },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            val progress = ProfilePresentation.packProgress(profile, pack, vm.difficulty)
            val summary = if (pack.isGenerated) {
                "共 ${progress.total} 档 · 已玩 ${progress.played}/${progress.total}"
            } else {
                "共 ${progress.total} 道题 · 已玩 ${progress.played}/${progress.total}"
            }
            Text(
                summary,
                style = MaterialTheme.typography.labelLarge,
                color = palette.cardDoneText,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            when {
                pack.isGenerated -> vm.difficulty.levels.forEach { level ->
                    val key = "${manifest.packId}:${level.id}"
                    val best = profile.records[key]
                    OrganicCard(
                        id = "level-${level.id}",
                        palette = palette,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        warpRatio = warp * 0.55f,
                        onClick = { vm.startLevel(level.id) },
                    ) {
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 13.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(level.name, style = MaterialTheme.typography.titleMedium, color = palette.cardText)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${level.rows}×${level.cols} · 预览 ${maxOf(level.previewSec, 4)}s · ${level.disturbProfile}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.cardDoneText,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "三星 ≤ ${level.starTimeFastSec.toInt()}s · 二星 ≤ ${level.starTimeSlowSec.toInt()}s" +
                                    if (best != null) {
                                        " · 最佳 ${ProfilePresentation.formatSeconds(best.bestTime)} / ${best.bestStars}★"
                                    } else {
                                        ""
                                    },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.accent,
                            )
                        }
                    }
                }
                pack.sequences.isEmpty() -> {
                    HintCard(
                        "empty-${manifest.packId}",
                        "题库准备中：该内容包的题目将在后续版本补充，敬请期待。",
                        palette,
                        warp,
                    )
                }
                else -> pack.sequences.forEach { seq ->
                    val level = SequenceRoundBuilder.levelFor(seq, vm.difficulty)
                    val best = profile.records["${manifest.packId}:${seq.id}"]
                    OrganicCard(
                        id = "seq-${seq.id}",
                        palette = palette,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        warpRatio = warp * 0.55f,
                        onClick = { vm.startSequence(manifest.packId, seq.id) },
                    ) {
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(seq.title, style = MaterialTheme.typography.titleMedium, color = palette.cardText)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${seq.items.size} 步" + if (level != null) " · ${level.rows}×${level.cols}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.cardDoneText,
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                (seq.subtitle ?: "按顺序点击") +
                                    if (best != null) {
                                        " · 最佳 ${ProfilePresentation.formatSeconds(best.bestTime)} / ${best.bestStars}★"
                                    } else {
                                        ""
                                    },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.accent,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "按顺序点击目标卡片；失误每次 +${vm.difficulty.timePenaltySec.toInt()}s 计入有效用时",
                style = MaterialTheme.typography.bodySmall,
                color = palette.cardDoneText,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
