package com.liquidglass.launcher.icon

import com.liquidglass.launcher.R
import java.util.Locale

/**
 * Matches popular system apps, OEM apps (Google Pixel, Realme/ColorOS, Samsung, Xiaomi),
 * social apps, music players, and games to the curated borderless translucent liquid glass icon pack.
 * Every unmatched app automatically goes through the real-time universal liquid glass synthesizer!
 */
object CuratedGlassMatcher {

    fun matchDrawableRes(packageName: String, label: String, actionType: String? = null): Int? {
        if (actionType == "settings") return R.drawable.ic_glass_launcher
        if (actionType == "wallpaper") return R.drawable.ic_glass_wallpaper

        val pkg = packageName.lowercase(Locale.ROOT)
        val lbl = label.lowercase(Locale.ROOT)

        // Exact & high-confidence package matches first
        return when {
            pkg == "com.whatsapp.w4b" || pkg.contains("whatsapp") || lbl == "whatsapp" -> R.drawable.ic_glass_whatsapp
            pkg.contains("facebook.katana") || pkg.contains("facebook.lite") || pkg == "com.facebook.orca" && lbl.contains("facebook") || lbl == "facebook" || lbl == "fb" -> R.drawable.ic_glass_facebook
            pkg.contains("instagram") || lbl == "instagram" -> R.drawable.ic_glass_instagram
            pkg.contains("youtube.music") || lbl.contains("yt music") || lbl.contains("youtube music") -> R.drawable.ic_glass_ytmusic
            pkg.contains("youtube") || lbl == "youtube" -> R.drawable.ic_glass_youtube
            pkg.contains("spotify") || lbl.contains("spotify") -> R.drawable.ic_glass_spotify
            pkg.contains("telegram") || pkg.contains("org.thunderdog") || lbl.contains("telegram") -> R.drawable.ic_glass_telegram
            pkg.contains("snapchat") || lbl == "snapchat" -> R.drawable.ic_glass_snapchat
            pkg.contains("netflix") || lbl == "netflix" -> R.drawable.ic_glass_netflix
            pkg == "com.twitter.android" || pkg.contains("twitter") || lbl == "x" -> R.drawable.ic_glass_x
            pkg.contains("amazon") || pkg.contains("flipkart") || pkg.contains("myntra") || pkg.contains("meesho") || pkg.contains("shopping") || lbl.contains("shop") || lbl.contains("amazon") -> R.drawable.ic_glass_shopping

            // Photos / Gallery -> USER'S EXACT REFERENCE FLOWER ICON!
            pkg.contains("apps.photos") || pkg.contains("gallery") || pkg.contains("coloros.gallery") || pkg.contains("oplus.gallery") || pkg.contains("miui.gallery") || lbl == "photos" || lbl == "gallery" -> R.drawable.ic_glass_photos

            // Phone / Dialer
            pkg.contains("dialer") || pkg.contains("incallui") || pkg == "com.android.phone" || pkg.contains("coloros.phone") || pkg.contains("samsung.android.dialer") || lbl == "phone" || lbl == "dialer" || lbl == "calls" -> R.drawable.ic_glass_phone

            // Messages / SMS
            pkg.contains("apps.messaging") || pkg.contains("mms") || pkg.contains("messaging") || pkg == "com.facebook.orca" || lbl == "messages" || lbl == "messaging" || lbl == "sms" || lbl == "messenger" -> R.drawable.ic_glass_messages

            // Camera
            pkg.contains("googlecamera") || pkg.contains("camera") || pkg.contains("oplus.camera") || lbl == "camera" -> R.drawable.ic_glass_camera

            // Chrome / Browsers
            pkg == "com.android.chrome" || pkg.contains("chrome") || lbl == "chrome" -> R.drawable.ic_glass_chrome
            pkg.contains("browser") || pkg.contains("firefox") || pkg.contains("opera") || pkg.contains("brave") || pkg.contains("microsoft.emmx") || lbl.contains("browser") || lbl.contains("internet") -> R.drawable.ic_glass_browser

            // Music / Audio Players
            pkg.contains("music") || pkg.contains("jiosaavn") || pkg.contains("gaana") || pkg.contains("wynk") || pkg.contains("resso") || pkg.contains("soundcloud") || pkg.contains("player") && lbl.contains("music") || lbl == "music" || lbl.contains("audio") -> R.drawable.ic_glass_music
            pkg.contains("equalizer") || pkg.contains("eq") || pkg.contains("dolby") || lbl.contains("equalizer") -> R.drawable.ic_glass_equalizer

            // System Settings
            pkg == "com.android.settings" || pkg.contains("settings") && !pkg.contains("launcher") || lbl == "settings" -> R.drawable.ic_glass_settings

            // Clock / Alarm
            pkg.contains("deskclock") || pkg.contains("alarmclock") || pkg.contains("clock") || lbl == "clock" || lbl == "alarm" -> R.drawable.ic_glass_clock

            // Maps
            pkg.contains("apps.maps") || pkg.contains("google.android.apps.maps") || pkg.contains("waze") || lbl == "maps" -> R.drawable.ic_glass_maps

            // Play Store / App Store
            pkg == "com.android.vending" || pkg.contains("vending") || pkg.contains("play.store") || lbl.contains("play store") -> R.drawable.ic_glass_playstore
            pkg.contains("heytap.market") || pkg.contains("appmarket") || pkg.contains("galaxyapps") || pkg.contains("appstore") || lbl.contains("app market") || lbl.contains("store") -> R.drawable.ic_glass_store

            // Google Drive / Cloud
            pkg.contains("apps.docs") && !pkg.contains("editors") || pkg.contains("drive") || lbl == "drive" -> R.drawable.ic_glass_drive

            // Files / File Manager
            pkg.contains("documentsui") || pkg.contains("nbu.files") || pkg.contains("filemanager") || pkg.contains("file") || lbl == "files" || lbl.contains("file manager") || lbl.contains("my files") -> R.drawable.ic_glass_files

            // Calculator
            pkg.contains("calculator") || lbl == "calculator" || lbl == "calc" -> R.drawable.ic_glass_calculator

            // Calendar
            pkg.contains("calendar") || lbl == "calendar" -> R.drawable.ic_glass_calendar

            // Contacts
            pkg.contains("contacts") || lbl == "contacts" -> R.drawable.ic_glass_contacts

            // Mail / Gmail
            pkg.contains("android.gm") || pkg.contains("email") || pkg.contains("mail") || pkg.contains("outlook") || lbl == "gmail" || lbl == "mail" || lbl == "email" -> R.drawable.ic_glass_mail

            // Weather
            pkg.contains("weather") || lbl.contains("weather") -> R.drawable.ic_glass_weather

            // Notes / Keep
            pkg.contains("keep") || pkg.contains("notes") || pkg.contains("notepad") || pkg.contains("coloros.note") || lbl == "notes" || lbl == "keep" || lbl.contains("note") -> R.drawable.ic_glass_notes

            // Torch / Flashlight
            pkg.contains("flashlight") || pkg.contains("torch") || lbl.contains("torch") || lbl.contains("flash") -> R.drawable.ic_glass_torch

            // Games (BGMI, PUBG, Free Fire, COD, Play Games, general games)
            pkg.contains("play.games") || pkg.contains("pubg") || pkg.contains("bgmi") || pkg.contains("freefire") ||
                pkg.contains("activision") || pkg.contains("supercell") || pkg.contains("roblox") || pkg.contains("minecraft") ||
                pkg.contains("gamespace") || pkg.contains("gamecenter") || lbl.contains("game") || lbl.contains("pubg") ||
                lbl.contains("bgmi") || lbl.contains("free fire") || lbl.contains("ludo") || lbl.contains("clash") -> R.drawable.ic_glass_games

            else -> null
        }
    }
}
