package com.example.creditcard.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.creditcard.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 应用桌面图标选项，顺序与文案与 iOS、macOS 保持一致。
 */
enum class AppIconOption(
    val id: String,
    val aliasClassName: String,
    @StringRes val labelRes: Int,
    @DrawableRes val previewRes: Int
) {
    NAVY(
        id = "navy",
        aliasClassName = "com.example.creditcard.MainActivityAliasNavy",
        labelRes = R.string.app_icon_navy,
        previewRes = R.drawable.ic_app_logo_navy
    ),
    CLASSIC(
        id = "classic",
        aliasClassName = "com.example.creditcard.MainActivityAliasClassic",
        labelRes = R.string.app_icon_classic,
        previewRes = R.drawable.ic_app_logo_classic
    ),
    FROSTED(
        id = "frosted",
        aliasClassName = "com.example.creditcard.MainActivityAliasFrosted",
        labelRes = R.string.app_icon_frosted,
        previewRes = R.drawable.ic_app_logo_frosted
    ),
    VIVID(
        id = "vivid",
        aliasClassName = "com.example.creditcard.MainActivityAliasVivid",
        labelRes = R.string.app_icon_vivid,
        previewRes = R.drawable.ic_app_logo_vivid
    );

    companion object {
        fun fromId(id: String?): AppIconOption =
            entries.firstOrNull { it.id == id } ?: NAVY
    }
}

/**
 * 动态切换桌面图标并持久化用户选择。
 */
object AppIconManager {

    private const val PREFS_NAME = "credit_card_theme_prefs"
    private const val KEY_APP_ICON = "app_icon"

    private val _currentIcon = MutableStateFlow(AppIconOption.NAVY)
    val currentIcon: StateFlow<AppIconOption> = _currentIcon

    /**
     * 读取已保存的图标偏好；若首次启动则按当前启用的桌面入口推断。
     */
    fun init(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedId = prefs.getString(KEY_APP_ICON, null)
        val resolved = if (savedId != null) {
            AppIconOption.fromId(savedId)
        } else {
            detectEnabledAlias(appContext) ?: AppIconOption.NAVY
        }
        _currentIcon.value = resolved
    }

    /**
     * 切换桌面图标：先启用目标别名，再禁用其余别名，避免桌面图标短暂丢失。
     */
    fun setIcon(context: Context, option: AppIconOption) {
        if (_currentIcon.value == option) return
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val pkg = appContext.packageName

        runCatching {
            pm.setComponentEnabledSetting(
                ComponentName(pkg, option.aliasClassName),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            AppIconOption.entries
                .filter { it != option }
                .forEach { other ->
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, other.aliasClassName),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
        }

        _currentIcon.value = option
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APP_ICON, option.id)
            .apply()
    }

    private fun detectEnabledAlias(context: Context): AppIconOption? {
        val pm = context.packageManager
        val pkg = context.packageName
        return AppIconOption.entries.firstOrNull { option ->
            runCatching {
                pm.getComponentEnabledSetting(ComponentName(pkg, option.aliasClassName)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }.getOrDefault(false)
        }
    }
}
