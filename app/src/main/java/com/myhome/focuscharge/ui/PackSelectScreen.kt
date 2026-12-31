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

/** 选包页：按注册表顺序展示全部内容包，未解锁只显示解锁条件，空题库标明准备中。 */
@Composable
internal fun PackSelectScreen(vm: GameViewModel, palette: UiPalette, profile: Profile) {
    val packs = vm.content.packs
    val warp = vm.shapeWarpRatio
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "选择训练内容包",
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
            val unlockedCount = packs.count { vm.isPackUnlocked(it.packId, profile) }
            Text(
                "已解锁 $unlockedCount / ${packs.size} 个内容包",
                style = MaterialTheme.typography.labelLarge,
                color = palette.cardDoneText,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            packs.forEach { pack ->
                val manifest = pack.manifest
                val unlocked = vm.isPackUnlocked(manifest.packId, profile)
                val progress = ProfilePresentation.packProgress(profile, pack, vm.difficulty)
                val playable = progress.total > 0
                val canOpen = unlocked && playable
                val trailer = when {
                    !unlocked -> "未解锁 · ${ProfilePresentation.unlockHint(manifest.unlock)}"
                    !playable -> "题库准备中"
                    pack.isGenerated -> "${progress.total} 档训练 · 已玩 ${progress.played}/${progress.total}"
                    else -> "${progress.total} 道题 · 已玩 ${progress.played}/${progress.total}"
                }
                OrganicCard(
                    id = "pack-${manifest.packId}",
                    palette = palette,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    warpRatio = warp * 0.55f,
                    enabled = canOpen,
                    onClick = if (canOpen) {
                        { vm.navigateTo(AppScreen.PackDetail(manifest.packId)) }
                    } else {
                        null
                    },
                ) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 13.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                manifest.packName,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.cardText,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                when {
                                    !unlocked -> "未解锁"
                                    !playable -> "待补充"
                                    else -> "${progress.played}/${progress.total}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (canOpen) palette.accent else palette.cardDoneText,
                            )
                        }
                        if (!manifest.description.isNullOrBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                manifest.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.cardDoneText,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            trailer,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (canOpen) palette.accent else palette.cardDoneText,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "内容与题库全部外挂配置，新增内容包只需放入资源并注册，无需改动代码",
                style = MaterialTheme.typography.bodySmall,
                color = palette.cardDoneText,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
