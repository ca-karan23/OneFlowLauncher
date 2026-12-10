/*
 * Design Direction: OneFlow Launcher v2.0 (HyperOS + One UI 7 + Pixel + OxygenOS)
 * Palette: OLED Black (#000000), Card Surface (#161618), Accent (#3574F0), Cyan (#26D0CE)
 * Motion: GPU-composited SpringAnimation + RenderEffect Blur + 5 Page Transformers
 */
package com.oneflow.launcher.data

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap

data class AppInfo(
    val label: String,
    val originalLabel: String,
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
    private val prefs = context.getSharedPreferences("oneflow_launcher_v2_prefs", Context.MODE_PRIVATE)

    var isHorizontalDrawer: Boolean
        get() = prefs.getBoolean("horizontal_drawer", true)
        set(value) = prefs.edit().putBoolean("horizontal_drawer", value).apply()

    /** 0 = 4x5, 1 = 4x6, 2 = 5x5, 3 = 5x6 */
    var gridPreset: Int
        get() = prefs.getInt("grid_preset", 0).coerceIn(0, 3)
        set(value) = prefs.edit().putInt("grid_preset", value.coerceIn(0, 3)).apply()

    val gridColumns: Int
        get() = if (gridPreset >= 2) 5 else 4

    val gridRows: Int
        get() = if (gridPreset == 1 || gridPreset == 3) 6 else 5

    val gridLabel: String
        get() = "${gridColumns}×${gridRows}"

    var useSquircleMask: Boolean
        get() = prefs.getBoolean("squircle_mask", true)
        set(value) = prefs.edit().putBoolean("squircle_mask", value).apply()

    var useBuiltInSystemIcons: Boolean
        get() = prefs.getBoolean("builtin_icons", true)
        set(value) = prefs.edit().putBoolean("builtin_icons", value).apply()

    /** "builtin", "imported_zip", or an installed icon pack package name */
    var activeIconPack: String
        get() = prefs.getString("active_icon_pack", "builtin") ?: "builtin"
        set(value) = prefs.edit().putString("active_icon_pack", value).apply()

    var importedZipName: String
        get() = prefs.getString("imported_zip_name", "") ?: ""
        set(value) = prefs.edit().putString("imported_zip_name", value).apply()

    var hideAppLabels: Boolean
        get() = prefs.getBoolean("hide_app_labels", false)
        set(value) = prefs.edit().putBoolean("hide_app_labels", value).apply()

    var lockHomeLayout: Boolean
        get() = prefs.getBoolean("lock_home_layout", false)
        set(value) = prefs.edit().putBoolean("lock_home_layout", value).apply()

    var showPixelSearchBar: Boolean
        get() = prefs.getBoolean("pixel_search_bar", true)
        set(value) = prefs.edit().putBoolean("pixel_search_bar", value).apply()

    var drawerBlurEnabled: Boolean
        get() = prefs.getBoolean("drawer_blur", true)
        set(value) = prefs.edit().putBoolean("drawer_blur", value).apply()

    /** OxygenOS-style wallpaper dim (0..60 percent) and blur radius (0..25) */
    var wallpaperDimPercent: Int
        get() = prefs.getInt("wallpaper_dim", 0).coerceIn(0, 60)
        set(value) = prefs.edit().putInt("wallpaper_dim", value.coerceIn(0, 60)).apply()

    var wallpaperBlurRadius: Int
        get() = prefs.getInt("wallpaper_blur", 0).coerceIn(0, 25)
        set(value) = prefs.edit().putInt("wallpaper_blur", value.coerceIn(0, 25)).apply()

    /** 0 = Slide, 1 = One UI Depth, 2 = Cube, 3 = Stack, 4 = Fade */
    var transitionEffect: Int
        get() = prefs.getInt("transition_effect", 1).coerceIn(0, 4)
        set(value) = prefs.edit().putInt("transition_effect", value.coerceIn(0, 4)).apply()

    val transitionEffectName: String
        get() = when (transitionEffect) {
            0 -> "Slide"
            1 -> "One UI Depth"
            2 -> "Cube"
            3 -> "Stack"
            else -> "Fade"
        }

    var doubleTapToSleep: Boolean
        get() = prefs.getBoolean("double_tap_sleep", true)
        set(value) = prefs.edit().putBoolean("double_tap_sleep", value).apply()

    /** 0 = Fast (0.75x), 1 = Balanced (1.0x), 2 = Relaxed One UI (1.25x) */
    var animSpeedLevel: Int
        get() = prefs.getInt("anim_speed_level", 2).coerceIn(0, 2)
        set(value) = prefs.edit().putInt("anim_speed_level", value.coerceIn(0, 2)).apply()

    val animSpeedName: String
        get() = when (animSpeedLevel) {
            0 -> "Fast"
            1 -> "Balanced"
            else -> "Relaxed"
        }

    val animDurationScale: Float
        get() = when (animSpeedLevel) {
            0 -> 0.75f
            1 -> 1.0f
            else -> 1.25f
        }

    var hiddenPackages: Set<String>
        get() = prefs.getStringSet("hidden_packages", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("hidden_packages", value).apply()

    fun hidePackage(pkg: String) {
        hiddenPackages = hiddenPackages + pkg
    }

    // Per-app custom overrides (name, icon path, launch animation)
    fun getCustomLabel(pkg: String): String? = prefs.getString("custom_label_$pkg", null)

    fun setCustomLabel(pkg: String, label: String?) {
        if (label.isNullOrBlank()) prefs.edit().remove("custom_label_$pkg").apply()
        else prefs.edit().putString("custom_label_$pkg", label.trim()).apply()
    }

    /** 0 = Default One UI Zoom, 1 = Clip Reveal, 2 = Scale Up, 3 = Fade */
    fun getAppLaunchAnim(pkg: String): Int = prefs.getInt("app_anim_$pkg", 0).coerceIn(0, 3)

    fun setAppLaunchAnim(pkg: String, anim: Int) {
        prefs.edit().putInt("app_anim_$pkg", anim.coerceIn(0, 3)).apply()
    }

    var savedWidgetId: Int
        get() = prefs.getInt("saved_widget_id", -1)
        set(value) = prefs.edit().putInt("saved_widget_id", value).apply()
}
