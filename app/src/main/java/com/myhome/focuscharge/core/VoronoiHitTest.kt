package com.myhome.focuscharge.core

/**
 * P15：拼圆棋盘的点击命中判定。
 *
 * 拼圆块的点击热区不能再用以形心为中心的「正方形热区」：12 块时热区大量重叠，
 * 命中只取决于绘制顺序（最上层那块），会点中旁边块被判失误。改为「点落在哪块
 * 多边形内就点哪块」，落在多边形缝隙时退化为最近的形心（带最大距离阈值）。
 */
object VoronoiHitTest {

    /**
     * 射线法判断点 (x, y) 是否在简单多边形内。
     * 拼圆每块是凸多边形、顶点按极角排列，射线法同样适用且对顶点顺序无要求。
     */
    fun contains(polygon: List<Pair<Float, Float>>, x: Float, y: Float): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val xi = polygon[i].first
            val yi = polygon[i].second
            val xj = polygon[j].first
            val yj = polygon[j].second
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) {
                inside = !inside
            }
            j = i
        }
        return inside
    }

    /**
     * 命中哪一块：先找包含该点的多边形；都不包含（块间缝隙 / 贴边）时取
     * [maxDistance]（dp）内最近的形心。返回块下标，未命中返回 -1。
     */
    fun find(cells: List<VoronoiCell>, x: Float, y: Float, maxDistance: Float = 24f): Int {
        if (cells.isEmpty()) return -1
        for (cell in cells) {
            if (contains(cell.polygon, x, y)) return cell.index
        }
        var best = -1
        var bestD = maxDistance * maxDistance
        for (cell in cells) {
            val dx = x - cell.centroid.first
            val dy = y - cell.centroid.second
            val d = dx * dx + dy * dy
            if (d <= bestD) {
                bestD = d
                best = cell.index
            }
        }
        return best
    }
}
