package com.myhome.focuscharge.update

import java.io.File

/**
 * 系统安装入口抽象：应用内无法静默升级，只能把已校验的 APK 交给系统安装器由用户确认。
 * JVM 单测注入假实现验证权限分支与调用时机。
 */
interface UpdateInstaller {
    /** 是否已允许本应用安装未知来源应用（REQUEST_INSTALL_PACKAGES）。 */
    fun canInstall(): Boolean

    /** 打开系统「安装未知应用」授权页。 */
    fun openInstallPermissionSettings()

    /** 调起系统安装界面；成功调起返回 true（随后由用户在系统界面点「安装」）。 */
    fun install(apkFile: File): Boolean
}
