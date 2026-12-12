package org.smartiscan.wallpaper

import android.net.Uri

/** Names shared with the lock screen, system_server and the Settings keys (docs/rebuild/wallpaper-spec.md 7.3). */
object C {
    const val AUTHORITY = "org.smartiscan.wallpaper"
    val TABLE: Uri = Uri.parse("content://$AUTHORITY/wallpapers")
    const val PERMISSION = "org.smartiscan.permission.WALLPAPER_HISTORY"

    // wallpaper_type (A11 WallpaperProvider)
    const val TYPE_LOCK = 1
    const val TYPE_DESKTOP = 2
    const val TYPE_AUTO = 4

    const val THEME_SCHEME = "smartiscan-theme"
    const val FILE_PREFIX = "content://$AUTHORITY/file/"

    const val ACTION_LOCK = "org.smartiscan.wallpaper.action.LOCK_WALLPAPER"
    const val ACTION_DESKTOP = "org.smartiscan.wallpaper.action.DESKTOP_WALLPAPER"
    const val ACTION_EXTERNAL = "org.smartiscan.wallpaper.action.EXTERNAL_WALLPAPER_SET"
    const val METHOD_NEXT_LOCK = "next_lock_wallpaper"

    // Settings.Secure
    const val KEY_AUTO = "smartiscan_wallpaper_auto_switch"
    const val KEY_AUTO_MINUTES = "smartiscan_wallpaper_auto_switch_minutes"
    const val KEY_FOUR_FINGER = "smartiscan_keyguard_four_finger"
    const val KEY_BLUR = "smartiscan_launcher_wallpaper_blur"

    const val GALLERY_PREFIX = "wallpaper.gallery."
    const val GALLERY_ORDER = "app.wallpaper.gallery_order"

    /** A11 KeyguardViewPager MAX_WALLPAPER_COUNT. */
    const val MAX_LIST = 25

    val FREQUENCIES = intArrayOf(0, 15, 30, 60, 120, 240, 480, 1440)

    fun themeUri(key: String) = "$THEME_SCHEME://$key"
}
