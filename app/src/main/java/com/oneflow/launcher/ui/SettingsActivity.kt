package com.oneflow.launcher.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.oneflow.launcher.data.AppRepository
import com.oneflow.launcher.data.LauncherPrefs
import com.oneflow.launcher.databinding.ActivitySettingsBinding
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: LauncherPrefs
    private lateinit var repository: AppRepository

    private val importZipLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@registerForActivityResult
            Toast.makeText(this, "Importing icon pack…", Toast.LENGTH_SHORT).show()
            lifecycleScope.launch {
                val count = repository.iconPackManager.importZipIconPack(uri)
                if (count > 0) {
                    prefs.activeIconPack = "imported_zip"
                    prefs.importedZipName = "Imported ZIP ($count icons)"
                    refreshLabels()
                    Toast.makeText(this@SettingsActivity, "Applied $count icons from ZIP!", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@SettingsActivity, "No PNG/WebP icons found in ZIP", Toast.LENGTH_LONG).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = LauncherPrefs(this)
        repository = AppRepository(this, prefs)

        refreshLabels()
        bindSwitches()
        bindRows()
    }

    private fun refreshLabels() {
        binding.tvValDrawerMode.text = if (prefs.isHorizontalDrawer) "Horizontal" else "Vertical"
        binding.tvValTransition.text = prefs.transitionEffectName
        binding.tvValAnimSpeed.text = prefs.animSpeedName
        binding.tvValGrid.text = prefs.gridLabel
        binding.tvValWallpaperFx.text =
            if (prefs.wallpaperBlurRadius == 0 && prefs.wallpaperDimPercent == 0) "Off"
            else "Blur ${prefs.wallpaperBlurRadius} • Dim ${prefs.wallpaperDimPercent}%"

        binding.tvValIconPack.text = when (prefs.activeIconPack) {
            "builtin" -> "One UI Built-in"
            "imported_zip" -> prefs.importedZipName.ifBlank { "Imported ZIP" }
            else -> {
                val installed = repository.iconPackManager.listInstalledIconPacks()
                installed.firstOrNull { it.packageName == prefs.activeIconPack }?.label ?: prefs.activeIconPack
            }
        }
    }

    private fun bindSwitches() {
        binding.swPixelSearch.isChecked = prefs.showPixelSearchBar
        binding.swDoubleTapSleep.isChecked = prefs.doubleTapToSleep
        binding.swSquircleIcons.isChecked = prefs.useSquircleMask
        binding.swDrawerBlur.isChecked = prefs.drawerBlurEnabled
        binding.swHideLabels.isChecked = prefs.hideAppLabels
        binding.swLockLayout.isChecked = prefs.lockHomeLayout

        binding.swPixelSearch.setOnCheckedChangeListener { _, checked -> prefs.showPixelSearchBar = checked }
        binding.swDoubleTapSleep.setOnCheckedChangeListener { _, checked -> prefs.doubleTapToSleep = checked }
        binding.swSquircleIcons.setOnCheckedChangeListener { _, checked -> prefs.useSquircleMask = checked }
        binding.swDrawerBlur.setOnCheckedChangeListener { _, checked -> prefs.drawerBlurEnabled = checked }
        binding.swHideLabels.setOnCheckedChangeListener { _, checked -> prefs.hideAppLabels = checked }
        binding.swLockLayout.setOnCheckedChangeListener { _, checked -> prefs.lockHomeLayout = checked }
    }

    private fun bindRows() {
        binding.btnBack.setOnClickListener { finish() }

        binding.rowDrawerMode.setOnClickListener {
            val modes = arrayOf("Horizontal (One UI Pages)", "Vertical (Pixel A-Z)")
            AlertDialog.Builder(this)
                .setTitle("App drawer style")
                .setSingleChoiceItems(modes, if (prefs.isHorizontalDrawer) 0 else 1) { d, which ->
                    prefs.isHorizontalDrawer = (which == 0)
                    refreshLabels()
                    d.dismiss()
                }
                .show()
        }

        binding.rowTransitionEffect.setOnClickListener {
            val effects = arrayOf("Slide", "One UI Depth", "Cube", "Stack", "Fade")
            AlertDialog.Builder(this)
                .setTitle("Transition effects")
                .setSingleChoiceItems(effects, prefs.transitionEffect) { d, which ->
                    prefs.transitionEffect = which
                    refreshLabels()
                    d.dismiss()
                }
                .show()
        }

        binding.rowAnimSpeed.setOnClickListener {
            val speeds = arrayOf("Fast (0.75x)", "Balanced (1.0x)", "Relaxed One UI (1.25x)")
            AlertDialog.Builder(this)
                .setTitle("Animation speed")
                .setSingleChoiceItems(speeds, prefs.animSpeedLevel) { d, which ->
                    prefs.animSpeedLevel = which
                    refreshLabels()
                    d.dismiss()
                }
                .show()
        }

        binding.rowIconPack.setOnClickListener { showIconPackPicker() }
        binding.rowImportZip.setOnClickListener {
            importZipLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
        }
        binding.rowWallpaperEffects.setOnClickListener { showWallpaperEffectsDialog() }

        binding.rowGridLayout.setOnClickListener {
            val grids = arrayOf("4×5", "4×6", "5×5", "5×6")
            AlertDialog.Builder(this)
                .setTitle("Home screen layout")
                .setSingleChoiceItems(grids, prefs.gridPreset) { d, which ->
                    prefs.gridPreset = which
                    refreshLabels()
                    d.dismiss()
                }
                .show()
        }

        binding.rowHiddenApps.setOnClickListener { showHiddenAppsDialog() }
        binding.rowAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        binding.rowDefaultLauncher.setOnClickListener {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }
    }

    private fun showIconPackPicker() {
        val installed = repository.iconPackManager.listInstalledIconPacks()
        val ids = mutableListOf("builtin")
        val names = mutableListOf("One UI Built-in")
        if (repository.iconPackManager.hasImportedZip()) {
            ids.add("imported_zip")
            names.add(prefs.importedZipName.ifBlank { "Imported ZIP Icon Pack" })
        }
        installed.forEach {
            ids.add(it.packageName)
            names.add("${it.label} (APK)")
        }

        val currentIdx = ids.indexOf(prefs.activeIconPack).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Choose Icon Pack")
            .setSingleChoiceItems(names.toTypedArray(), currentIdx) { d, which ->
                prefs.activeIconPack = ids[which]
                refreshLabels()
                d.dismiss()
            }
            .show()
    }

    private fun showWallpaperEffectsDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(52, 32, 52, 16)
        }
        val tvBlur = TextView(this).apply { text = "Wallpaper Blur: ${prefs.wallpaperBlurRadius}" }
        val sbBlur = SeekBar(this).apply {
            max = 25
            progress = prefs.wallpaperBlurRadius
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) {
                    tvBlur.text = "Wallpaper Blur: $p"
                }
                override fun onStartTrackingTouch(s: SeekBar?) = Unit
                override fun onStopTrackingTouch(s: SeekBar?) = Unit
            })
        }
        val tvDim = TextView(this).apply {
            text = "Wallpaper Dim: ${prefs.wallpaperDimPercent}%"
            setPadding(0, 28, 0, 0)
        }
        val sbDim = SeekBar(this).apply {
            max = 60
            progress = prefs.wallpaperDimPercent
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) {
                    tvDim.text = "Wallpaper Dim: $p%"
                }
                override fun onStartTrackingTouch(s: SeekBar?) = Unit
                override fun onStopTrackingTouch(s: SeekBar?) = Unit
            })
        }
        box.addView(tvBlur)
        box.addView(sbBlur)
        box.addView(tvDim)
        box.addView(sbDim)

        AlertDialog.Builder(this)
            .setTitle("Wallpaper Effects (OxygenOS style)")
            .setView(box)
            .setPositiveButton("Apply") { _, _ ->
                prefs.wallpaperBlurRadius = sbBlur.progress
                prefs.wallpaperDimPercent = sbDim.progress
                refreshLabels()
            }
            .setNegativeButton("Reset") { _, _ ->
                prefs.wallpaperBlurRadius = 0
                prefs.wallpaperDimPercent = 0
                refreshLabels()
            }
            .show()
    }

    private fun showHiddenAppsDialog() {
        lifecycleScope.launch {
            val apps = repository.loadAllApps(includeHidden = true)
            val labels = apps.map { it.label }.toTypedArray()
            val hiddenSet = prefs.hiddenPackages.toMutableSet()
            val checked = BooleanArray(apps.size) { apps[it].packageName in hiddenSet }

            AlertDialog.Builder(this@SettingsActivity)
                .setTitle("Hidden apps")
                .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                    val pkg = apps[which].packageName
                    if (isChecked) hiddenSet.add(pkg) else hiddenSet.remove(pkg)
                }
                .setPositiveButton("Save") { _, _ ->
                    prefs.hiddenPackages = hiddenSet
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }
}
