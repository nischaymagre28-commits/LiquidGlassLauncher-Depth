package com.liquidglass.launcher

import android.app.Activity
import android.app.ActivityOptions
import android.app.Dialog
import android.app.role.RoleManager
import android.content.*
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import com.liquidglass.launcher.depth.DepthSensorController
import com.liquidglass.launcher.depth.DepthWallpaperManager
import com.liquidglass.launcher.model.AppEntry
import com.liquidglass.launcher.model.AppRepository
import com.liquidglass.launcher.settings.LauncherPrefs
import com.liquidglass.launcher.settings.SettingsActivity
import com.liquidglass.launcher.ui.LiquidGlassDrawable
import com.liquidglass.launcher.ui.LiquidGlassHomeView
import java.util.concurrent.Executors

/**
 * Main Launcher Activity (No App Drawer — ALL system & downloaded apps appear on the Home Screen!).
 * Compatible with Android 7–16 including Google Pixel 10a & Realme C83.
 */
class MainActivity : Activity(), LiquidGlassHomeView.Callbacks {

    private lateinit var prefs: LauncherPrefs
    private lateinit var appRepo: AppRepository
    private lateinit var homeView: LiquidGlassHomeView
    private lateinit var sensorController: DepthSensorController
    private val appLoaderExecutor = Executors.newSingleThreadExecutor()

    private var allApps: List<AppEntry> = emptyList()
    private var dockApps: List<AppEntry> = emptyList()
    private var packageReceiver: BroadcastReceiver? = null
    private var activeDialog: Dialog? = null
    private val density by lazy { resources.displayMetrics.density }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as LiquidGlassApp
        prefs = app.prefs
        appRepo = AppRepository(this, prefs)

        setupEdgeToEdge()

        homeView = LiquidGlassHomeView(this, prefs, app.iconEngine, this)
        setContentView(homeView)

        homeView.setOnApplyWindowInsetsListener { _, insets ->
            val top = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top
            } else {
                @Suppress("DEPRECATION") insets.systemWindowInsetTop
            }
            val bot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(WindowInsets.Type.navigationBars()).bottom
            } else {
                @Suppress("DEPRECATION") insets.systemWindowInsetBottom
            }
            homeView.setSystemInsets(top, bot)
            insets
        }

        sensorController = DepthSensorController(this) { tx, ty ->
            homeView.setTilt(tx, ty)
        }

        registerPackageChanges()
        reloadApps()
    }

    private fun setupEdgeToEdge() {
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.insetsController?.setSystemBarsAppearance(
                0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                )
        }
    }

    private fun registerPackageChanges() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                reloadApps()
            }
        }
        packageReceiver = receiver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
    }

    private fun reloadApps() {
        appLoaderExecutor.execute {
            val loaded = appRepo.loadAllApps()
            val dock = appRepo.pickDefaultDockApps(loaded)
            runOnUiThread {
                allApps = loaded
                dockApps = dock
                homeView.setApps(loaded, dock)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        sensorController.start()
        homeView.setActive(true)
        homeView.checkRefreshFromPrefs()
        reloadApps()
    }

    override fun onPause() {
        sensorController.stop()
        homeView.setActive(false)
        super.onPause()
    }

    override fun onDestroy() {
        activeDialog?.dismiss()
        packageReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Throwable) {}
        }
        appLoaderExecutor.shutdownNow()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (activeDialog?.isShowing == true) {
            activeDialog?.dismiss()
            return
        }
        // Pressing Back on Home Launcher returns to Page 1 smoothly!
        homeView.goToFirstPage()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent?.hasCategory(Intent.CATEGORY_HOME) == true) {
            activeDialog?.dismiss()
            homeView.goToFirstPage()
        }
    }

    // --- LiquidGlassHomeView.Callbacks ---

    override fun onAppClick(entry: AppEntry, launchX: Float, launchY: Float) {
        if (entry.isLauncherAction) {
            when (entry.actionType) {
                "settings" -> onOpenSettings()
                "wallpaper" -> onOpenWallpaper()
            }
            return
        }
        val comp = entry.componentName ?: return
        try {
            val launch = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = comp
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            val opts = ActivityOptions.makeScaleUpAnimation(
                homeView, launchX.toInt(), launchY.toInt(), 1, 1
            )
            startActivity(launch, opts.toBundle())
        } catch (_: Throwable) {
            try {
                packageManager.getLaunchIntentForPackage(entry.packageName)?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(it)
                }
            } catch (_: Throwable) {
                Toast.makeText(this, "Cannot open ${entry.label}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onAppLongPress(entry: AppEntry, screenX: Float, screenY: Float) {
        showGlassPopup(
            title = entry.label,
            subtitle = if (entry.isLauncherAction) "Launcher shortcut" else if (entry.isSystemApp) "System app" else "Installed app",
            actions = buildList {
                add("Open" to { onAppClick(entry, screenX, screenY) })
                if (!entry.isLauncherAction) {
                    val inDock = dockApps.any { it.key == entry.key }
                    add((if (inDock) "Remove from Glass Dock" else "Pin to Glass Dock") to {
                        toggleDockPin(entry, inDock)
                    })
                    add("Move to First Screen" to {
                        moveAppFirst(entry)
                    })
                    add("Hide from Home" to {
                        val hidden = prefs.hiddenApps.toMutableSet()
                        hidden.add(entry.key)
                        prefs.hiddenApps = hidden
                        reloadApps()
                    })
                    add("App Info" to {
                        try {
                            val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${entry.packageName}"))
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(i)
                        } catch (_: Throwable) {}
                    })
                    if (!entry.isSystemApp) {
                        add("Uninstall" to {
                            try {
                                val i = Intent(Intent.ACTION_DELETE, Uri.parse("package:${entry.packageName}"))
                                startActivity(i)
                            } catch (_: Throwable) {}
                        })
                    }
                }
                add("Launcher Settings" to { onOpenSettings() })
            }
        )
    }

    override fun onEmptyLongPress(screenX: Float, screenY: Float) {
        showGlassPopup(
            title = "Liquid Glass",
            subtitle = "Home screen customization",
            actions = listOf(
                "Launcher Settings" to { onOpenSettings() },
                "Wallpaper & Depth Clock" to { onOpenWallpaper() },
                "Rebuild All Glass Icons" to {
                    homeView.triggerRefreshIcons()
                    Toast.makeText(this, "Refreshing liquid glass icons…", Toast.LENGTH_SHORT).show()
                },
                "Search All Apps" to { onOpenSearch() },
                "Set as Default Launcher" to { requestDefaultLauncher() }
            )
        )
    }

    override fun onOpenSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    override fun onOpenWallpaper() {
        startActivity(Intent(this, SettingsActivity::class.java).putExtra("scroll_section", "wallpaper"))
    }

    override fun onOpenSearch() {
        showGlassSearchDialog()
    }

    override fun onHapticTick(strong: Boolean) {
        if (!prefs.hapticsEnabled) return
        try {
            val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION") getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v?.vibrate(VibrationEffect.createOneShot(if (strong) 22L else 9L, if (strong) 120 else 60))
            } else {
                @Suppress("DEPRECATION") v?.vibrate(if (strong) 20L else 8L)
            }
        } catch (_: Throwable) {}
    }

    private fun toggleDockPin(entry: AppEntry, currentlyInDock: Boolean) {
        val list = dockApps.map { it.key }.toMutableList()
        if (currentlyInDock) {
            list.remove(entry.key)
        } else {
            if (list.size >= 4) list.removeAt(list.lastIndex)
            list.add(entry.key)
        }
        prefs.dockKeys = list
        prefs.bumpSettingsVersion()
        reloadApps()
    }

    private fun moveAppFirst(entry: AppEntry) {
        val order = allApps.map { it.key }.toMutableList()
        order.remove(entry.key)
        order.add(0, entry.key)
        prefs.customOrderKeys = order
        prefs.bumpSettingsVersion()
        reloadApps()
    }

    private fun requestDefaultLauncher() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = getSystemService(Context.ROLE_SERVICE) as? RoleManager
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 901)
                    return
                }
            }
        } catch (_: Throwable) {}
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (_: Throwable) {
            Toast.makeText(this, "Open Settings → Apps → Default apps → Home app", Toast.LENGTH_LONG).show()
        }
    }

    private fun showGlassPopup(title: String, subtitle: String, actions: List<Pair<String, () -> Unit>>) {
        activeDialog?.dismiss()
        val dialog = Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setDimAmount(0.32f)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = LiquidGlassDrawable(26 * density, 58, 165, Color.WHITE, 0x265CE7FF)
            setPadding((20 * density).toInt(), (18 * density).toInt(), (20 * density).toInt(), (14 * density).toInt())
        }
        root.addView(TextView(this).apply {
            text = title
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = subtitle
            setTextColor(Color.argb(190, 200, 232, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, (2 * density).toInt(), 0, (12 * density).toInt())
        })

        for ((lbl, fn) in actions) {
            val btn = TextView(this).apply {
                text = lbl
                setTextColor(if (lbl == "Uninstall") 0xFFFF8E9E.toInt() else Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                background = LiquidGlassDrawable(15 * density, 30, 88)
                setPadding((14 * density).toInt(), (11 * density).toInt(), (14 * density).toInt(), (11 * density).toInt())
                setOnClickListener {
                    dialog.dismiss()
                    fn()
                }
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = (7 * density).toInt()
            root.addView(btn, lp)
        }

        val wrap = FrameLayout(this).apply {
            setPadding((28 * density).toInt(), 0, (28 * density).toInt(), 0)
            addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        dialog.setContentView(wrap)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        activeDialog = dialog
        dialog.show()
    }

    /** Sleek translucent liquid glass quick search overlay (fast lookup without an app drawer). */
    private fun showGlassSearchDialog() {
        activeDialog?.dismiss()
        val dialog = Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setDimAmount(0.42f)
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
        val iconEngine = (application as LiquidGlassApp).iconEngine

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = LiquidGlassDrawable(28 * density, 52, 165, Color.WHITE, 0x285CE7FF)
            setPadding((16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt())
        }

        val input = EditText(this).apply {
            hint = "Search any app…"
            setHintTextColor(Color.argb(165, 220, 238, 255))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            background = LiquidGlassDrawable(18 * density, 38, 120)
            setPadding((16 * density).toInt(), (12 * density).toInt(), (16 * density).toInt(), (12 * density).toInt())
            isSingleLine = true
        }
        card.addView(input)

        val grid = GridView(this).apply {
            numColumns = 4
            verticalSpacing = (12 * density).toInt()
            horizontalSpacing = (6 * density).toInt()
            setPadding(0, (14 * density).toInt(), 0, 0)
            overScrollMode = View.OVER_SCROLL_NEVER
        }

        var filtered = allApps.toList()
        val adapter = object : BaseAdapter() {
            override fun getCount(): Int = filtered.size
            override fun getItem(pos: Int): AppEntry = filtered[pos]
            override fun getItemId(pos: Int): Long = pos.toLong()
            override fun getView(pos: Int, convertView: View?, parent: ViewGroup?): View {
                val entry = filtered[pos]
                val cell = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(0, (4 * density).toInt(), 0, (4 * density).toInt())
                }
                val iv = ImageView(this@MainActivity).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    val sz = (52 * density).toInt()
                    layoutParams = LinearLayout.LayoutParams(sz, sz)
                }
                iconEngine.getCached(entry)?.let { iv.setImageBitmap(it) } ?: run {
                    iconEngine.loadIconAsync(entry) { bmp ->
                        iv.post { iv.setImageBitmap(bmp) }
                    }
                }
                val tv = TextView(this@MainActivity).apply {
                    text = entry.label
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    setPadding(0, (4 * density).toInt(), 0, 0)
                }
                cell.addView(iv)
                cell.addView(tv)
                return cell
            }
        }
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, pos, _ ->
            val entry = filtered[pos]
            dialog.dismiss()
            onAppClick(entry, resources.displayMetrics.widthPixels * 0.5f, resources.displayMetrics.heightPixels * 0.5f)
        }
        card.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (resources.displayMetrics.heightPixels * 0.48f).toInt()))

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                val q = s?.toString()?.trim()?.lowercase() ?: ""
                filtered = if (q.isEmpty()) allApps else allApps.filter {
                    it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                }
                adapter.notifyDataSetChanged()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        val wrap = FrameLayout(this).apply {
            setPadding((18 * density).toInt(), (48 * density).toInt(), (18 * density).toInt(), (24 * density).toInt())
            addView(card)
        }
        dialog.setContentView(wrap)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.window?.setGravity(Gravity.TOP)
        activeDialog = dialog
        dialog.show()
        input.requestFocus()
        input.postDelayed({
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }, 120)
    }
}
