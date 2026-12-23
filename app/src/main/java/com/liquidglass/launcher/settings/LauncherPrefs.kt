package com.liquidglass.launcher.settings

import android.content.Context
import android.content.SharedPreferences

/**
 * Stores every Liquid Glass Launcher customization option cleanly in SharedPreferences.
 */
class LauncherPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("liquid_glass_prefs", Context.MODE_PRIVATE)

    // --- Home Grid Layout (No App Drawer: all apps live on Home Screen!) ---
    var gridColumns: Int
        get() = prefs.getInt("grid_cols", 4).coerceIn(3, 5)
        set(v) = prefs.edit().putInt("grid_cols", v.coerceIn(3, 5)).apply()

    var gridRows: Int
        get() = prefs.getInt("grid_rows", 5).coerceIn(4, 7)
        set(v) = prefs.edit().putInt("grid_rows", v.coerceIn(4, 7)).apply()

    var iconSizePct: Int
        get() = prefs.getInt("icon_size_pct", 100).coerceIn(72, 130)
        set(v) = prefs.edit().putInt("icon_size_pct", v.coerceIn(72, 130)).apply()

    var showLabels: Boolean
        get() = prefs.getBoolean("show_labels", true)
        set(v) = prefs.edit().putBoolean("show_labels", v).apply()

    var showDock: Boolean
        get() = prefs.getBoolean("show_dock", true)
        set(v) = prefs.edit().putBoolean("show_dock", v).apply()

    var labelShadow: Boolean
        get() = prefs.getBoolean("label_shadow", true)
        set(v) = prefs.edit().putBoolean("label_shadow", v).apply()

    // --- Liquid Glass Appearance ---
    var glassOpacityPct: Int
        get() = prefs.getInt("glass_opacity_pct", 76).coerceIn(35, 100)
        set(v) = prefs.edit().putInt("glass_opacity_pct", v.coerceIn(35, 100)).apply()

    var glassVibrancyPct: Int
        get() = prefs.getInt("glass_vibrancy_pct", 122).coerceIn(60, 175)
        set(v) = prefs.edit().putInt("glass_vibrancy_pct", v.coerceIn(60, 175)).apply()

    var glassRimPct: Int
        get() = prefs.getInt("glass_rim_pct", 100).coerceIn(0, 150)
        set(v) = prefs.edit().putInt("glass_rim_pct", v.coerceIn(0, 150)).apply()

    var glassPanelAlphaPct: Int
        get() = prefs.getInt("glass_panel_alpha_pct", 22).coerceIn(6, 58)
        set(v) = prefs.edit().putInt("glass_panel_alpha_pct", v.coerceIn(6, 58)).apply()

    var glassBlurStrength: Int
        get() = prefs.getInt("glass_blur_strength", 20).coerceIn(0, 40)
        set(v) = prefs.edit().putInt("glass_blur_strength", v.coerceIn(0, 40)).apply()

    var useCuratedIcons: Boolean
        get() = prefs.getBoolean("use_curated_icons", true)
        set(v) = prefs.edit().putBoolean("use_curated_icons", v).apply()

    // 0 = Pure Borderless Color Glass (matches reference!), 1 = Frosted Crystal Tint, 2 = Iridescent Prism
    var iconStyleMode: Int
        get() = prefs.getInt("icon_style_mode", 0).coerceIn(0, 2)
        set(v) = prefs.edit().putInt("icon_style_mode", v.coerceIn(0, 2)).apply()

    // --- Icon Animations ---
    // 0 = Off, 1 = Subtle Float, 2 = Liquid Alive, 3 = Wave Dance
    var iconAnimMode: Int
        get() = prefs.getInt("icon_anim_mode", 2).coerceIn(0, 3)
        set(v) = prefs.edit().putInt("icon_anim_mode", v.coerceIn(0, 3)).apply()

    var iconShimmer: Boolean
        get() = prefs.getBoolean("icon_shimmer", true)
        set(v) = prefs.edit().putBoolean("icon_shimmer", v).apply()

    var iconAnimSpeedPct: Int
        get() = prefs.getInt("icon_anim_speed_pct", 100).coerceIn(40, 180)
        set(v) = prefs.edit().putInt("icon_anim_speed_pct", v.coerceIn(40, 180)).apply()

    // --- Water Drop Transition & Scroll Effects ---
    // 0 = Water Drop Ripple, 1 = Liquid Bubble, 2 = Hydro Wave, 3 = Water Lens
    var scrollEffectMode: Int
        get() = prefs.getInt("scroll_effect_mode", 0).coerceIn(0, 3)
        set(v) = prefs.edit().putInt("scroll_effect_mode", v.coerceIn(0, 3)).apply()

    var waterDropIntensityPct: Int
        get() = prefs.getInt("water_drop_intensity_pct", 100).coerceIn(0, 160)
        set(v) = prefs.edit().putInt("water_drop_intensity_pct", v.coerceIn(0, 160)).apply()

    var touchRipples: Boolean
        get() = prefs.getBoolean("touch_ripples", true)
        set(v) = prefs.edit().putBoolean("touch_ripples", v).apply()

    var hapticsEnabled: Boolean
        get() = prefs.getBoolean("haptics_enabled", true)
        set(v) = prefs.edit().putBoolean("haptics_enabled", v).apply()

    // --- Depth Wallpaper & Depth Clock ---
    // 0 = Liquid Ocean Sphere, 1 = Aurora Glass Peaks, 2 = Sunset Crystal Dunes, 3 = Emerald Water Drop, 4 = Prism Lotus Bloom, 5 = Custom Photo
    var wallpaperIndex: Int
        get() = prefs.getInt("wallpaper_index", 1).coerceIn(0, 5)
        set(v) = prefs.edit().putInt("wallpaper_index", v.coerceIn(0, 5)).apply()

    var customWallpaperPath: String?
        get() = prefs.getString("custom_wallpaper_path", null)
        set(v) = prefs.edit().putString("custom_wallpaper_path", v).apply()

    var depthEnabled: Boolean
        get() = prefs.getBoolean("depth_enabled", true)
        set(v) = prefs.edit().putBoolean("depth_enabled", v).apply()

    var depthStrengthPct: Int
        get() = prefs.getInt("depth_strength_pct", 100).coerceIn(0, 180)
        set(v) = prefs.edit().putInt("depth_strength_pct", v.coerceIn(0, 180)).apply()

    var showDepthClock: Boolean
        get() = prefs.getBoolean("show_depth_clock", true)
        set(v) = prefs.edit().putBoolean("show_depth_clock", v).apply()

    var clockOnPageOneOnly: Boolean
        get() = prefs.getBoolean("clock_page_one_only", true)
        set(v) = prefs.edit().putBoolean("clock_page_one_only", v).apply()

    var clockSizePct: Int
        get() = prefs.getInt("clock_size_pct", 100).coerceIn(65, 145)
        set(v) = prefs.edit().putInt("clock_size_pct", v.coerceIn(65, 145)).apply()

    var clockOffsetYPct: Int
        get() = prefs.getInt("clock_offset_y_pct", 0).coerceIn(-40, 60)
        set(v) = prefs.edit().putInt("clock_offset_y_pct", v.coerceIn(-40, 60)).apply()

    // 0 = Translucent Liquid Glass, 1 = Outlined Crystal, 2 = Frosted Pearl, 3 = Iridescent Prism
    var clockStyleMode: Int
        get() = prefs.getInt("clock_style_mode", 0).coerceIn(0, 3)
        set(v) = prefs.edit().putInt("clock_style_mode", v.coerceIn(0, 3)).apply()

    var use24Hour: Boolean
        get() = prefs.getBoolean("use_24_hour", false)
        set(v) = prefs.edit().putBoolean("use_24_hour", v).apply()

    var showDateLine: Boolean
        get() = prefs.getBoolean("show_date_line", true)
        set(v) = prefs.edit().putBoolean("show_date_line", v).apply()

    // Bump version whenever icon visual settings change to trigger cache refresh
    var iconCacheVersion: Int
        get() = prefs.getInt("icon_cache_version", 1)
        set(v) = prefs.edit().putInt("icon_cache_version", v).apply()

    // --- Hidden Apps (CSV of package/activity keys) ---
    var hiddenApps: Set<String>
        get() = prefs.getStringSet("hidden_apps", emptySet())?.toSet() ?: emptySet()
        set(v) = prefs.edit().putStringSet("hidden_apps", v).apply()

    // --- Dock pinned app keys (up to 4) ---
    var dockKeys: List<String>
        get() {
            val raw = prefs.getString("dock_keys", "") ?: ""
            return if (raw.isBlank()) emptyList() else raw.split("||").filter { it.isNotBlank() }
        }
        set(v) = prefs.edit().putString("dock_keys", v.joinToString("||")).apply()

    // --- Sort Order: 0 = Smart Popular First, 1 = A-Z, 2 = System Last ---
    var sortMode: Int
        get() = prefs.getInt("sort_mode", 0).coerceIn(0, 2)
        set(v) = prefs.edit().putInt("sort_mode", v.coerceIn(0, 2)).apply()

    // --- Performance Mode for Budget Devices (e.g. smooth 60fps on Realme C83) ---
    var highQualityShader: Boolean
        get() = prefs.getBoolean("high_quality_shader", true)
        set(v) = prefs.edit().putBoolean("high_quality_shader", v).apply()

    // --- Custom App Ordering (JSON-like CSV) ---
    var customOrderKeys: List<String>
        get() {
            val raw = prefs.getString("custom_order_keys", "") ?: ""
            return if (raw.isBlank()) emptyList() else raw.split("||").filter { it.isNotBlank() }
        }
        set(v) = prefs.edit().putString("custom_order_keys", v.joinToString("||")).apply()

    var settingsVersion: Int
        get() = prefs.getInt("settings_version", 1)
        set(v) = prefs.edit().putInt("settings_version", v).apply()

    fun bumpSettingsVersion() {
        settingsVersion = settingsVersion + 1
    }

    fun bumpIconCacheVersion() {
        iconCacheVersion = iconCacheVersion + 1
        bumpSettingsVersion()
    }

    fun resetDefaults() {
        val prevIconVer = iconCacheVersion
        val prevSetVer = settingsVersion
        prefs.edit().clear().apply()
        iconCacheVersion = prevIconVer + 1
        settingsVersion = prevSetVer + 1
    }
}
