package com.myhome.focuscharge.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** P6：静态页面导航栈的入栈 / 出栈 / 去重 / 根页保护。 */
class AppNavigatorTest {

    @Test
    fun `首页进选包再进包详情并逐级返回`() {
        var state = AppNavigator.open(NavState(), AppScreen.Packs)
        state = AppNavigator.open(state, AppScreen.PackDetail("pack_number"))
        assertEquals(AppScreen.PackDetail("pack_number"), state.current)
        assertEquals(2, state.backStack.size)
        assertTrue(state.canGoBack)

        state = AppNavigator.back(state)
        assertEquals(AppScreen.Packs, state.current)
        assertEquals(1, state.backStack.size)

        state = AppNavigator.back(state)
        assertEquals(AppScreen.Home, state.current)
        assertFalse(state.canGoBack)
    }

    @Test
    fun `重复打开当前页不会重复入栈`() {
        val first = AppNavigator.open(NavState(), AppScreen.Records)
        val second = AppNavigator.open(first, AppScreen.Records)
        assertEquals(first, second)
        assertEquals(1, second.backStack.size)
    }

    @Test
    fun `根页返回保持原状态`() {
        val root = NavState()
        assertEquals(root, AppNavigator.back(root))
    }

    @Test
    fun `记录页与设置页返回首页`() {
        val records = AppNavigator.open(NavState(), AppScreen.Records)
        assertEquals(AppScreen.Home, AppNavigator.back(records).current)
        val settings = AppNavigator.open(NavState(), AppScreen.Settings)
        assertEquals(AppScreen.Home, AppNavigator.back(settings).current)
    }

    @Test
    fun `两个不同内容包详情视为不同页面`() {
        val a = AppNavigator.open(NavState(), AppScreen.PackDetail("pack_chinese"))
        val b = AppNavigator.open(a, AppScreen.PackDetail("pack_number"))
        assertEquals(2, b.backStack.size)
        assertEquals(AppScreen.PackDetail("pack_chinese"), b.backStack.last())
    }

    @Test
    fun `home 重置到根页空栈`() {
        val deep = AppNavigator.open(
            AppNavigator.open(NavState(), AppScreen.Packs),
            AppScreen.PackDetail("pack_number"),
        )
        assertEquals(NavState(), AppNavigator.home())
        assertFalse(NavState().canGoBack)
        assertTrue(deep.canGoBack)
    }

    @Test
    fun `P7 主题页从设置进入并返回同时成就在首页与成就页间往返`() {
        val settings = AppNavigator.open(NavState(), AppScreen.Settings)
        val themes = AppNavigator.open(settings, AppScreen.Themes)
        assertEquals(AppScreen.Themes, themes.current)
        assertEquals(AppScreen.Settings, themes.backStack.last())
        assertEquals(AppScreen.Settings, AppNavigator.back(themes).current)

        val home = AppNavigator.open(NavState(), AppScreen.Achievements)
        assertEquals(AppScreen.Home, home.backStack.last())
        assertEquals(AppScreen.Home, AppNavigator.back(home).current)
    }
}
