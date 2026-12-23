package com.liquidglass.launcher.model

import android.content.ComponentName

data class AppEntry(
    val label: String,
    val packageName: String,
    val activityName: String,
    val isSystemApp: Boolean = false,
    val isLauncherAction: Boolean = false,
    val actionType: String? = null
) {
    val key: String
        get() = if (isLauncherAction) "action:$actionType" else "$packageName/$activityName"

    val componentName: ComponentName?
        get() = if (isLauncherAction) null else ComponentName(packageName, activityName)
}
