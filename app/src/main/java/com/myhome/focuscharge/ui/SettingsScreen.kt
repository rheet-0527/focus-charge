package com.myhome.focuscharge.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myhome.focuscharge.data.Profile
import com.myhome.focuscharge.update.UpdateFormat
import com.myhome.focuscharge.update.UpdateState

/** 设置页：所有开关与档位都直接写入 profile.settings 并立即生效（音效/震动/干扰/强度/方向）。 */
@Composable
internal fun SettingsScreen(vm: GameViewModel, palette: UiPalette, profile: Profile) {
    val settings = profile.settings
    val warp = vm.shapeWarpRatio
    val updateState by vm.updateState.collectAsState()
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "设置",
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
            SectionTitle("体验反馈", palette)
            Spacer(Modifier.height(4.dp))
            ToggleRow(
                id = "sound",
                label = "音效",
                chipText = "音效 ${onOff(settings.sound)}",
                chipActive = settings.sound,
                palette = palette,
                warp = warp,
                onClick = { vm.toggleSound() },
            )
            ToggleRow(
                id = "vibration",
                label = "震动",
                chipText = "震动 ${onOff(settings.vibration)}",
                chipActive = settings.vibration,
                palette = palette,
                warp = warp,
                onClick = { vm.toggleVibration() },
            )
            ToggleRow(
                id = "disturb",
                label = "干扰特效",
                chipText = "干扰 ${onOff(settings.disturbEnabled)}",
                chipActive = settings.disturbEnabled,
                desc = "关闭后对局不再出现烟雾、炮弹、闪光与抖动",
                palette = palette,
                warp = warp,
                onClick = { vm.toggleDisturb() },
            )

            Spacer(Modifier.height(14.dp))
            SectionTitle("干扰强度", palette)
            Spacer(Modifier.height(4.dp))
            OrganicCard(
                id = "setting-quality",
                palette = palette,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                warpRatio = warp * 0.5f,
            ) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "特效档位",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.cardText,
                            modifier = Modifier.weight(1f),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceList(
                                ids = listOf("quality-low", "quality-mid", "quality-high"),
                                labels = listOf("低", "中", "高"),
                                values = listOf("low", "mid", "high"),
                                selected = settings.quality,
                                palette = palette,
                                onSelect = { vm.setQuality(it) },
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "只改变干扰粒子的数量与幅度，不改变棋盘与点击判定",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.cardDoneText,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            SectionTitle("屏幕方向", palette)
            Spacer(Modifier.height(4.dp))
            OrganicCard(
                id = "setting-orientation",
                palette = palette,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                warpRatio = warp * 0.5f,
            ) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "旋转策略",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.cardText,
                            modifier = Modifier.weight(1f),
                        )
                        ChoiceList(
                            ids = listOf("orientation-portrait", "orientation-auto", "orientation-landscape"),
                            labels = listOf("竖屏", "自动", "横屏"),
                            values = listOf("portrait", "auto", "landscape"),
                            selected = settings.orientation,
                            palette = palette,
                            onSelect = { vm.setOrientation(it) },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "对局中旋屏会保留棋盘进度与计时，棋盘按新尺寸重新排布",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.cardDoneText,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            SectionTitle("外观", palette)
            Spacer(Modifier.height(4.dp))
            val currentTheme = vm.themeCatalog.resolve(profile)
            OrganicCard(
                id = "setting-theme",
                palette = palette,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                warpRatio = warp * 0.5f,
                onClick = { vm.navigateTo(AppScreen.Themes) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("主题皮肤", style = MaterialTheme.typography.titleSmall, color = palette.cardText)
                        Text(
                            "当前：${currentTheme.name} · 共 ${vm.themeCatalog.size} 套",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.cardDoneText,
                        )
                    }
                    Text("›", style = MaterialTheme.typography.titleLarge, color = palette.accent)
                }
            }

            Spacer(Modifier.height(14.dp))
            SectionTitle("关于", palette)
            Spacer(Modifier.height(4.dp))
            OrganicCard(
                id = "setting-about",
                palette = palette,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                warpRatio = warp * 0.4f,
            ) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                    AboutRow("版本", "v${vm.appVersion}", palette)
                    Spacer(Modifier.height(6.dp))
                    AboutRow("内容包", "${vm.content.packs.size} 个", palette)
                    Spacer(Modifier.height(6.dp))
                    AboutRow("存档", "仅保存在本机应用私有目录", palette)
                }
            }
            Spacer(Modifier.height(8.dp))
            OrganicCard(
                id = "setting-update",
                palette = palette,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                warpRatio = warp * 0.5f,
                onClick = { vm.checkUpdateManual() },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("检查更新", style = MaterialTheme.typography.titleSmall, color = palette.cardText)
                        Text(
                            updateSummary(updateState, vm.appVersion),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.cardDoneText,
                        )
                    }
                    Text("›", style = MaterialTheme.typography.titleLarge, color = palette.accent)
                }
            }
        }
    }
}

private fun onOff(value: Boolean): String = if (value) "开" else "关"

/** 设置页「检查更新」副标题：把升级状态翻译成一句话（点开后由 UpdateOverlay 展示完整流程）。 */
internal fun updateSummary(state: UpdateState, version: String): String = when (state) {
    UpdateState.Idle -> "当前 v$version · 从 GitHub Releases 获取新版本"
    UpdateState.Checking -> "正在检查…"
    is UpdateState.UpToDate -> "当前 v$version · 已是最新版本"
    is UpdateState.Available -> "发现新版本 v${state.manifest.versionName}，点此查看"
    is UpdateState.Downloading -> "正在下载 ${UpdateFormat.percent(state.downloaded, state.total)}%"
    is UpdateState.Ready -> "v${state.manifest.versionName} 安装包已就绪"
    is UpdateState.Failed -> "上次更新失败，点此重试"
}

@Composable
private fun ToggleRow(
    id: String,
    label: String,
    chipText: String,
    chipActive: Boolean,
    palette: UiPalette,
    warp: Float,
    desc: String? = null,
    onClick: () -> Unit,
) {
    OrganicCard(
        id = "setting-$id",
        palette = palette,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        warpRatio = warp * 0.5f,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = palette.cardText)
                if (!desc.isNullOrBlank()) {
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = palette.cardDoneText)
                }
            }
            Spacer(Modifier.width(8.dp))
            OrganicChip(id = "chip-$id", text = chipText, palette = palette, active = chipActive, onClick = onClick)
        }
    }
}

@Composable
private fun ChoiceList(
    ids: List<String>,
    labels: List<String>,
    values: List<String>,
    selected: String,
    palette: UiPalette,
    onSelect: (String) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEachIndexed { index, value ->
            OrganicChip(
                id = ids[index],
                text = labels[index],
                palette = palette,
                active = selected == value,
                onClick = { onSelect(value) },
            )
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String, palette: UiPalette) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.cardDoneText,
            modifier = Modifier.width(64.dp),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, color = palette.cardText, modifier = Modifier.weight(1f))
    }
}
