package com.oneflow.launcher.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.SeekBar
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = LauncherPrefs(this)
        repository = AppRepository(this, prefs)

        bindCurrentValues()
        bindListeners()
    }

    private fun bindCurrentValues() {
        binding.swHorizontalDrawer.isChecked = prefs.isHorizontalDrawer
        binding.swFiveColumns.isChecked = prefs.gridColumns == 5
        binding.swSquircleIcons.isChecked = prefs.useSquircleMask
        binding.swBuiltInIcons.isChecked = prefs.useBuiltInSystemIcons
        binding.swDoubleTapSleep.isChecked = prefs.doubleTapToSleep
        binding.sbAnimSpeed.progress = prefs.animSpeedLevel
        updateAnimLabel(prefs.animSpeedLevel)
    }

    private fun bindListeners() {
        binding.swHorizontalDrawer.setOnCheckedChangeListener { _, checked ->
            prefs.isHorizontalDrawer = checked
        }
        binding.swFiveColumns.setOnCheckedChangeListener { _, checked ->
            prefs.gridColumns = if (checked) 5 else 4
        }
        binding.swSquircleIcons.setOnCheckedChangeListener { _, checked ->
            prefs.useSquircleMask = checked
        }
        binding.swBuiltInIcons.setOnCheckedChangeListener { _, checked ->
            prefs.useBuiltInSystemIcons = checked
        }
        binding.swDoubleTapSleep.setOnCheckedChangeListener { _, checked ->
            prefs.doubleTapToSleep = checked
        }

        binding.sbAnimSpeed.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                prefs.animSpeedLevel = progress
                updateAnimLabel(progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        binding.btnHiddenApps.setOnClickListener { showHiddenAppsDialog() }
        binding.btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        binding.btnDefaultLauncher.setOnClickListener {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }
    }

    private fun updateAnimLabel(level: Int) {
        val text = when (level) {
            0 -> "Spring Animation Speed: Snappy (0.75x)"
            2 -> "Spring Animation Speed: Relaxed (1.25x)"
            else -> "Spring Animation Speed: One UI Smooth (1.0x)"
        }
        binding.tvAnimSpeedLabel.text = text
    }

    private fun showHiddenAppsDialog() {
        lifecycleScope.launch {
            val apps = repository.loadAllApps(includeHidden = true)
            val labels = apps.map { it.label }.toTypedArray()
            val hiddenSet = prefs.hiddenPackages.toMutableSet()
            val checked = BooleanArray(apps.size) { apps[it].packageName in hiddenSet }

            AlertDialog.Builder(this@SettingsActivity)
                .setTitle("Hidden Apps")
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
