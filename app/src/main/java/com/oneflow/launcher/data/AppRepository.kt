package com.oneflow.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.LruCache
import com.oneflow.launcher.icons.IconPackManager
import com.oneflow.launcher.icons.OneUiIconProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AppRepository(
    private val context: Context,
    private val prefs: LauncherPrefs
) {
    val iconPackManager = IconPackManager(context)
    private val iconProcessor = OneUiIconProcessor(context, iconPackManager)
    private val iconCache = object : LruCache<String, Bitmap>(180) {}

    fun clearCache() {
        iconCache.evictAll()
    }

    suspend fun loadAllApps(includeHidden: Boolean = false): List<AppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val hidden = if (includeHidden) emptySet() else prefs.hiddenPackages
        val useSquircle = prefs.useSquircleMask
        val useBuiltIn = prefs.useBuiltInSystemIcons
        val activePack = prefs.activeIconPack

        resolved
            .asSequence()
            .filter { it.activityInfo.packageName != context.packageName }
            .filter { it.activityInfo.packageName !in hidden }
            .map { info ->
                val pkg = info.activityInfo.packageName
                val act = info.activityInfo.name
                val cacheKey = "$pkg|$act|$activePack|$useSquircle|$useBuiltIn"
                val iconBmp = iconCache.get(cacheKey) ?: run {
                    val processed = iconProcessor.processIcon(
                        packageName = pkg,
                        activityName = act,
                        rawDrawable = info.loadIcon(pm),
                        activeIconPack = activePack,
                        useSquircle = useSquircle,
                        useBuiltInSystemIcons = useBuiltIn
                    )
                    iconCache.put(cacheKey, processed)
                    processed
                }
                val origLabel = info.loadLabel(pm).toString().trim()
                val customLabel = prefs.getCustomLabel(pkg)
                AppInfo(
                    label = customLabel ?: origLabel,
                    originalLabel = origLabel,
                    packageName = pkg,
                    activityName = act,
                    icon = iconBmp
                )
            }
            .distinctBy { "${it.packageName}/${it.activityName}" }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    fun resolveDockApps(allApps: List<AppInfo>): List<AppInfo> {
        val dockTargets = listOf(
            listOf("dialer", "telecom", ".phone"),
            listOf("messaging", "mms", ".messages"),
            listOf("chrome", "browser", "sbrowser"),
            listOf("camera"),
            listOf("settings")
        )
        val chosen = mutableListOf<AppInfo>()
        for (keywords in dockTargets) {
            val match = allApps.firstOrNull { app ->
                val pkg = app.packageName.lowercase()
                keywords.any { pkg.contains(it) } && app !in chosen
            }
            if (match != null) chosen.add(match)
        }
        if (chosen.size < 5) {
            for (app in allApps) {
                if (app !in chosen) chosen.add(app)
                if (chosen.size == 5) break
            }
        }
        return chosen
    }

    fun buildHomeItems(allApps: List<AppInfo>, dockApps: List<AppInfo>): List<HomeItem> {
        val dockPkgs = dockApps.map { it.packageName }.toSet()
        val remaining = allApps.filter { it.packageName !in dockPkgs }

        val googleApps = remaining.filter {
            val p = it.packageName.lowercase()
            p.startsWith("com.google.android.") || p.contains("youtube") || p.contains("gmail")
        }
        val socialApps = remaining.filter {
            val p = it.packageName.lowercase()
            p.contains("whatsapp") || p.contains("instagram") || p.contains("telegram") ||
                p.contains("facebook") || p.contains("snapchat") || p.contains("twitter") || p.contains("discord")
        }
        val toolApps = remaining.filter {
            val p = it.packageName.lowercase()
            p.contains("clock") || p.contains("calculator") || p.contains("files") ||
                p.contains("documentsui") || p.contains("calendar") || p.contains("notes")
        }

        val items = mutableListOf<HomeItem>()
        val used = mutableSetOf<String>()

        fun addFolderIfValid(id: String, title: String, list: List<AppInfo>) {
            val unique = list.filter { it.packageName !in used }
            if (unique.size >= 2) {
                val preview = iconProcessor.createFolderPreview(unique.map { it.icon })
                items.add(HomeItem.Folder(FolderInfo(id, title, unique, preview)))
                used.addAll(unique.map { it.packageName })
            }
        }

        addFolderIfValid("folder_google", "Google", googleApps)
        addFolderIfValid("folder_social", "Social", socialApps)
        addFolderIfValid("folder_tools", "Tools", toolApps)

        remaining
            .filter { it.packageName !in used }
            .take(18)
            .forEach { items.add(HomeItem.App(it)) }

        return items
    }
}
