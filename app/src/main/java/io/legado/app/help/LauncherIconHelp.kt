package io.legado.app.help

import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import java.util.Locale
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.ui.welcome.*
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx

/**
 * Created by GKF on 2018/2/27.
 * 更换图标
 */
object LauncherIconHelp {
    private val packageManager: PackageManager = appCtx.packageManager
    private val componentNames = arrayListOf(
        ComponentName(appCtx, Launcher1::class.java.name),
        ComponentName(appCtx, Launcher2::class.java.name),
        ComponentName(appCtx, Launcher3::class.java.name),
        ComponentName(appCtx, Launcher4::class.java.name),
        ComponentName(appCtx, Launcher5::class.java.name),
        ComponentName(appCtx, Launcher6::class.java.name),
        ComponentName(appCtx, Launcher7::class.java.name),
        ComponentName(appCtx, Launcher8::class.java.name),
        ComponentName(appCtx, Launcher9::class.java.name),
        ComponentName(appCtx, Launcher10::class.java.name),
        ComponentName(appCtx, Launcher11::class.java.name),
    )

    private val welcomeComponent = ComponentName(appCtx, WelcomeActivity::class.java.name)

    /**
     * 校验并修正图标设置
     * 用于处理升级安装后 SharedPreferences 中保存的值与实际图标不一致的问题
     *
     * 偏好值必须与 `R.array/icons` 的取值一致（小写 `launcherN` / `ic_launcher`），
     * 否则设置页按值回查选项时会匹配不上，行尾预览与选中态都会失效。
     */
    fun fixLauncherIconPref() {
        if (Build.VERSION.SDK_INT < 26) return

        val savedIcon = appCtx.getPrefString(PreferKey.launcherIcon)?.lowercase(Locale.getDefault())

        val welcomeState = packageManager.getComponentEnabledSetting(welcomeComponent)
        val isWelcomeEnabled = welcomeState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            welcomeState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT

        if (isWelcomeEnabled) {
            if (savedIcon != "ic_launcher") {
                appCtx.putPrefString(PreferKey.launcherIcon, "ic_launcher")
            }
            return
        }

        var actualEnabledIcon: String? = null
        for (component in componentNames) {
            val state = packageManager.getComponentEnabledSetting(component)
            val isEnabled = state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            if (isEnabled) {
                // 类名是 LauncherN，落库要用小写 launcherN 才能和 R.array/icons 对上
                actualEnabledIcon = component.className.substringAfterLast(".")
                    .lowercase(Locale.getDefault())
                break
            }
        }

        if (actualEnabledIcon != null && savedIcon != actualEnabledIcon) {
            appCtx.putPrefString(PreferKey.launcherIcon, actualEnabledIcon)
        }
    }

    fun changeIcon(icon: String?) {
        if (icon.isNullOrEmpty()) return
        if (Build.VERSION.SDK_INT < 26) {
            appCtx.toastOnUi(R.string.change_icon_error)
            return
        }
        var hasEnabled = false
        componentNames.forEach {
            if (icon.equals(it.className.substringAfterLast("."), true)) {
                hasEnabled = true
                // 启用
                packageManager.setComponentEnabledSetting(
                    it,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            } else {
                // 禁用
                packageManager.setComponentEnabledSetting(
                    it,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
        if (hasEnabled) {
            packageManager.setComponentEnabledSetting(
                ComponentName(appCtx, WelcomeActivity::class.java.name),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        } else {
            packageManager.setComponentEnabledSetting(
                ComponentName(appCtx, WelcomeActivity::class.java.name),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
