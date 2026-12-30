package top.niunaijun.blackboxa.view.main

import android.content.Context
import android.view.animation.DecelerateInterpolator
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.text.TextWatcher
import android.text.Editable
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.RecyclerView
import top.niunaijun.blackboxa.view.setting.SettingFragment
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.LinearLayoutManager
import com.afollestad.materialdialogs.MaterialDialog
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.app.AppManager
import top.niunaijun.blackboxa.databinding.ActivityMainBinding
import top.niunaijun.blackboxa.util.CrashReporter
import top.niunaijun.blackboxa.util.inflate
import top.niunaijun.blackboxa.view.base.BaseActivity
import top.niunaijun.blackboxa.view.fake.FakeManagerActivity
import top.niunaijun.blackboxa.view.list.ListActivity
import top.niunaijun.blackboxa.vpn.TwinSpaceVpn

/**
 * TwinSpace home: a vertically scrolling list of Space cards (see
 * [SpacesAdapter]). This replaces the upstream ViewPager-of-pages home; the
 * engine calls and the per-space data flow are unchanged.
 */
class MainActivity : BaseActivity(), SpacesAdapter.Callbacks {

    private val viewBinding: ActivityMainBinding by inflate()

    private lateinit var spacesAdapter: SpacesAdapter
    private var activeTab = 0
    private var chromeReady = false
    private var refreshJob: Job? = null
    private var refreshQueued = false
    private var spacesLoadFailed = false
    private var restoredPendingIds = intArrayOf()
    private lateinit var tabBackCallback: OnBackPressedCallback
    private val settingsTag = "twinnest_settings_tab"

    /**
     * TwinSpace: onStart() used to reload every Space on every return to
     * the home screen, even when nothing changed. Remember the last
     * loaded user list and skip the reload when it is unchanged. A new
     * app still shows up: installs go through installIntoSpace(), and a
     * new or deleted Space changes the user list.
     */
    private var lastRefreshedUserIds: List<Int> = emptyList()
    private var spacesLoaded = false

    /**
     * A1: keep the engine callback in a field so it can be removed.
     * Previously initSpaces() registered a new anonymous callback on every
     * onCreate() and never removed it, so dead MainActivity copies piled up
     * in BlackBoxCore and each one refreshed every Space when services
     * became available. The same instance is now removed in onDestroy().
     */
    private val serviceAvailableCallback = Runnable {
        Log.d(TAG, "Services became available, refreshing spaces")
        runOnUiThread { refreshSpaces() }
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val STORAGE_PERMISSION_REQUEST_CODE = 1001

        fun start(context: Context) {
            val intent = Intent(context, MainActivity::class.java)
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activeTab = savedInstanceState?.getInt("tn_active_tab", 0)?.coerceIn(0, 2) ?: 0
        restoredPendingIds = savedInstanceState?.getIntArray("tn_pending_space_ids") ?: intArrayOf()
        Log.e("TS_BOOT", "MainActivity.onCreate start")

        // TwinSpace diagnostic: if the previous launch crashed, show the
        // saved report instead of starting normally (the normal start is
        // what crashed). If it died with no Java trace, it was a native
        // crash, and that is shown instead.
        try {
            if (CrashReporter.hasReport(this)) {
                showCrashReportDialog()
                return
            }
            if (CrashReporter.previousLaunchDied) {
                showNativeCrashDialog()
                return
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking crash report: ${e.message}")
        }
        Log.e("TS_BOOT", "MainActivity.onCreate reaching initNormal")
        initNormal()
    }

    private fun initNormal() {
        Log.e("TS_BOOT", "MainActivity.initNormal start")
        try {
            try {
                BlackBoxCore.get().onBeforeMainActivityOnCreate(this)
            } catch (e: Exception) {
                Log.e(TAG, "Error in onBeforeMainActivityOnCreate: ${e.message}")
            }

            setContentView(viewBinding.root)
            viewBinding.headerLogo.setImageResource(top.niunaijun.blackboxa.appearance.AppearanceSettings.drawable(this, top.niunaijun.blackboxa.appearance.AppearanceSettings.icon(this)))
            initSpaces()
            initFab()
            initChrome()

            // Storage access is optional and can be managed in Settings > Permissions.
            // Do not re-prompt on every launch after the user revokes it.

            // TwinSpace, 2026-11-27: only ask for VPN permission when the
            // user actually uses the VPN (left it on). Previously this
            // prompted on every cold start even when the VPN was off and
            // never used, so a user who denied once was re-prompted on
            // the next launch.
            if (AppManager.mBlackBoxLoader.useVpnNetwork()) {
                checkVpnPermission()
            }

            // If the user left the USA VPN on, reconnect it now that the app
            // is open, so clones get the USA IP right away. No-ops when the
            // VPN is off, when no WireGuard config is saved yet, or when VPN
            // permission has not been granted (see vpnPermissionResult).
            TwinSpaceVpn.maybeAutoStart(this)

            try {
                BlackBoxCore.get().onAfterMainActivityOnCreate(this)
            } catch (e: Exception) {
                Log.e(TAG, "Error in onAfterMainActivityOnCreate: ${e.message}")
            }

            // Startup completed: this launch was clean.
            try {
                CrashReporter.markClean(this)
            } catch (e: Exception) {
                Log.e(TAG, "Error marking clean launch: ${e.message}")
            }
            Log.e("TS_BOOT", "MainActivity.initNormal done")
        } catch (e: Exception) {
            Log.e(TAG, "Critical error in onCreate: ${e.message}")

            showErrorDialog("Failed to initialize app: ${e.message}")
        }
    }

    /**
     * TwinSpace, 2026-11-27: restart the whole app process. This is what
     * "Clear & retry" must do. When a crash report exists, App skips the
     * engine init (attachBaseContext / onCreate return early so the report
     * dialog can appear), so calling initNormal() directly here could
     * never recover — BlackBoxCore was never attached/initialised and
     * onBeforeMainActivityOnCreate / initSpaces would fail or crash again.
     * Restarting lets App run its full engine init (the report/marker is
     * already cleared by the caller, so it no longer skips it).
     */
    private fun restartApp() {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            // Kill this half-initialised process so the relaunch starts
            // fresh; the startActivity Intent is already with the system.
            Runtime.getRuntime().exit(0)
        } else {
            // No launcher intent (should not happen) — fall back to the
            // old behaviour rather than leaving the user stuck.
            Log.e(TAG, "restartApp: no launch intent, falling back to initNormal")
            initNormal()
        }
    }

    private fun showCrashReportDialog() {
        val report = CrashReporter.readReport(this)
        val text = "The app crashed on the last launch. Please share this report so the crash can be fixed.\n\n" + report
        val scroll = ScrollView(this)
        val textView = TextView(this)
        textView.text = text
        textView.setTextIsSelectable(true)
        val pad = (16 * resources.displayMetrics.density).toInt()
        textView.setPadding(pad, pad, pad, pad)
        scroll.addView(textView)
        AlertDialog.Builder(this)
            .setTitle("TwinNest crash report")
            .setView(scroll)
            .setPositiveButton("Share") { _, _ ->
                CrashReporter.shareReport(this, report)
            }
            .setNegativeButton("Clear & retry") { _, _ ->
                CrashReporter.clearReport(this)
                CrashReporter.clearMarker(this)
                restartApp()
            }
            .setCancelable(false)
            .show()
    }

    private fun showNativeCrashDialog() {
        val info = CrashReporter.deviceInfo(this)
        val text = "The app died during startup last time, but no Java crash was recorded, so this looks like a native crash in the engine.\n\n" + info
        val scroll = ScrollView(this)
        val textView = TextView(this)
        textView.text = text
        textView.setTextIsSelectable(true)
        val pad = (16 * resources.displayMetrics.density).toInt()
        textView.setPadding(pad, pad, pad, pad)
        scroll.addView(textView)
        AlertDialog.Builder(this)
            .setTitle("TwinNest died on startup")
            .setView(scroll)
            .setPositiveButton("Share") { _, _ ->
                CrashReporter.shareReport(this, text)
            }
            .setNegativeButton("Clear & retry") { _, _ ->
                CrashReporter.clearMarker(this)
                restartApp()
            }
            .setCancelable(false)
            .show()
    }

    override fun onStart() {
        super.onStart()
        if (this::spacesAdapter.isInitialized) {
            refreshSpaces()
        }
    }

    override fun onDestroy() {
        try {
            BlackBoxCore.get().removeServiceAvailableCallback(serviceAvailableCallback)
        } catch (e: Exception) {
            Log.e(TAG, "Error removing service available callback: ${e.message}")
        }
        refreshJob?.cancel()
        if (chromeReady) {
            TwinNestMotion.reset(viewBinding.spacesRecycler)
            TwinNestMotion.reset(viewBinding.spacesPanel)
            TwinNestMotion.reset(viewBinding.settingsPanel)
        }
        super.onDestroy()
    }

    private fun initSpaces() {
        try {
            spacesAdapter = SpacesAdapter(this, this)
            viewBinding.spacesRecycler.layoutManager = LinearLayoutManager(this)
            viewBinding.spacesRecycler.adapter = spacesAdapter
            spacesAdapter.restorePendingSpaces(restoredPendingIds)
            viewBinding.spacesLoadError.setOnClickListener { refreshSpaces() }
            try {
                BlackBoxCore.get().addServiceAvailableCallback(serviceAvailableCallback)
            } catch (e: Exception) {
                Log.e(TAG, "Error registering service available callback: ${e.message}")
            }
            refreshSpaces()
        } catch (e: Exception) {
            Log.e(TAG, "Error in initSpaces: ${e.message}")
        }
    }

    private fun refreshSpaces() {
        if (!this::spacesAdapter.isInitialized || isDestroyed) return
        if (refreshJob?.isActive == true) {
            refreshQueued = true
            return
        }
        spacesLoadFailed = false
        updateSpaceLoading()
        refreshJob = lifecycleScope.launch {
            do {
                refreshQueued = false
                try {
                    val userIds = withContext(Dispatchers.IO) {
                        BlackBoxCore.get().users.map { it.id }
                    }
                    val changed = !spacesLoaded || userIds != lastRefreshedUserIds
                    lastRefreshedUserIds = userIds
                    spacesLoaded = true
                    spacesLoadFailed = false
                    spacesAdapter.submitSpaces(userIds)
                    if (activeTab == 1) renderSpaceOverview(userIds)
                    if (changed) userIds.forEach { spacesAdapter.loadSpace(it) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    spacesLoadFailed = !spacesLoaded
                    Log.e(TAG, "Error in refreshSpaces: ${e.message}")
                }
                updateSpaceLoading()
                updateNoResults()
            } while (refreshQueued)
        }
    }

    private fun updateSpaceLoading() {
        val showStatus = activeTab != 2 && !spacesLoaded
        viewBinding.spacesInitialLoading.visibility =
            if (showStatus && !spacesLoadFailed) View.VISIBLE else View.GONE
        viewBinding.spacesLoadError.visibility =
            if (showStatus && spacesLoadFailed) View.VISIBLE else View.GONE
    }

    /** Kept for compatibility with the old fragment flow; now a full refresh. */
    fun scanUser() {
        refreshSpaces()
    }

    private fun spaceLabel(userId: Int, index: Int): String {
        val remark = AppManager.mRemarkSharedPreferences.getString("Remark$userId", null)
        return if (remark.isNullOrEmpty() || remark == "User $userId") {
            getString(R.string.space_default_name, index + 1)
        } else {
            remark
        }
    }

    private fun initFab() {
        viewBinding.fab.setOnClickListener {
            try {
                onAddApp(spacesAdapter.nextNewUserId())
            } catch (e: Exception) {
                Log.e(TAG, "New Space picker unavailable", e)
            }
        }
    }

    private fun initChrome() {
        viewBinding.root.isFocusableInTouchMode = true
        viewBinding.navHome.setOnClickListener { selectTab(0) }
        viewBinding.navSpaces.setOnClickListener { selectTab(1) }
        viewBinding.navSettings.setOnClickListener { selectTab(2) }
        viewBinding.homeSearch.setOnClickListener {
            if (viewBinding.searchField.visibility == View.VISIBLE) closeSearch()
            else {
                viewBinding.searchField.visibility = View.VISIBLE
                viewBinding.searchField.requestFocus()
                val keyboard = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                viewBinding.searchField.post { keyboard.showSoftInput(viewBinding.searchField, InputMethodManager.SHOW_IMPLICIT) }
                syncBack()
            }
        }
        viewBinding.homeMenu.setOnClickListener { anchor ->
            PopupMenu(this, anchor).apply {
                inflate(R.menu.menu_main)
                setOnMenuItemClickListener { onOptionsItemSelected(it) }
                show()
            }
        }
        viewBinding.searchField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                spacesAdapter.setQuery(s?.toString().orEmpty())
                updateNoResults()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        spacesAdapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() = updateNoResults()
            override fun onItemRangeChanged(positionStart: Int, itemCount: Int) = updateNoResults()
        })
        tabBackCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                if (activeTab != 0) selectTab(0) else closeSearch()
            }
        }
        onBackPressedDispatcher.addCallback(this, tabBackCallback)
        selectTab(activeTab)
    }

    private fun syncBack() {
        if (this::tabBackCallback.isInitialized) {
            tabBackCallback.isEnabled = activeTab != 0 || viewBinding.searchField.visibility == View.VISIBLE
        }
    }

    private fun closeSearch() {
        if (viewBinding.searchField.visibility == View.VISIBLE) {
            val keyboard = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            keyboard.hideSoftInputFromWindow(viewBinding.searchField.windowToken, 0)
            viewBinding.searchField.setText("")
            viewBinding.searchField.clearFocus()
            viewBinding.searchField.visibility = View.GONE
            viewBinding.root.requestFocus()
        }
        updateNoResults()
        syncBack()
    }

    private fun updateNoResults() {
        if (!this::spacesAdapter.isInitialized) return
        viewBinding.noResults.visibility =
            if (spacesLoaded && activeTab == 0 && viewBinding.searchField.text.isNotBlank() && spacesAdapter.itemCount == 0)
                View.VISIBLE else View.GONE
    }

    private fun selectTab(index: Int) {
        val previous = activeTab
        val animate = chromeReady && previous != index && TwinNestMotion.enabled()
        if (index != 0) closeSearch()
        activeTab = index
        val panels = arrayOf(viewBinding.spacesRecycler, viewBinding.spacesPanel, viewBinding.settingsPanel)
        panels.forEach { TwinNestMotion.reset(it) }
        viewBinding.spacesRecycler.visibility = if (index == 0) View.VISIBLE else View.GONE
        viewBinding.spacesPanel.visibility = if (index == 1) View.VISIBLE else View.GONE
        viewBinding.settingsPanel.visibility = if (index == 2) View.VISIBLE else View.GONE
        viewBinding.homeSearch.visibility = if (index == 0) View.VISIBLE else View.GONE
        viewBinding.homeMenu.visibility = if (index == 2) View.GONE else View.VISIBLE
        viewBinding.fab.visibility = if (index == 2) View.GONE else View.VISIBLE
        viewBinding.headerTitle.setText(when (index) { 1 -> R.string.tn_spaces; 2 -> R.string.tn_settings; else -> R.string.tn_app_name })
        // Home and Settings use a text-only header; Spaces retains its original logo.
        viewBinding.headerLogo.visibility = if (index == 1) View.VISIBLE else View.GONE
        val tabs = arrayOf(viewBinding.navHome, viewBinding.navSpaces, viewBinding.navSettings)
        val labels = arrayOf(viewBinding.navHomeLabel, viewBinding.navSpacesLabel, viewBinding.navSettingsLabel)
        val icons = arrayOf(viewBinding.navHomeIcon, viewBinding.navSpacesIcon, viewBinding.navSettingsIcon)
        tabs.forEachIndexed { i, tab ->
            val selected = i == index
            tab.isSelected = selected
            labels[i].animate().cancel()
            labels[i].alpha = 1f
            labels[i].visibility = if (selected) View.VISIBLE else View.GONE
            if (selected && animate) {
                labels[i].alpha = 0f
                labels[i].animate().alpha(1f).setDuration(180L).start()
            }
            icons[i].setColorFilter(ContextCompat.getColor(this, if (selected) R.color.accent else R.color.ts_text_secondary))
        }
        viewBinding.navBar.select(index, animate)
        if (index == 1) renderSpaceOverview(lastRefreshedUserIds)
        if (!supportFragmentManager.isStateSaved) {
            val existing = supportFragmentManager.findFragmentByTag(settingsTag)
            if (index == 2) {
                val transaction = supportFragmentManager.beginTransaction()
                if (existing == null) {
                    transaction.add(R.id.settingsPanel, SettingFragment(), settingsTag)
                } else {
                    transaction.show(existing).setMaxLifecycle(existing, Lifecycle.State.RESUMED)
                }
                transaction.commitNow()
            } else if (existing != null && !existing.isHidden) {
                supportFragmentManager.beginTransaction().hide(existing)
                    .setMaxLifecycle(existing, Lifecycle.State.STARTED).commitNow()
            }
        }
        if (animate) TwinNestMotion.enter(panels[index], if (index > previous) 1 else -1)
        chromeReady = true
        updateSpaceLoading()
        updateNoResults()
        syncBack()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun renderSpaceOverview(ids: List<Int>) {
        viewBinding.spacesList.removeAllViews()
        if (!spacesLoaded) return
        if (ids.isEmpty()) {
            val empty = TextView(this).apply {
                setText(R.string.tn_no_spaces)
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.ts_text_secondary))
                textSize = 14f
                setPadding(dp(12), dp(14), dp(12), dp(14))
            }
            viewBinding.spacesList.addView(empty)
            return
        }
        ids.forEachIndexed { index, id ->
            val label = spaceLabel(id, index)
            val row = TextView(this).apply {
                text = label
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.ts_text_primary))
                textSize = 17f
                gravity = android.view.Gravity.CENTER_VERTICAL
                minHeight = dp(60)
                setPadding(dp(16), dp(10), dp(16), dp(10))
                setBackgroundResource(R.drawable.tn_card)
                isFocusable = true
                isClickable = true
                contentDescription = getString(R.string.tn_open_space, label)
                setOnClickListener {
                    selectTab(0)
                    val position = spacesAdapter.positionForUser(id)
                    if (position >= 0) viewBinding.spacesRecycler.scrollToPosition(position)
                }
            }
            val params = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
            viewBinding.spacesList.addView(row, params)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("tn_active_tab", activeTab)
        if (this::spacesAdapter.isInitialized) {
            outState.putIntArray("tn_pending_space_ids", spacesAdapter.pendingSpaceIds())
        }
        super.onSaveInstanceState(outState)
    }

    // SpacesAdapter.Callbacks

    override fun onAddApp(userId: Int) {
        try {
            val intent = Intent(this, ListActivity::class.java)
            intent.putExtra("userID", userId)
            apkPathResult.launch(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error launching ListActivity: ${e.message}")
        }
    }

    override fun onSpacesChanged() {
        refreshSpaces()
    }

    private val apkPathResult =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                try {
                    if (it.resultCode == RESULT_OK) {
                        it.data?.let { data ->
                            val userId = data.getIntExtra("userID", 0)
                            val source = data.getStringExtra("source")
                            if (source != null) {
                                spacesAdapter.installIntoSpace(userId, source)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error handling APK path result: ${e.message}")
                }
            }

    private fun checkStoragePermission() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {

                if (!android.os.Environment.isExternalStorageManager()) {
                    Log.w(TAG, "MANAGE_EXTERNAL_STORAGE permission not granted")
                    showStoragePermissionDialog()
                }
            } else {

                if (androidx.core.content.ContextCompat.checkSelfPermission(
                                this,
                                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                        ) != android.content.pm.PackageManager.PERMISSION_GRANTED ||
                                androidx.core.content.ContextCompat.checkSelfPermission(
                                        this,
                                        android.Manifest.permission.READ_EXTERNAL_STORAGE
                                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    Log.w(
                            TAG,
                            "Storage permissions not granted on Android ${android.os.Build.VERSION.SDK_INT}"
                    )
                    requestLegacyStoragePermission()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking storage permission: ${e.message}")
        }
    }

    private fun requestLegacyStoragePermission() {
        try {
            androidx.core.app.ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                            android.Manifest.permission.READ_EXTERNAL_STORAGE,
                            android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                    ),
                    STORAGE_PERMISSION_REQUEST_CODE
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error requesting storage permission: ${e.message}")
        }
    }

    override fun onRequestPermissionsResult(
            requestCode: Int,
            permissions: Array<out String>,
            grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == STORAGE_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() &&
                            grantResults.all {
                                it == android.content.pm.PackageManager.PERMISSION_GRANTED
                            }
            ) {
                Log.d(TAG, "Storage permissions granted")
            } else {
                Log.w(TAG, "Storage permissions denied")
            }
        }
    }

    private fun showStoragePermissionDialog() {
        try {
            MaterialDialog(this).show {
                title(text = "Storage Permission Required")
                message(
                        text =
                                "This app needs 'All Files Access' permission to properly run sandboxed apps. Without this permission, some apps may not work correctly.\n\nPlease grant permission in the next screen."
                )
                positiveButton(text = "Grant Permission") { openAllFilesAccessSettings() }
                negativeButton(text = "Later") { Log.w(TAG, "User postponed storage permission") }
                cancelable(false)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing storage permission dialog: ${e.message}")
        }
    }

    private fun openAllFilesAccessSettings() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                val intent =
                        Intent(
                                android.provider.Settings
                                        .ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION
                        )
                intent.data = Uri.parse("package:$packageName")
                storagePermissionResult.launch(intent)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error opening storage settings: ${e.message}")

            try {
                val intent =
                        Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                storagePermissionResult.launch(intent)
            } catch (e2: Exception) {
                Log.e(TAG, "Error opening fallback storage settings: ${e2.message}")
            }
        }
    }

    private val storagePermissionResult =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                try {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                        if (android.os.Environment.isExternalStorageManager()) {
                            Log.d(TAG, "Storage permission granted!")
                        } else {
                            Log.w(TAG, "Storage permission still not granted")
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error handling storage permission result: ${e.message}")
                }
            }


    private fun checkVpnPermission() {
        try {
            val vpnIntent = VpnService.prepare(this)
            if (vpnIntent != null) {

                Log.d(TAG, "VPN permission not granted, requesting...")
                vpnPermissionResult.launch(vpnIntent)
            } else {

                Log.d(TAG, "VPN permission already granted")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking VPN permission: ${e.message}")
        }
    }

    private val vpnPermissionResult =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                try {
                    if (result.resultCode == RESULT_OK) {
                        Log.d(TAG, "VPN permission granted!")

                        // First grant: start the USA VPN now if the user left it on.
                        TwinSpaceVpn.maybeAutoStart(this@MainActivity)
                    } else {
                        Log.w(TAG, "VPN permission denied by user")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error handling VPN permission result: ${e.message}")
                }
            }

    private fun showErrorDialog(message: String) {
        try {
            MaterialDialog(this).show {
                title(text = "Error")
                message(text = message)
                positiveButton(text = "OK") { finish() }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing error dialog: ${e.message}")
            finish()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        try {
            menuInflater.inflate(R.menu.menu_main, menu)
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error creating options menu: ${e.message}")
            return false
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        try {
            when (item.itemId) {
                R.id.main_setting -> {
                    selectTab(2)
                }
                R.id.fake_location -> {
                    // TwinSpace, 2026-11-27: edit the FIRST space, not a
                    // hardcoded space 0. Space 0 may not exist any more
                    // (deleted), and then this screen edited nothing.
                    val intent = Intent(this, FakeManagerActivity::class.java)
                    intent.putExtra("userID", lastRefreshedUserIds.firstOrNull() ?: 0)
                    startActivity(intent)
                }
            }

            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error handling menu item selection: ${e.message}")
            return false
        }
    }
}
