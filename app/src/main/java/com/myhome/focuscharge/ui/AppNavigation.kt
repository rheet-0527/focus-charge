package com.myhome.focuscharge.ui

/**
 * 应用内静态页面。对局/暂停/结算由 GameSnapshot.phase 驱动，不占导航栈：
 * 从包详情开局后，导航栈仍停在包详情，退出对局自然回到关卡列表。
 */
sealed interface AppScreen {
    object Home : AppScreen
    object Packs : AppScreen
    data class PackDetail(val packId: String) : AppScreen
    object Records : AppScreen
    object Settings : AppScreen

    /** P7：主题皮肤选择页（从设置页进入）。 */
    object Themes : AppScreen

    /** P7：成就墙（从首页进入）。 */
    object Achievements : AppScreen
}

/** 导航状态：当前页 + 返回栈；纯数据，可在 JVM 单测里直接断言。 */
data class NavState(
    val current: AppScreen = AppScreen.Home,
    val backStack: List<AppScreen> = emptyList(),
) {
    val canGoBack: Boolean get() = backStack.isNotEmpty()
}

/** 导航纯逻辑：open 入栈、back 出栈到根页后保持不变。 */
object AppNavigator {

    fun open(state: NavState, screen: AppScreen): NavState {
        if (state.current == screen) return state
        return NavState(current = screen, backStack = state.backStack + state.current)
    }

    fun back(state: NavState): NavState {
        val previous = state.backStack.lastOrNull() ?: return state
        return NavState(current = previous, backStack = state.backStack.dropLast(1))
    }

    fun home(): NavState = NavState()
}
