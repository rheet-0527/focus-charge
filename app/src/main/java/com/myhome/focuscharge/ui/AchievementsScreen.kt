package com.myhome.focuscharge.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myhome.focuscharge.data.Profile

/** P7：成就墙——列出 achievement_config.json 的全部徽章，已解锁展示彩色图标与达成日期，未解锁置灰。 */
@Composable
internal fun AchievementsScreen(vm: GameViewModel, palette: UiPalette, profile: Profile) {
    val warp = vm.shapeWarpRatio
    val views = ProfilePresentation.achievementViews(profile, vm.achievementDefs)
    val unlocked = ProfilePresentation.unlockedAchievementCount(profile, vm.achievementDefs)
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "成就",
            palette = palette,
            backText = "返回首页",
            onBack = { vm.navigateBack() },
            subtitle = "已解锁 $unlocked / ${views.size} 枚徽章",
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            views.forEach { view ->
                OrganicCard(
                    id = "achievement-${view.id}",
                    palette = palette,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    warpRatio = warp * 0.45f,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AchievementIcon(path = view.icon, unlocked = view.unlocked)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                view.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (view.unlocked) palette.cardText else palette.cardDoneText,
                            )
                            Text(
                                view.desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.cardDoneText,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                if (view.unlocked) "${view.unlockedAt} 达成" else "未达成",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (view.unlocked) palette.accent else palette.cardDoneText,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "成就条件全部来自 achievement_config.json；达成后自动发徽章并在结算浮层提示。",
                style = MaterialTheme.typography.bodySmall,
                color = palette.cardDoneText,
            )
        }
    }
}

@Composable
private fun AchievementIcon(path: String, unlocked: Boolean) {
    val context = LocalContext.current
    val bitmap = remember(path) {
        runCatching { context.assets.open(path).use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = path,
            modifier = Modifier.size(60.dp),
            contentScale = ContentScale.Fit,
            alpha = if (unlocked) 1f else 0.45f,
            colorFilter = if (unlocked) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }),
        )
    } else {
        Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
            Text("徽", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        }
    }
}
