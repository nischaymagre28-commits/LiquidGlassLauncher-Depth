package com.liquidglass.launcher.settings

import android.app.Activity
import android.app.WallpaperManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.*
import android.widget.*
import com.liquidglass.launcher.LiquidGlassApp
import com.liquidglass.launcher.depth.DepthWallpaperManager
import com.liquidglass.launcher.ui.LiquidGlassDrawable

/**
 * Full-screen Translucent Liquid Glass Customization Studio.
 * Covers Depth Wallpaper, Depth Clock, Borderless Glass Icons, Icon Animations,
 * Water-Drop Transition Effects, Home Grid (No App Drawer), and Device Compatibility!
 */
class SettingsActivity : Activity() {

    private lateinit var prefs: LauncherPrefs
    private val density by lazy { resources.displayMetrics.density }
    private val PICK_IMAGE_REQ = 404
    private lateinit var scrollView: ScrollView
    private var wallpaperSectionView: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = (application as LiquidGlassApp).prefs

        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        }

        buildUi()
    }

    private fun buildUi() {
        val assets = DepthWallpaperManager.load(this, prefs)
        val root = FrameLayout(this)

        // Blurred live liquid glass backdrop!
        val bg = ImageView(this).apply {
            setImageBitmap(assets.frostedBlur)
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0.92f
        }
        root.addView(bg, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // Subtle atmospheric glass veil
        root.addView(View(this).apply {
            setBackgroundColor(Color.argb(115, 6, 14, 30))
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        scrollView = ScrollView(this).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * density).toInt()
            setPadding(p, (48 * density).toInt(), p, (48 * density).toInt())
        }

        // Top Header Glass Pill
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = LiquidGlassDrawable(24 * density, 48, 150, Color.WHITE, 0x265CE7FF)
            setPadding((18 * density).toInt(), (14 * density).toInt(), (14 * density).toInt(), (14 * density).toInt())
        }
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titles.addView(text("Liquid Glass", 22f, Color.WHITE, true))
        titles.addView(text("No App Drawer • Borderless Glass • Depth Engine", 11.5f, 0xCCF2FAFF.toInt(), false))
        header.addView(titles)

        val doneBtn = TextView(this).apply {
            text = "Done"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = LiquidGlassDrawable(16 * density, 74, 190, 0xFF7CE8FF.toInt())
            setPadding((16 * density).toInt(), (9 * density).toInt(), (16 * density).toInt(), (9 * density).toInt())
            setOnClickListener { finish() }
        }
        header.addView(doneBtn)
        content.addView(header, marginLp(0, 0, 0, 14))

        // --- SECTION 1: Quick Actions & Default Launcher ---
        val secQuick = glassCard("Default Launcher & Compatibility")
        secQuick.addView(text("Optimized for Google Pixel 10a, Realme C83 & all Android phones (Android 7–16).", 12f, 0xC8DCEEFF.toInt(), false), marginLp(0, 2, 0, 10))
        secQuick.addView(actionButton("Set as Default Home Launcher") { requestDefaultLauncher() })
        content.addView(secQuick, marginLp(0, 0, 0, 12))

        // --- SECTION 2: Depth Wallpaper ---
        val secWall = glassCard("Depth Wallpaper & Parallax")
        wallpaperSectionView = secWall

        val hScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val thumbs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (preset in DepthWallpaperManager.PRESETS) {
            val isSel = prefs.wallpaperIndex == preset.index
            val wrap = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                val p = (6 * density).toInt()
                setPadding(p, p, p, p)
                background = LiquidGlassDrawable(
                    18 * density,
                    if (isSel) 82 else 28,
                    if (isSel) 230 else 80,
                    if (isSel) preset.accentColor else Color.WHITE
                )
                setOnClickListener {
                    prefs.wallpaperIndex = preset.index
                    prefs.bumpSettingsVersion()
                    DepthWallpaperManager.invalidate()
                    recreate()
                }
            }
            val iv = ImageView(this).apply {
                setImageResource(preset.bgRes)
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = LinearLayout.LayoutParams((78 * density).toInt(), (126 * density).toInt())
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, 12 * density)
                    }
                }
            }
            wrap.addView(iv)
            wrap.addView(text(preset.title, 10.5f, Color.WHITE, isSel), wrapLp(0, 5, 0, 0))
            thumbs.addView(wrap, wrapLp(0, 0, 10, 0))
        }
        hScroll.addView(thumbs)
        secWall.addView(hScroll, marginLp(0, 6, 0, 10))

        val wallBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        wallBtns.addView(actionButton("Pick Custom Photo") { pickCustomPhoto() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = (6 * density).toInt() })
        wallBtns.addView(actionButton("Apply to System") { applyToSystemWallpaper() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = (6 * density).toInt() })
        secWall.addView(wallBtns, marginLp(0, 0, 0, 8))

        secWall.addView(toggleRow("Depth Parallax Effect", prefs.depthEnabled) {
            prefs.depthEnabled = it; prefs.bumpSettingsVersion()
        })
        secWall.addView(sliderRow("Depth Parallax Strength", prefs.depthStrengthPct, 0, 180, "%") {
            prefs.depthStrengthPct = it; prefs.bumpSettingsVersion()
        })
        content.addView(secWall, marginLp(0, 0, 0, 12))

        // --- SECTION 3: Depth Clock ---
        val secClock = glassCard("Depth Clock")
        secClock.addView(toggleRow("Show Giant Depth Clock", prefs.showDepthClock) {
            prefs.showDepthClock = it; prefs.bumpSettingsVersion()
        })
        secClock.addView(toggleRow("Clock on Page 1 Only", prefs.clockOnPageOneOnly) {
            prefs.clockOnPageOneOnly = it; prefs.bumpSettingsVersion()
        })
        secClock.addView(chipRow("Clock Glass Style", listOf("Liquid Glass", "Crystal Rim", "Pearl", "Prism"), prefs.clockStyleMode) {
            prefs.clockStyleMode = it; prefs.bumpSettingsVersion(); recreate()
        })
        secClock.addView(sliderRow("Clock Size", prefs.clockSizePct, 65, 145, "%") {
            prefs.clockSizePct = it; prefs.bumpSettingsVersion()
        })
        secClock.addView(sliderRow("Clock Vertical Offset", prefs.clockOffsetYPct, -40, 60, "%") {
            prefs.clockOffsetYPct = it; prefs.bumpSettingsVersion()
        })
        secClock.addView(toggleRow("24-Hour Format", prefs.use24Hour) {
            prefs.use24Hour = it; prefs.bumpSettingsVersion()
        })
        secClock.addView(toggleRow("Show Date Line", prefs.showDateLine) {
            prefs.showDateLine = it; prefs.bumpSettingsVersion()
        })
        content.addView(secClock, marginLp(0, 0, 0, 12))

        // --- SECTION 4: Borderless Liquid Glass Icons ---
        val secIcons = glassCard("Liquid Glass Icons (No Background)")
        secIcons.addView(chipRow("Glass Icon Style", listOf("Color Glass", "Frosted", "Iridescent"), prefs.iconStyleMode) {
            prefs.iconStyleMode = it; prefs.bumpIconCacheVersion(); recreate()
        })
        secIcons.addView(toggleRow("Use Curated Acrylic Icons", prefs.useCuratedIcons) {
            prefs.useCuratedIcons = it; prefs.bumpIconCacheVersion()
        })
        secIcons.addView(sliderRow("Glass Opacity", prefs.glassOpacityPct, 35, 100, "%") {
            prefs.glassOpacityPct = it; prefs.bumpIconCacheVersion()
        })
        secIcons.addView(sliderRow("Color Vibrancy", prefs.glassVibrancyPct, 60, 175, "%") {
            prefs.glassVibrancyPct = it; prefs.bumpIconCacheVersion()
        })
        secIcons.addView(sliderRow("Specular Rim Strength", prefs.glassRimPct, 0, 150, "%") {
            prefs.glassRimPct = it; prefs.bumpIconCacheVersion()
        })
        secIcons.addView(actionButton("Rebuild All App Icons") {
            (application as LiquidGlassApp).iconEngine.clearMemoryAndDisk()
            prefs.bumpIconCacheVersion()
            Toast.makeText(this, "All system & installed app icons rebuilding…", Toast.LENGTH_SHORT).show()
        }, marginLp(0, 6, 0, 0))
        content.addView(secIcons, marginLp(0, 0, 0, 12))

        // --- SECTION 5: Live Icon Animations ---
        val secAnim = glassCard("Icon Animations")
        secAnim.addView(chipRow("Animation Mode", listOf("Off", "Subtle", "Liquid Alive", "Wave Dance"), prefs.iconAnimMode) {
            prefs.iconAnimMode = it; prefs.bumpSettingsVersion(); recreate()
        })
        secAnim.addView(toggleRow("Moving Glass Shimmer Glint", prefs.iconShimmer) {
            prefs.iconShimmer = it; prefs.bumpSettingsVersion()
        })
        secAnim.addView(sliderRow("Animation Speed", prefs.iconAnimSpeedPct, 40, 180, "%") {
            prefs.iconAnimSpeedPct = it; prefs.bumpSettingsVersion()
        })
        content.addView(secAnim, marginLp(0, 0, 0, 12))

        // --- SECTION 6: Water-Drop Transitions & Scroll Effects ---
        val secWater = glassCard("Water-Drop Scroll & Transitions")
        secWater.addView(chipRow("Scroll Effect", listOf("Water Drop", "Bubble", "Hydro Wave", "Lens"), prefs.scrollEffectMode) {
            prefs.scrollEffectMode = it; prefs.bumpSettingsVersion(); recreate()
        })
        secWater.addView(sliderRow("Water-Drop Intensity", prefs.waterDropIntensityPct, 0, 160, "%") {
            prefs.waterDropIntensityPct = it; prefs.bumpSettingsVersion()
        })
        secWater.addView(toggleRow("Touch Ripples & Droplets", prefs.touchRipples) {
            prefs.touchRipples = it; prefs.bumpSettingsVersion()
        })
        secWater.addView(toggleRow("GPU AGSL Shader (Android 13+)", prefs.highQualityShader) {
            prefs.highQualityShader = it; prefs.bumpSettingsVersion()
        })
        secWater.addView(toggleRow("Liquid Haptic Feedback", prefs.hapticsEnabled) {
            prefs.hapticsEnabled = it; prefs.bumpSettingsVersion()
        })
        content.addView(secWater, marginLp(0, 0, 0, 12))

        // --- SECTION 7: Home Screen Grid & Glass Dock ---
        val secGrid = glassCard("Home Grid & Glass Dock")
        secGrid.addView(chipRow("Columns", listOf("3", "4", "5"), prefs.gridColumns - 3) {
            prefs.gridColumns = it + 3; prefs.bumpSettingsVersion(); recreate()
        })
        secGrid.addView(chipRow("Rows", listOf("4", "5", "6", "7"), prefs.gridRows - 4) {
            prefs.gridRows = it + 4; prefs.bumpSettingsVersion(); recreate()
        })
        secGrid.addView(sliderRow("Icon Size", prefs.iconSizePct, 72, 130, "%") {
            prefs.iconSizePct = it; prefs.bumpSettingsVersion()
        })
        secGrid.addView(sliderRow("Dock Glass Density", prefs.glassPanelAlphaPct, 6, 58, "%") {
            prefs.glassPanelAlphaPct = it; prefs.bumpSettingsVersion()
        })
        secGrid.addView(toggleRow("Show App Labels", prefs.showLabels) {
            prefs.showLabels = it; prefs.bumpSettingsVersion()
        })
        secGrid.addView(toggleRow("Label Shadow", prefs.labelShadow) {
            prefs.labelShadow = it; prefs.bumpSettingsVersion()
        })
        secGrid.addView(toggleRow("Show Floating Glass Dock", prefs.showDock) {
            prefs.showDock = it; prefs.bumpSettingsVersion()
        })
        secGrid.addView(chipRow("App Sort Order", listOf("Popular", "A–Z", "System Last"), prefs.sortMode) {
            prefs.sortMode = it; prefs.customOrderKeys = emptyList(); prefs.bumpSettingsVersion(); recreate()
        })
        content.addView(secGrid, marginLp(0, 0, 0, 12))

        // --- SECTION 8: Reset & Hidden Apps ---
        val secReset = glassCard("Manage & Reset")
        val hiddenCount = prefs.hiddenApps.size
        if (hiddenCount > 0) {
            secReset.addView(actionButton("Restore $hiddenCount Hidden App(s)") {
                prefs.hiddenApps = emptySet()
                prefs.bumpSettingsVersion()
                Toast.makeText(this, "Hidden apps restored!", Toast.LENGTH_SHORT).show()
                recreate()
            }, marginLp(0, 0, 0, 8))
        }
        secReset.addView(actionButton("Reset All Settings to Defaults") {
            prefs.resetDefaults()
            DepthWallpaperManager.invalidate()
            (application as LiquidGlassApp).iconEngine.clearMemoryAndDisk()
            Toast.makeText(this, "Reset complete!", Toast.LENGTH_SHORT).show()
            recreate()
        })
        content.addView(secReset, marginLp(0, 0, 0, 20))

        scrollView.addView(content)
        root.addView(scrollView)
        setContentView(root)

        if (intent?.getStringExtra("scroll_section") == "wallpaper") {
            scrollView.post {
                wallpaperSectionView?.let { scrollView.smoothScrollTo(0, it.top - (20 * density).toInt()) }
            }
        }
    }

    private fun glassCard(title: String): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = LiquidGlassDrawable(24 * density, 40, 128, Color.WHITE)
            setPadding((16 * density).toInt(), (14 * density).toInt(), (16 * density).toInt(), (14 * density).toInt())
        }
        card.addView(text(title, 15.5f, 0xFF9EEBFF.toInt(), true), marginLp(0, 0, 0, 6))
        return card
    }

    private fun text(t: String, sp: Float, col: Int, bold: Boolean): TextView = TextView(this).apply {
        text = t
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(col)
        typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
    }

    private fun actionButton(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        background = LiquidGlassDrawable(16 * density, 56, 155, 0xFF8BEAFF.toInt())
        setPadding((12 * density).toInt(), (11 * density).toInt(), (12 * density).toInt(), (11 * density).toInt())
        setOnClickListener { onClick() }
    }

    private fun toggleRow(label: String, initial: Boolean, onChanged: (Boolean) -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (6 * density).toInt(), 0, (6 * density).toInt())
        }
        row.addView(text(label, 14f, Color.WHITE, false), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sw = Switch(this).apply {
            isChecked = initial
            setOnCheckedChangeListener { _, checked -> onChanged(checked) }
        }
        row.addView(sw)
        return row
    }

    private fun sliderRow(label: String, value: Int, minVal: Int, maxVal: Int, suffix: String, onChanged: (Int) -> Unit): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (6 * density).toInt(), 0, (4 * density).toInt())
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        top.addView(text(label, 13.5f, Color.WHITE, false), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val valView = text("$value$suffix", 12.5f, 0xFF9EEBFF.toInt(), true)
        top.addView(valView)
        col.addView(top)

        val sb = SeekBar(this).apply {
            max = maxVal - minVal
            progress = (value - minVal).coerceIn(0, max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = p + minVal
                    valView.text = "$v$suffix"
                    if (fromUser) onChanged(v)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        col.addView(sb)
        return col
    }

    private fun chipRow(label: String, options: List<String>, selected: Int, onPick: (Int) -> Unit): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (6 * density).toInt(), 0, (6 * density).toInt())
        }
        col.addView(text(label, 13.5f, Color.WHITE, false), marginLp(0, 0, 0, 6))
        val hs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        options.forEachIndexed { idx, opt ->
            val act = idx == selected
            val chip = TextView(this).apply {
                text = opt
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = if (act) Typeface.create("sans-serif-medium", Typeface.BOLD) else Typeface.DEFAULT
                background = LiquidGlassDrawable(14 * density, if (act) 92 else 26, if (act) 225 else 82, if (act) 0xFF6CEAFF.toInt() else Color.WHITE)
                setPadding((13 * density).toInt(), (7 * density).toInt(), (13 * density).toInt(), (7 * density).toInt())
                setOnClickListener { onPick(idx) }
            }
            row.addView(chip, wrapLp(0, 0, 8, 0))
        }
        hs.addView(row)
        col.addView(hs)
        return col
    }

    private fun wrapLp(l: Int, t: Int, r: Int, b: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins((l * density).toInt(), (t * density).toInt(), (r * density).toInt(), (b * density).toInt())
        }

    private fun marginLp(l: Int, t: Int, r: Int, b: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins((l * density).toInt(), (t * density).toInt(), (r * density).toInt(), (b * density).toInt())
        }

    private fun pickCustomPhoto() {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            startActivityForResult(intent, PICK_IMAGE_REQ)
        } catch (_: Throwable) {
            Toast.makeText(this, "No gallery picker found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun applyToSystemWallpaper() {
        try {
            val assets = DepthWallpaperManager.load(this, prefs)
            val wm = WallpaperManager.getInstance(this)
            wm.setBitmap(assets.background)
            Toast.makeText(this, "Depth wallpaper applied to system!", Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
            Toast.makeText(this, "Could not set system wallpaper", Toast.LENGTH_SHORT).show()
        }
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
            Toast.makeText(this, "Settings → Apps → Default apps → Home app", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_IMAGE_REQ && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            val ok = DepthWallpaperManager.saveCustomWallpaper(this, uri, prefs)
            if (ok) {
                Toast.makeText(this, "Custom depth wallpaper loaded!", Toast.LENGTH_SHORT).show()
                recreate()
            } else {
                Toast.makeText(this, "Could not load selected photo", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
