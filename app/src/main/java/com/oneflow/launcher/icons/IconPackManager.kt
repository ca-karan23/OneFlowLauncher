/*
 * Supports:
 * 1. Installed third-party Icon Pack APKs (ADW / Nova / Apex / Go / AlphaOne One UI)
 * 2. Direct .zip Icon Pack import (e.g. com.alphaone.oneui.iconpack.zip) from device storage
 * 3. Per-app custom image icons saved in filesDir/custom_icons/
 */
package com.oneflow.launcher.icons

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

data class InstalledIconPack(
    val packageName: String,
    val label: String
)

class IconPackManager(private val context: Context) {

    private val importedDir = File(context.filesDir, "imported_iconpack")
    private val customIconsDir = File(context.filesDir, "custom_icons").apply { mkdirs() }

    private var cachedPackId: String? = null
    private var appFilterMap: MutableMap<String, String> = mutableMapOf()
    private var pkgFallbackMap: MutableMap<String, String> = mutableMapOf()
    private var packResources: Resources? = null
    private var zipFileIndex: MutableMap<String, File> = mutableMapOf()

    fun listInstalledIconPacks(): List<InstalledIconPack> {
        val pm = context.packageManager
        val actions = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.anddoes.launcher.THEME",
            "com.gau.go.launcherex.theme"
        )
        val found = linkedMapOf<String, InstalledIconPack>()
        for (action in actions) {
            val resolved = pm.queryIntentActivities(Intent(action), PackageManager.MATCH_ALL)
            for (ri in resolved) {
                val pkg = ri.activityInfo.packageName
                if (pkg !in found) {
                    found[pkg] = InstalledIconPack(pkg, ri.loadLabel(pm).toString())
                }
            }
        }
        return found.values.sortedBy { it.label.lowercase() }
    }

    suspend fun importZipIconPack(uri: Uri): Int = withContext(Dispatchers.IO) {
        if (importedDir.exists()) importedDir.deleteRecursively()
        importedDir.mkdirs()

        var extractedCount = 0
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val name = entry.name.lowercase()
                        val baseName = File(entry.name).name
                        val isXml = baseName.equals("appfilter.xml", ignoreCase = true)
                        val isImage = name.endsWith(".png") || name.endsWith(".webp")
                        if ((isXml || isImage) && baseName.isNotBlank() && !baseName.startsWith(".")) {
                            val outFile = File(importedDir, baseName.lowercase())
                            FileOutputStream(outFile).use { fos ->
                                zis.copyTo(fos)
                            }
                            if (isImage) extractedCount++
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        cachedPackId = null
        extractedCount
    }

    fun hasImportedZip(): Boolean =
        importedDir.exists() && (importedDir.listFiles()?.isNotEmpty() == true)

    fun saveCustomIconFromUri(packageName: String, uri: Uri): Boolean {
        return runCatching {
            val outFile = File(customIconsDir, "$packageName.png")
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bmp = BitmapFactory.decodeStream(input) ?: return false
                val scaled = Bitmap.createScaledBitmap(bmp, 192, 192, true)
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.PNG, 95, fos)
                }
                if (scaled !== bmp) scaled.recycle()
                bmp.recycle()
            }
            true
        }.getOrDefault(false)
    }

    fun clearCustomIcon(packageName: String) {
        File(customIconsDir, "$packageName.png").delete()
    }

    fun loadPerAppCustomIcon(packageName: String): Bitmap? {
        val file = File(customIconsDir, "$packageName.png")
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    fun ensureLoaded(packId: String) {
        if (cachedPackId == packId) return
        cachedPackId = packId
        appFilterMap.clear()
        pkgFallbackMap.clear()
        zipFileIndex.clear()
        packResources = null

        when (packId) {
            "builtin" -> return
            "imported_zip" -> loadImportedZipIndex()
            else -> loadInstalledApkPack(packId)
        }
    }

    fun getIconFromActivePack(packId: String, packageName: String, activityName: String): Drawable? {
        ensureLoaded(packId)
        if (packId == "builtin") return null

        val compKey = "$packageName/$activityName"
        val drawableName = appFilterMap[compKey] ?: pkgFallbackMap[packageName]

        if (packId == "imported_zip") {
            val file = drawableName?.let { zipFileIndex[it.lowercase()] }
                ?: zipFileIndex[packageName.substringAfterLast('.').lowercase()]
                ?: return null
            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            return android.graphics.drawable.BitmapDrawable(context.resources, bmp)
        }

        val res = packResources ?: return null
        if (drawableName == null) return null
        val id = res.getIdentifier(drawableName, "drawable", packId)
        if (id == 0) return null
        return runCatching { res.getDrawable(id, null) }.getOrNull()
    }

    private fun loadImportedZipIndex() {
        if (!importedDir.exists()) return
        importedDir.listFiles()?.forEach { f ->
            val lower = f.name.lowercase()
            if (lower.endsWith(".png") || lower.endsWith(".webp")) {
                zipFileIndex[f.nameWithoutExtension.lowercase()] = f
            }
        }
        val filterFile = File(importedDir, "appfilter.xml")
        if (filterFile.exists()) {
            runCatching {
                FileInputStream(filterFile).use { fis ->
                    val parser = Xml.newPullParser()
                    parser.setInput(fis, "UTF-8")
                    parseAppFilter(parser)
                }
            }
        }
    }

    private fun loadInstalledApkPack(packPackage: String) {
        runCatching {
            val res = context.packageManager.getResourcesForApplication(packPackage)
            packResources = res
            val xmlId = res.getIdentifier("appfilter", "xml", packPackage)
            if (xmlId != 0) {
                parseAppFilter(res.getXml(xmlId))
            } else {
                res.assets.open("appfilter.xml").use { input ->
                    val parser = Xml.newPullParser()
                    parser.setInput(input, "UTF-8")
                    parseAppFilter(parser)
                }
            }
        }
    }

    private fun parseAppFilter(parser: XmlPullParser) {
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") {
                val component = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")
                if (!component.isNullOrBlank() && !drawable.isNullOrBlank()) {
                    val cleaned = component.removePrefix("ComponentInfo{").removeSuffix("}")
                    appFilterMap[cleaned] = drawable
                    val pkg = cleaned.substringBefore('/')
                    if (pkg.isNotBlank() && pkg !in pkgFallbackMap) {
                        pkgFallbackMap[pkg] = drawable
                    }
                }
            }
            event = parser.next()
        }
    }
}
