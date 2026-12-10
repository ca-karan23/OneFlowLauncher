/*
 * OneFlow Launcher v2.0 - MainActivity
 * HyperOS Edit Mode + One UI 7 Spring Physics + Pixel At-a-Glance/Search + Real Blur + AppWidgetHost + Per-App Editing
 */
package com.oneflow.launcher.ui

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.viewpager2.widget.ViewPager2
import com.oneflow.launcher.R
import com.oneflow.launcher.data.AppInfo
import com.oneflow.launcher.data.AppRepository
import com.oneflow.launcher.data.FolderInfo
import com.oneflow.launcher.data.HomeItem
import com.oneflow.launcher.data.LauncherPrefs
import com.oneflow.launcher.databinding.ActivityMainBinding
import com.oneflow.launcher.databinding.ItemAppIconBinding
import com.oneflow.launcher.service.OneFlowAccessibilityService
import kotlinx.coroutines.launch
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: LauncherPrefs
    private lateinit var repository: AppRepository

    private var allApps: List<AppInfo> = emptyList()
    private var isDrawerOpen = false
    private var isFolderOpen = false
    private var isEditMode = false
    private var isAppMenuOpen = false
    private var isQuickSheetOpen = false
    private var launchedExternalApp = false
    private var appLongPressHandled = false

    private var selectedMenuApp: AppInfo? = null
    private var pendingIconEditPackage: String? = null

    private lateinit var homePagerAdapter: PagedGridAdapter
    private lateinit var drawerPagerAdapter: PagedGridAdapter
    private lateinit var drawerVerticalAdapter: AppGridAdapter
    private lateinit var gestureDetector: GestureDetector

    private lateinit var appWidgetManager: AppWidgetManager
    private lateinit var appWidgetHost: AppWidgetHost
    private var pendingWidgetId: Int = -1

    private val pickCustomIconLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            val pkg = pendingIconEditPackage ?: return@registerForActivityResult
            if (uri != null) {
                val ok = repository.iconPackManager.saveCustomIconFromUri(pkg, uri)
                if (ok) {
                    repository.clearCache()
                    reloadApps()
                    Toast.makeText(this, "Custom icon updated", Toast.LENGTH_SHORT).show()
                }
            }
            pendingIconEditPackage = null
        }

    private val pickWidgetLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val widgetId = result.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
            if (result.resultCode == RESULT_OK && widgetId != -1) {
                attachWidget(widgetId)
            } else if (pendingWidgetId != -1) {
                appWidgetHost.deleteAppWidgetId(pendingWidgetId)
                pendingWidgetId = -1
            }
        }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            repository.clearCache()
            reloadApps()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = LauncherPrefs(this)
        repository = AppRepository(this, prefs)
        appWidgetManager = AppWidgetManager.getInstance(this)
        appWidgetHost = AppWidgetHost(this, 1024)

        setupAdapters()
        setupGestures()
        setupEditMode()
        setupQuickSheet()
        setupAppContextMenu()
        setupDrawerSearch()
        setupFolderOverlay()
        setupPixelSearchBar()
        setupBackHandling()
        registerPackageListener()

        restoreSavedWidget()
        applyVisualPreferences()
        reloadApps()
    }

    override fun onStart() {
        super.onStart()
        runCatching { appWidgetHost.startListening() }
    }

    override fun onStop() {
        runCatching { appWidgetHost.stopListening() }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        updateAtAGlance()
        applyVisualPreferences()
        if (launchedExternalApp) {
            launchedExternalApp = false
            SpringAnimator.animateHomeReturn(binding.homeLayer, prefs.animDurationScale, baseWallpaperBlur())
        }
        repository.clearCache()
        reloadApps()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(packageReceiver) }
        super.onDestroy()
    }

    private fun baseWallpaperBlur(): Float = prefs.wallpaperBlurRadius.toFloat()

    private fun applyVisualPreferences() {
        binding.wallpaperDimOverlay.alpha = prefs.wallpaperDimPercent / 100f
        binding.pixelSearchBar.visibility = if (prefs.showPixelSearchBar) View.VISIBLE else View.GONE
        val transformer = PageTransformers.forEffect(prefs.transitionEffect)
        binding.vpHomeWorkspace.setPageTransformer(transformer)
        binding.vpDrawerPages.setPageTransformer(transformer)
        if (!isDrawerOpen && !isFolderOpen && !isAppMenuOpen) {
            BlurHelper.setViewBlur(binding.homeLayer, baseWallpaperBlur())
        }
    }

    private fun updateAtAGlance() {
        val bm = getSystemService(BATTERY_SERVICE) as? BatteryManager
        val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        binding.tvAtAGlanceMeta.text = if (level in 1..100) "•  $level%" else ""
    }

    private fun setupAdapters() {
        val cols = prefs.gridColumns
        homePagerAdapter = PagedGridAdapter(
            pages = emptyList(),
            columns = cols,
            hideLabels = prefs.hideAppLabels,
            onAppClick = ::onAppClicked,
            onAppLongClick = ::onAppLongPressed,
            onFolderClick = { _, folder -> openFolderPopup(folder) }
        )
        binding.vpHomeWorkspace.adapter = homePagerAdapter
        binding.vpHomeWorkspace.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                renderDots(binding.llPageDots, homePagerAdapter.itemCount, position)
            }
        })

        drawerPagerAdapter = PagedGridAdapter(
            pages = emptyList(),
            columns = cols,
            hideLabels = prefs.hideAppLabels,
            onAppClick = ::onAppClicked,
            onAppLongClick = ::onAppLongPressed,
            onFolderClick = { _, _ -> }
        )
        binding.vpDrawerPages.adapter = drawerPagerAdapter
        binding.vpDrawerPages.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                renderDots(binding.llDrawerDots, drawerPagerAdapter.itemCount, position)
            }
        })

        drawerVerticalAdapter = AppGridAdapter(
            items = emptyList(),
            hideLabels = prefs.hideAppLabels,
            onAppClick = ::onAppClicked,
            onAppLongClick = ::onAppLongPressed,
            onFolderClick = { _, _ -> }
        )
        binding.rvDrawerVertical.layoutManager = GridLayoutManager(this, cols)
        binding.rvDrawerVertical.adapter = drawerVerticalAdapter
    }

    private fun setupGestures() {
        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!anyOverlayOpen() && prefs.doubleTapToSleep) {
                    if (!OneFlowAccessibilityService.lockScreen()) {
                        Toast.makeText(this@MainActivity, R.string.toast_enable_double_tap, Toast.LENGTH_LONG).show()
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                    return true
                }
                return false
            }

            override fun onLongPress(e: MotionEvent) {
                // Only enter Home Edit Mode if no app icon already handled this long-press
                if (!anyOverlayOpen() && !appLongPressHandled) {
                    if (prefs.lockHomeLayout) {
                        Toast.makeText(this@MainActivity, R.string.toast_layout_locked, Toast.LENGTH_SHORT).show()
                    } else {
                        binding.rootContainer.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        enterEditMode()
                    }
                }
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null || isFolderOpen || isAppMenuOpen || isQuickSheetOpen || isEditMode) return false
                val dy = e2.y - e1.y
                val dx = e2.x - e1.x
                if (abs(dy) > abs(dx) && abs(dy) > 90f) {
                    if (dy < 0 && !isDrawerOpen) {
                        openDrawer()
                        return true
                    } else if (dy > 0 && isDrawerOpen && !binding.rvDrawerVertical.canScrollVertically(-1)) {
                        closeDrawer()
                        return true
                    } else if (dy > 0 && !isDrawerOpen) {
                        expandNotificationShade()
                        return true
                    }
                }
                return false
            }
        })
    }

    private fun anyOverlayOpen(): Boolean =
        isDrawerOpen || isFolderOpen || isEditMode || isAppMenuOpen || isQuickSheetOpen

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            appLongPressHandled = false
        }
        gestureDetector.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    private fun setupEditMode() {
        binding.btnEditDone.setOnClickListener { exitEditMode() }
        binding.btnEditWallpaper.setOnClickListener {
            exitEditMode()
            startActivity(Intent(Intent.ACTION_SET_WALLPAPER))
        }
        binding.btnEditEffects.setOnClickListener { showEffectsPickerDialog() }
        binding.btnEditWidgets.setOnClickListener { launchWidgetPicker() }
        binding.btnEditSettings.setOnClickListener { openQuickSettingsSheet() }
    }

    private fun enterEditMode() {
        isEditMode = true
        SpringAnimator.enterEditMode(binding.homeLayer, binding.editModeOverlay, prefs.animDurationScale)
    }

    private fun exitEditMode() {
        isEditMode = false
        SpringAnimator.exitEditMode(binding.homeLayer, binding.editModeOverlay, prefs.animDurationScale)
    }

    private fun setupQuickSheet() {
        binding.quickSheetScrim.setOnClickListener { closeQuickSettingsSheet() }
        binding.quickSheetCard.setOnClickListener { /* consume */ }
        binding.btnCloseQuickSheet.setOnClickListener { closeQuickSettingsSheet() }

        binding.rowQuickTransitions.setOnClickListener { showEffectsPickerDialog() }
        binding.rowQuickIconPack.setOnClickListener {
            closeQuickSettingsSheet()
            exitEditMode()
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.swQuickPixelSearch.setOnCheckedChangeListener { _, checked ->
            prefs.showPixelSearchBar = checked
            applyVisualPreferences()
        }
        binding.swQuickHideLabels.setOnCheckedChangeListener { _, checked ->
            prefs.hideAppLabels = checked
            reloadApps()
        }
        binding.swQuickLockLayout.setOnCheckedChangeListener { _, checked ->
            prefs.lockHomeLayout = checked
        }
        binding.btnQuickMoreSettings.setOnClickListener {
            closeQuickSettingsSheet()
            exitEditMode()
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun openQuickSettingsSheet() {
        isQuickSheetOpen = true
        binding.swQuickPixelSearch.isChecked = prefs.showPixelSearchBar
        binding.swQuickHideLabels.isChecked = prefs.hideAppLabels
        binding.swQuickLockLayout.isChecked = prefs.lockHomeLayout
        SpringAnimator.openBottomSheet(binding.quickSheetScrim, binding.quickSheetCard, prefs.animDurationScale)
    }

    private fun closeQuickSettingsSheet() {
        isQuickSheetOpen = false
        SpringAnimator.closeBottomSheet(binding.quickSheetScrim, binding.quickSheetCard, prefs.animDurationScale)
    }

    private fun showEffectsPickerDialog() {
        val effects = arrayOf("Slide", "One UI Depth", "Cube", "Stack", "Fade")
        AlertDialog.Builder(this)
            .setTitle("Transition effects")
            .setSingleChoiceItems(effects, prefs.transitionEffect) { dialog, which ->
                prefs.transitionEffect = which
                applyVisualPreferences()
                dialog.dismiss()
            }
            .show()
    }

    private fun launchWidgetPicker() {
        pendingWidgetId = appWidgetHost.allocateAppWidgetId()
        val pickIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidgetId)
        }
        runCatching { pickWidgetLauncher.launch(pickIntent) }
            .onFailure { Toast.makeText(this, "No widgets available", Toast.LENGTH_SHORT).show() }
    }

    private fun attachWidget(widgetId: Int) {
        val info = appWidgetManager.getAppWidgetInfo(widgetId) ?: return
        prefs.savedWidgetId = widgetId
        val hostView = appWidgetHost.createView(this, widgetId, info)
        hostView.setAppWidget(widgetId, info)
        binding.widgetHostContainer.removeAllViews()
        binding.widgetHostContainer.addView(hostView)
        binding.widgetHostContainer.visibility = View.VISIBLE
        binding.widgetHostContainer.setOnLongClickListener {
            AlertDialog.Builder(this)
                .setTitle("Remove widget?")
                .setPositiveButton("Remove") { _, _ ->
                    appWidgetHost.deleteAppWidgetId(widgetId)
                    prefs.savedWidgetId = -1
                    binding.widgetHostContainer.removeAllViews()
                    binding.widgetHostContainer.visibility = View.GONE
                }
                .setNegativeButton("Cancel", null)
                .show()
            true
        }
        exitEditMode()
    }

    private fun restoreSavedWidget() {
        val savedId = prefs.savedWidgetId
        if (savedId != -1) {
            runCatching { attachWidget(savedId) }
        }
    }

    private fun setupPixelSearchBar() {
        binding.pixelSearchBar.setOnClickListener {
            openDrawer()
            binding.etDrawerSearch.requestFocus()
        }
    }

    private fun setupAppContextMenu() {
        binding.appMenuScrim.setOnClickListener { closeAppContextMenu() }
        binding.appMenuCard.setOnClickListener { /* consume */ }

        binding.btnMenuEditApp.setOnClickListener {
            val app = selectedMenuApp ?: return@setOnClickListener
            closeAppContextMenu()
            showEditAppDialog(app)
        }
        binding.btnMenuAppInfo.setOnClickListener {
            val app = selectedMenuApp ?: return@setOnClickListener
            closeAppContextMenu()
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${app.packageName}")
            })
        }
        binding.btnMenuHideApp.setOnClickListener {
            val app = selectedMenuApp ?: return@setOnClickListener
            closeAppContextMenu()
            prefs.hidePackage(app.packageName)
            reloadApps()
        }
        binding.btnMenuUninstall.setOnClickListener {
            val app = selectedMenuApp ?: return@setOnClickListener
            closeAppContextMenu()
            startActivity(Intent(Intent.ACTION_DELETE).apply {
                data = Uri.parse("package:${app.packageName}")
            })
        }
    }

    private fun onAppLongPressed(anchor: View, app: AppInfo) {
        appLongPressHandled = true
        anchor.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        selectedMenuApp = app
        isAppMenuOpen = true
        binding.ivMenuAppIcon.setImageBitmap(app.icon)
        binding.tvMenuAppName.text = app.label
        SpringAnimator.openModal(
            binding.appMenuScrim,
            binding.appMenuCard,
            binding.homeLayer,
            prefs.animDurationScale,
            prefs.drawerBlurEnabled
        )
    }

    private fun closeAppContextMenu() {
        isAppMenuOpen = false
        selectedMenuApp = null
        SpringAnimator.closeModal(
            binding.appMenuScrim,
            binding.appMenuCard,
            binding.homeLayer,
            prefs.animDurationScale,
            if (isDrawerOpen && prefs.drawerBlurEnabled) 36f else baseWallpaperBlur()
        )
    }

    private fun showEditAppDialog(app: AppInfo) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(52, 32, 52, 16)
        }
        val etName = EditText(this).apply {
            setText(app.label)
            hint = app.originalLabel
        }
        val animChoices = arrayOf("One UI Zoom (Default)", "Clip Reveal", "Scale Up", "Smooth Fade")
        var selectedAnim = prefs.getAppLaunchAnim(app.packageName)
        val tvAnim = TextView(this).apply {
            text = "Launch animation: ${animChoices[selectedAnim]} (tap to change)"
            setPadding(0, 28, 0, 12)
            setOnClickListener {
                selectedAnim = (selectedAnim + 1) % animChoices.size
                text = "Launch animation: ${animChoices[selectedAnim]} (tap to change)"
            }
        }
        container.addView(etName)
        container.addView(tvAnim)

        AlertDialog.Builder(this)
            .setTitle("Edit ${app.originalLabel}")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val newName = etName.text?.toString()?.trim()
                prefs.setCustomLabel(app.packageName, if (newName == app.originalLabel) null else newName)
                prefs.setAppLaunchAnim(app.packageName, selectedAnim)
                reloadApps()
            }
            .setNeutralButton("Change Icon") { _, _ ->
                pendingIconEditPackage = app.packageName
                pickCustomIconLauncher.launch(arrayOf("image/*"))
            }
            .setNegativeButton("Reset") { _, _ ->
                prefs.setCustomLabel(app.packageName, null)
                prefs.setAppLaunchAnim(app.packageName, 0)
                repository.iconPackManager.clearCustomIcon(app.packageName)
                repository.clearCache()
                reloadApps()
            }
            .show()
    }

    private fun setupDrawerSearch() {
        binding.btnDrawerSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.etDrawerSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderDrawerApps(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    private fun setupFolderOverlay() {
        binding.folderScrim.setOnClickListener { closeFolderPopup() }
        binding.folderCard.setOnClickListener { /* consume */ }
    }

    private fun setupBackHandling() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    isQuickSheetOpen -> closeQuickSettingsSheet()
                    isAppMenuOpen -> closeAppContextMenu()
                    isEditMode -> exitEditMode()
                    isFolderOpen -> closeFolderPopup()
                    isDrawerOpen -> closeDrawer()
                    binding.vpHomeWorkspace.currentItem != 0 -> binding.vpHomeWorkspace.currentItem = 0
                }
            }
        })
    }

    private fun reloadApps() {
        lifecycleScope.launch {
            allApps = repository.loadAllApps()
            val cols = prefs.gridColumns
            val rows = prefs.gridRows
            val hideLabels = prefs.hideAppLabels
            val dockApps = repository.resolveDockApps(allApps)
            renderDock(dockApps)

            val homeItems = repository.buildHomeItems(allApps, dockApps)
            val perHomePage = cols * (rows - 1).coerceAtLeast(4)
            val homePages = if (homeItems.isEmpty()) listOf(emptyList()) else homeItems.chunked(perHomePage)
            homePagerAdapter.update(homePages, cols, hideLabels)
            renderDots(
                binding.llPageDots,
                homePages.size,
                binding.vpHomeWorkspace.currentItem.coerceAtMost(homePages.lastIndex)
            )

            renderDrawerApps(binding.etDrawerSearch.text?.toString().orEmpty())
        }
    }

    private fun renderDock(dockApps: List<AppInfo>) {
        binding.llDock.removeAllViews()
        val inflater = LayoutInflater.from(this)
        dockApps.forEach { app ->
            val itemBinding = ItemAppIconBinding.inflate(inflater, binding.llDock, false)
            itemBinding.ivIcon.setImageBitmap(app.icon)
            itemBinding.tvLabel.visibility = View.GONE
            itemBinding.root.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            SpringAnimator.attachOneUiPressEffect(itemBinding.root)
            itemBinding.root.setOnClickListener { onAppClicked(itemBinding.ivIcon, app) }
            itemBinding.root.setOnLongClickListener {
                onAppLongPressed(itemBinding.root, app)
                true
            }
            binding.llDock.addView(itemBinding.root)
        }
    }

    private fun renderDrawerApps(query: String) {
        val cols = prefs.gridColumns
        val rows = prefs.gridRows
        val hideLabels = prefs.hideAppLabels
        val filtered = if (query.isBlank()) {
            allApps
        } else {
            allApps.filter { it.label.contains(query.trim(), ignoreCase = true) }
        }

        if (filtered.isEmpty()) {
            binding.tvDrawerEmpty.visibility = View.VISIBLE
            binding.vpDrawerPages.visibility = View.GONE
            binding.rvDrawerVertical.visibility = View.GONE
            binding.llDrawerDots.visibility = View.GONE
            return
        }

        binding.tvDrawerEmpty.visibility = View.GONE
        val homeItems = filtered.map { HomeItem.App(it) }

        if (prefs.isHorizontalDrawer && query.isBlank()) {
            binding.vpDrawerPages.visibility = View.VISIBLE
            binding.rvDrawerVertical.visibility = View.GONE
            binding.llDrawerDots.visibility = View.VISIBLE

            val perPage = cols * rows
            val pages = homeItems.chunked(perPage)
            drawerPagerAdapter.update(pages, cols, hideLabels)
            renderDots(
                binding.llDrawerDots,
                pages.size,
                binding.vpDrawerPages.currentItem.coerceAtMost(pages.lastIndex)
            )
        } else {
            binding.vpDrawerPages.visibility = View.GONE
            binding.llDrawerDots.visibility = View.GONE
            binding.rvDrawerVertical.visibility = View.VISIBLE
            (binding.rvDrawerVertical.layoutManager as? GridLayoutManager)?.spanCount = cols
            drawerVerticalAdapter.submitItems(homeItems, hideLabels)
        }
    }

    private fun openDrawer() {
        isDrawerOpen = true
        SpringAnimator.openDrawer(
            binding.drawerOverlay,
            binding.homeLayer,
            prefs.animDurationScale,
            prefs.drawerBlurEnabled
        )
    }

    private fun closeDrawer() {
        isDrawerOpen = false
        binding.etDrawerSearch.setText("")
        SpringAnimator.closeDrawer(
            binding.drawerOverlay,
            binding.homeLayer,
            prefs.animDurationScale,
            baseWallpaperBlur()
        )
    }

    private fun openFolderPopup(folder: FolderInfo) {
        isFolderOpen = true
        binding.tvFolderTitle.text = folder.title
        binding.rvFolderApps.layoutManager = GridLayoutManager(this, 3)
        binding.rvFolderApps.adapter = AppGridAdapter(
            items = folder.apps.map { HomeItem.App(it) },
            hideLabels = prefs.hideAppLabels,
            onAppClick = { v, app ->
                closeFolderPopup()
                onAppClicked(v, app)
            },
            onAppLongClick = ::onAppLongPressed,
            onFolderClick = { _, _ -> }
        )
        SpringAnimator.openModal(
            binding.folderScrim,
            binding.folderCard,
            binding.homeLayer,
            prefs.animDurationScale,
            prefs.drawerBlurEnabled
        )
    }

    private fun closeFolderPopup() {
        isFolderOpen = false
        SpringAnimator.closeModal(
            binding.folderScrim,
            binding.folderCard,
            binding.homeLayer,
            prefs.animDurationScale,
            baseWallpaperBlur()
        )
    }

    private fun onAppClicked(iconView: View, app: AppInfo) {
        if (isEditMode) {
            exitEditMode()
            return
        }
        launchedExternalApp = true
        val animStyle = prefs.getAppLaunchAnim(app.packageName)
        SpringAnimator.launchAppWithAnimation(this, iconView, app, animStyle, binding.homeLayer)
    }

    private fun renderDots(container: LinearLayout, count: Int, activeIndex: Int) {
        container.removeAllViews()
        if (count <= 1) return
        val margin = (4 * resources.displayMetrics.density).toInt()
        for (i in 0 until count) {
            val dot = View(this)
            val isActive = i == activeIndex
            dot.setBackgroundResource(if (isActive) R.drawable.bg_page_dot_active else R.drawable.bg_page_dot_inactive)
            val w = ((if (isActive) 16 else 6) * resources.displayMetrics.density).toInt()
            val h = (6 * resources.displayMetrics.density).toInt()
            dot.layoutParams = LinearLayout.LayoutParams(w, h).apply {
                setMargins(margin, 0, margin, 0)
            }
            container.addView(dot)
        }
    }

    @SuppressLint("WrongConstant")
    private fun expandNotificationShade() {
        runCatching {
            val service = getSystemService("statusbar")
            val clazz = Class.forName("android.app.StatusBarManager")
            clazz.getMethod("expandNotificationsPanel").invoke(service)
        }
    }

    private fun registerPackageListener() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, packageReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }
}
