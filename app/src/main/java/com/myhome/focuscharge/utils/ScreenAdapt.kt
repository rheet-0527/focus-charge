package com.myhome.focuscharge.utils

/** 棋盘自适应结果：cellDp 始终 >= minCellDp，超宽/超高时由双向滚动容器承接。 */
data class BoardLayout(
    val cellDp: Int,
    val gapDp: Int,
    val needsScroll: Boolean,
    val boardWidthDp: Int,
    val boardHeightDp: Int,
    val needsVerticalScroll: Boolean = false,
)

/**
 * 按 min_cell_dp 约束计算棋盘规格：
 * 仅给宽度时（旧行为）只按宽收窄间距，仍超宽则横向滚动；
 * 同时给 screenHeightDp 时再按可用高度收窄格子（横屏适配），仍不够则保留 44dp 并纵向滚动。
 */
object ScreenAdapt {
    private const val MIN_GAP_DP = 4

    fun compute(
        screenWidthDp: Int,
        rows: Int,
        cols: Int,
        minCellDp: Int,
        baseGapDp: Int,
        horizontalPaddingDp: Int,
        screenHeightDp: Int? = null,
        reservedHeightDp: Int = 0,
    ): BoardLayout {
        require(rows > 0 && cols > 0) { "棋盘行列必须为正数" }
        val availableWidth = (screenWidthDp - 2 * horizontalPaddingDp).coerceAtLeast(minCellDp)
        val availableHeight = screenHeightDp?.let { (it - reservedHeightDp).coerceAtLeast(minCellDp) }
        var gap = baseGapDp.coerceAtLeast(0)
        var cell = ((availableWidth - (cols - 1) * gap) / cols).coerceAtLeast(0)
        if (availableHeight != null) {
            val cellByHeight = ((availableHeight - (rows - 1) * gap) / rows).coerceAtLeast(0)
            cell = minOf(cell, cellByHeight)
        }
        if (cell < minCellDp) {
            gap = MIN_GAP_DP
            cell = minCellDp
        }
        val width = cols * cell + (cols - 1) * gap
        val height = rows * cell + (rows - 1) * gap
        return BoardLayout(
            cellDp = cell,
            gapDp = gap,
            needsScroll = width > availableWidth,
            boardWidthDp = width,
            boardHeightDp = height,
            needsVerticalScroll = availableHeight != null && height > availableHeight,
        )
    }
}
