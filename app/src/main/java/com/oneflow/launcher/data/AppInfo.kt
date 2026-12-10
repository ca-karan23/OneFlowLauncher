/*
 * Design Direction: OneFlow Launcher (One UI 7-inspired)
 * Palette: Obsidian Glass (#0E1015 / #181B24), Indigo (#5B6CF9), Cyan (#26D0CE)
 * Motion: GPU-composited SpringAnimation (scaleX, scaleY, translationY, alpha)
 */
package com.oneflow.launcher.data

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap

data class AppInfo(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: Bitmap
) {
    val componentName: ComponentName
        get() = ComponentName(packageName, activityName)
}

data class FolderInfo(
    val id: String,
    val title: String,
    val apps: List<AppInfo>,
    val previewBitmap: Bitmap
)

sealed class HomeItem {
    data class App(val info: AppInfo) : HomeItem()
    data class Folder(val folder: FolderInfo) : HomeItem()
}

class LauncherPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("oneflow_launcher_prefs", Context.MODE_PRIVATE)

    var isHorizontalDrawer: Boolean
        get() = prefs.getBoolean("horizontal_drawer", true)
        set(value) = prefs.edit().putBoolean("horizontal_drawer", value).apply()

    var gridColumns: Int
        get() = prefs.getInt("grid_columns", 4).coerceIn(4, 5)
        set(value) = prefs.edit().putInt("grid_columns", value.coerceIn(4, 5)).apply()

    var useSquircleMask: Boolean
        get() = prefs.getBoolean("squircle_mask", true)
        set(value) = prefs.edit().putBoolean("squircle_mask", value).apply()

    var useBuiltInSystemIcons: Boolean
        get() = prefs.getBoolean("builtin_icons", true)
        set(value) = prefs.edit().putBoolean("builtin_icons", value).apply()

    var doubleTapToSleep: Boolean
        get() = prefs.getBoolean("double_tap_sleep", true)
        set(value) = prefs.edit().putBoolean("double_tap_sleep", value).apply()

    /** 0 = Snappy (0.75x), 1 = One UI Smooth (1.0x), 2 = Relaxed (1.25x) */
    var animSpeedLevel: Int
        get() = prefs.getInt("anim_speed_level", 1).coerceIn(0, 2)
        set(value) = prefs.edit().putInt("anim_speed_level", value.coerceIn(0, 2)).apply()

    val animDurationScale: Float
        get() = when (animSpeedLevel) {
            0 -> 0.75f
            2 -> 1.25f
            else -> 1.0f
        }

    var hiddenPackages: Set<String>
        get() = prefs.getStringSet("hidden_packages", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("hidden_packages", value).apply()

    fun hidePackage(pkg: String) {
        hiddenPackages = hiddenPackages + pkg
    }

    fun unhidePackage(pkg: String) {
        hiddenPackages = hiddenPackages - pkg
    }
}
