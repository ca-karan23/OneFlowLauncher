/*
 * OneFlow Launcher - MainActivity
 * Targets: Tecno Camon 15 CD7 (Android 10, Helio P22) & Redmi Note 14 5G (120Hz)
 */
package com.oneflow.launcher.ui

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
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
    private var launchedExternalApp = false

    private lateinit var homePagerAdapter: PagedGridAdapter
    private lateinit var drawerPagerAdapter: PagedGridAdapter
    private lateinit var drawerVerticalAdapter: AppGridAdapter
    private lateinit var gestureDetector: GestureDetector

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

        setupAdapters()
        setupGestures()
        setupDrawerSearch()
        setupFolderOverlay()
        setupBackHandling()
        registerPackageListener()

        reloadApps()
    }

    override fun onResume() {
        super.onResume()
        if (launchedExternalApp) {
            launchedExternalApp = false
            SpringAnimator.animateHomeReturn(binding.homeLayer, prefs.animDurationScale)
        }
        reloadApps()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(packageReceiver) }
        super.onDestroy()
    }

    private fun setupAdapters() {
        val cols = prefs.gridColumns
        homePagerAdapter = PagedGridAdapter(
            pages = emptyList(),
            columns = cols,
            onAppClick = ::onAppClicked,
            onAppLongClick = ::showAppContextMenu,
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
            onAppClick = ::onAppClicked,
            onAppLongClick = ::showAppContextMenu,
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
            onAppClick = ::onAppClicked,
            onAppLongClick = ::showAppContextMenu,
            onFolderClick = { _, _ -> }
        )
        binding.rvDrawerVertical.layoutManager = GridLayoutManager(this, cols)
        binding.rvDrawerVertical.adapter = drawerVerticalAdapter
    }

    private fun setupGestures() {
        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!isDrawerOpen && !isFolderOpen && prefs.doubleTapToSleep) {
                    if (!OneFlowAccessibilityService.lockScreen()) {
                        Toast.makeText(this@MainActivity, R.string.toast_enable_double_tap, Toast.LENGTH_LONG).show()
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                    return true
                }
                return false
            }

            override fun onLongPress(e: MotionEvent) {
                if (!isDrawerOpen && !isFolderOpen) {
                    showHomeOptionsMenu(binding.clockHeader)
                }
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null || isFolderOpen) return false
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

        binding.clockHeader.setOnLongClickListener {
            showHomeOptionsMenu(it)
            true
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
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
        binding.folderCard.setOnClickListener { /* Consume clicks inside card */ }
    }

    private fun setupBackHandling() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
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
            val dockApps = repository.resolveDockApps(allApps)
            renderDock(dockApps)

            val homeItems = repository.buildHomeItems(allApps, dockApps)
            val perHomePage = cols * 4
            val homePages = if (homeItems.isEmpty()) listOf(emptyList()) else homeItems.chunked(perHomePage)
            homePagerAdapter.update(homePages, cols)
            renderDots(binding.llPageDots, homePages.size, binding.vpHomeWorkspace.currentItem.coerceAtMost(homePages.lastIndex))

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
                showAppContextMenu(itemBinding.root, app)
                true
            }
            binding.llDock.addView(itemBinding.root)
        }
    }

    private fun renderDrawerApps(query: String) {
        val cols = prefs.gridColumns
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

            val perPage = cols * 5
            val pages = homeItems.chunked(perPage)
            drawerPagerAdapter.update(pages, cols)
            renderDots(binding.llDrawerDots, pages.size, binding.vpDrawerPages.currentItem.coerceAtMost(pages.lastIndex))
        } else {
            binding.vpDrawerPages.visibility = View.GONE
            binding.llDrawerDots.visibility = View.GONE
            binding.rvDrawerVertical.visibility = View.VISIBLE
            (binding.rvDrawerVertical.layoutManager as? GridLayoutManager)?.spanCount = cols
            drawerVerticalAdapter.submitItems(homeItems)
        }
    }

    private fun openDrawer() {
        isDrawerOpen = true
        SpringAnimator.openDrawer(binding.drawerOverlay, binding.homeLayer, prefs.animDurationScale)
    }

    private fun closeDrawer() {
        isDrawerOpen = false
        binding.etDrawerSearch.setText("")
        SpringAnimator.closeDrawer(binding.drawerOverlay, binding.homeLayer, prefs.animDurationScale)
    }

    private fun openFolderPopup(folder: FolderInfo) {
        isFolderOpen = true
        binding.tvFolderTitle.text = folder.title
        binding.rvFolderApps.layoutManager = GridLayoutManager(this, 3)
        binding.rvFolderApps.adapter = AppGridAdapter(
            items = folder.apps.map { HomeItem.App(it) },
            onAppClick = { v, app ->
                closeFolderPopup()
                onAppClicked(v, app)
            },
            onAppLongClick = ::showAppContextMenu,
            onFolderClick = { _, _ -> }
        )
        SpringAnimator.openFolder(binding.folderScrim, binding.folderCard, prefs.animDurationScale)
    }

    private fun closeFolderPopup() {
        isFolderOpen = false
        SpringAnimator.closeFolder(binding.folderScrim, binding.folderCard, prefs.animDurationScale)
    }

    private fun onAppClicked(iconView: View, app: AppInfo) {
        launchedExternalApp = true
        SpringAnimator.launchAppWithAnimation(this, iconView, app, binding.homeLayer)
    }

    private fun showAppContextMenu(anchor: View, app: AppInfo) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, R.string.action_app_info)
            menu.add(0, 2, 1, R.string.action_hide_app)
            menu.add(0, 3, 2, R.string.action_uninstall)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${app.packageName}")
                        })
                        true
                    }
                    2 -> {
                        prefs.hidePackage(app.packageName)
                        reloadApps()
                        true
                    }
                    3 -> {
                        startActivity(Intent(Intent.ACTION_DELETE).apply {
                            data = Uri.parse("package:${app.packageName}")
                        })
                        true
                    }
                    else -> false
                }
            }
            show()
        }
    }

    private fun showHomeOptionsMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, R.string.action_launcher_settings)
            menu.add(0, 2, 1, R.string.action_wallpapers)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> {
                        startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                        true
                    }
                    2 -> {
                        startActivity(Intent(Intent.ACTION_SET_WALLPAPER))
                        true
                    }
                    else -> false
                }
            }
            show()
        }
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
