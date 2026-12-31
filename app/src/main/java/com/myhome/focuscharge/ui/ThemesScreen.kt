package com.myhome.focuscharge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.myhome.focuscharge.data.Profile

/** P7：主题皮肤页——列出 theme_config.json 的全部主题、色板预览、解锁条件与当前选中态。 */
@Composable
internal fun ThemesScreen(vm: GameViewModel, palette: UiPalette, profile: Profile) {
    val warp = vm.shapeWarpRatio
    val options = vm.themeCatalog.options(profile)
    val unlockedCount = options.count { it.unlocked }
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "主题皮肤",
            palette = palette,
            backText = "返回设置",
            onBack = { vm.navigateBack() },
            subtitle = "共 ${options.size} 套 · 已解锁 $unlockedCount 套",
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            options.forEach { option ->
                val selectable = option.unlocked && !option.selected
                OrganicCard(
                    id = "theme-${option.id}",
                    palette = palette,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    warpRatio = warp * 0.45f,
                    onClick = if (selectable) ({ vm.setTheme(option.id) }) else null,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            option.swatches.forEach { hex ->
                                Box(
                                    Modifier
                                        .size(width = 24.dp, height = 22.dp)
                                        .background(parseHexColor(hex), RoundedCornerShape(6.dp))
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                option.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (option.unlocked) palette.cardText else palette.cardDoneText,
                            )
                            if (!option.unlocked) {
                                Text(
                                    "未解锁 · ${option.unlockHint}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.cardDoneText,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        when {
                            option.selected -> Text(
                                "使用中",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accent,
                            )
                            option.unlocked -> Text(
                                "点击使用",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.cardDoneText,
                            )
                            else -> Text(
                                "已锁定",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.cardDoneText,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "主题色值全部来自 theme_config.json；累计星数达到条件后自动解锁，切换立即生效并写入存档。",
                style = MaterialTheme.typography.bodySmall,
                color = palette.cardDoneText,
            )
        }
    }
}

private fun parseHexColor(hex: String): Color = Color(hex.removePrefix("#").toLong(16) or 0xFF000000L)
