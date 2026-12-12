package org.smartiscan.wallpaper

import android.content.Context
import org.smartiscan.sdk.SmartiscanSdk
import org.smartiscan.sdk.theme.ThemeManager

/** The built-in wallpapers: the current theme's wallpaper.gallery.* keys, in the theme's order. */
object Gallery {
    /** Full keys. A theme lists its order in app.wallpaper.gallery_order (names, default first); keys not in it follow sorted. */
    fun keys(ctx: Context): List<String> {
        if (SmartiscanSdk.SDK_INT < 7) return emptyList()
        val tm = ThemeManager.from(ctx)
        val present = tm.getWallpaperKeys(C.GALLERY_PREFIX)
        if (present.isEmpty()) return emptyList()
        val set = present.toHashSet()
        val out = ArrayList<String>(present.size)
        val order = tm.getString(C.GALLERY_ORDER)
        if (order != null) {
            for (n in order.split(',')) {
                val k = C.GALLERY_PREFIX + n.trim()
                if (k in set && !out.contains(k)) out.add(k)
            }
        }
        for (k in present) if (!out.contains(k)) out.add(k)
        return out
    }

    fun uris(ctx: Context): List<String> = keys(ctx).map { C.themeUri(it) }
}
