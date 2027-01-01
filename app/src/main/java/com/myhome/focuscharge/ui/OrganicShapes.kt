package com.myhome.focuscharge.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import java.util.concurrent.ConcurrentHashMap

/**
 * P9：轮廓缓存。GenericShape 的 lambda 每次绘制都会按当前尺寸重算路径，但 Shape 对象本身只依赖
 * (id, warpRatio)，缓存后每帧不再为几十张卡片重复创建壳对象。
 */
private val shapeCache = ConcurrentHashMap<String, Shape>()

/** 用有机不规则轮廓替代统一圆角矩形；点击热区仍由 Modifier.size 控制，保持规则与公平。 */
fun organicShape(id: String, warpRatio: Float = 0.1f): Shape =
    shapeCache.getOrPut("$id@$warpRatio") {
        GenericShape { size, _ ->
            // 极端布局（例如浮层内容超出屏幕、卡片/按钮被压成 0 高度）时尺寸可能非正：
            // 这里画空路径即可，不能让绘制阶段抛异常把整个 App 闪退。
            if (size.width <= 0f || size.height <= 0f) return@GenericShape
            val pts = OrganicGeometry.vertices(id, size.width, size.height, warpRatio)
            appendSmoothClosed(pts)
        }
    }

/** 圆形锚点周围的不规则烟雾团，同样确定性、无尖刺。 */
fun appendOrganicBlob(path: Path, cx: Float, cy: Float, radius: Float, id: String, warpRatio: Float = 0.16f) {
    if (radius <= 0f) return
    val size = radius * 2f
    val pts = OrganicGeometry.vertices(id, size, size, warpRatio)
        .map { Offset(cx - radius + it.x, cy - radius + it.y) }
    path.appendSmoothClosed(pts)
}

fun Path.appendSmoothClosed(points: List<Offset>) {
    val n = points.size
    if (n < 3) return
    val mid = { i: Int ->
        val a = points[i]
        val b = points[(i + 1) % n]
        Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f)
    }
    val start = mid(n - 1)
    moveTo(start.x, start.y)
    for (i in 0 until n) {
        val c = points[i]
        val end = mid(i)
        quadraticBezierTo(c.x, c.y, end.x, end.y)
    }
    close()
}
