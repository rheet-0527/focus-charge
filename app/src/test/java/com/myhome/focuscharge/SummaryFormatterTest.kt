package com.myhome.focuscharge

import com.myhome.focuscharge.data.ProfileCodec
import com.myhome.focuscharge.ui.SummaryFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

/** 回归：Result<Int> 不得直接插值成 Success(9)。 */
class SummaryFormatterTest {

    @Test
    fun `正常结果展示包数量而非 Result 包装`() {
        assertEquals(
            "配置版本：1.0.0\n注册表内容包：9",
            SummaryFormatter.format("1.0.0", Result.success(9))
        )
    }

    @Test
    fun `配置或注册表失败时降级为零并保留提示`() {
        assertEquals(
            "配置版本：?\n注册表内容包：0",
            SummaryFormatter.format(null, Result.failure(IllegalStateException("missing")))
        )
    }

    @Test
    fun `存档摘要行显示 schema 版本与打卡天数`() {
        assertEquals(
            "本地存档：schema v1 · 打卡 7 天",
            SummaryFormatter.formatProfileLine(
                ProfileCodec.defaults("2026-12-30").copy(
                    checkin = com.myhome.focuscharge.data.Checkin(7, "2026-12-30", 2)
                )
            )
        )
    }
}
