package com.liquidglass.launcher

import android.app.Application
import com.liquidglass.launcher.icon.LiquidGlassIconEngine
import com.liquidglass.launcher.settings.LauncherPrefs

class LiquidGlassApp : Application() {
    lateinit var prefs: LauncherPrefs
        private set
    lateinit var iconEngine: LiquidGlassIconEngine
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = LauncherPrefs(this)
        iconEngine = LiquidGlassIconEngine(this, prefs)
    }
}
