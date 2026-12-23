package com.liquidglass.launcher.model

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Process
import com.liquidglass.launcher.settings.LauncherPrefs

/**
 * Loads ALL launchable apps (system apps AND downloaded user apps) on any Android phone
 * (Pixel 10a, Realme C83, Samsung, Xiaomi, etc.) with NO app drawer — every app lives on Home Screen!
 */
class AppRepository(private val context: Context, private val prefs: LauncherPrefs) {

    private val priorityHints = listOf(
        "phone", "dialer", "whatsapp", "messages", "messaging", "camera", "photos", "gallery",
        "chrome", "youtube", "instagram", "facebook", "maps", "play store", "vending",
        "spotify", "music", "files", "settings", "clock", "calculator", "calendar"
    )

    fun loadAllApps(): List<AppEntry> {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val map = LinkedHashMap<String, AppEntry>()

        // Primary: LauncherApps API (cleanest on Android 8-16 including work profiles)
        try {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            val list = launcherApps?.getActivityList(null, Process.myUserHandle()) ?: emptyList()
            for (info in list) {
                val pkg = info.componentName.packageName
                if (pkg == selfPkg) continue
                val act = info.componentName.className
                val lbl = info.label?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
                val isSys = (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val entry = AppEntry(lbl, pkg, act, isSys)
                map[entry.key] = entry
            }
        } catch (_: Throwable) {}

        // Belt-and-suspenders fallback: PackageManager.queryIntentActivities (covers OEM quirks like Realme UI)
        try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION")
            val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            for (ri in resolved) {
                val ai = ri.activityInfo ?: continue
                val pkg = ai.packageName ?: continue
                if (pkg == selfPkg) continue
                val act = ai.name ?: continue
                val key = "$pkg/$act"
                if (map.containsKey(key)) continue
                val lbl = try { ri.loadLabel(pm).toString().trim() } catch (_: Throwable) { pkg }
                val isSys = (ai.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                map[key] = AppEntry(lbl.ifEmpty { pkg }, pkg, act, isSys)
            }
        } catch (_: Throwable) {}

        val hidden = prefs.hiddenApps
        val list = map.values.filter { it.key !in hidden }.toMutableList()

        // Inject sleek built-in Glass Settings & Depth Wall shortcuts right onto the home screen
        list.add(AppEntry("Glass Settings", selfPkg, "Settings", false, true, "settings"))
        list.add(AppEntry("Depth Wall", selfPkg, "Wallpaper", false, true, "wallpaper"))

        // Sort according to user preference
        val sorted = when (prefs.sortMode) {
            1 -> list.sortedBy { it.label.lowercase() }
            2 -> list.sortedWith(compareBy<AppEntry> { it.isSystemApp }.thenBy { it.label.lowercase() })
            else -> list.sortedWith(compareBy<AppEntry> { priorityScore(it) }.thenBy { it.label.lowercase() })
        }

        // Apply custom saved drag order if any
        val customOrder = prefs.customOrderKeys
        if (customOrder.isEmpty()) return sorted
        val orderMap = customOrder.withIndex().associate { it.value to it.index }
        return sorted.sortedWith(compareBy { orderMap[it.key] ?: (10000 + sorted.indexOf(it)) })
    }

    private fun priorityScore(entry: AppEntry): Int {
        if (entry.isLauncherAction) return if (entry.actionType == "settings") 90 else 91
        val lower = (entry.label + " " + entry.packageName).lowercase()
        val idx = priorityHints.indexOfFirst { lower.contains(it) }
        return if (idx >= 0) idx else if (!entry.isSystemApp) 50 else 120
    }

    fun pickDefaultDockApps(allApps: List<AppEntry>): List<AppEntry> {
        val savedKeys = prefs.dockKeys
        if (savedKeys.isNotEmpty()) {
            val matched = savedKeys.mapNotNull { key -> allApps.firstOrNull { it.key == key } }.take(4)
            if (matched.size >= 2) return matched
        }
        val wanted = listOf("phone", "dialer", "whatsapp", "messages", "messaging", "camera", "chrome", "photos", "gallery")
        val picks = mutableListOf<AppEntry>()
        for (w in wanted) {
            if (picks.size >= 4) break
            val found = allApps.firstOrNull { a ->
                !a.isLauncherAction && a !in picks &&
                    (a.label.lowercase().contains(w) || a.packageName.lowercase().contains(w))
            }
            if (found != null) picks.add(found)
        }
        for (a in allApps) {
            if (picks.size >= 4) break
            if (!a.isLauncherAction && a !in picks) picks.add(a)
        }
        return picks
    }
}
