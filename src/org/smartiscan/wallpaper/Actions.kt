package org.smartiscan.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.net.Uri
import android.provider.Settings
import android.util.Log
import java.io.File

object Actions {
    private const val TAG = "SmartiscanWallpaper"

    /**
     * Sets the lock wallpaper (FLAG_LOCK) and records it as history type 1. [uri] may be a temporary crop result
     * (file: in our cache), which is first stored. Returns the stored uri or null. Blocking.
     */
    fun applyLock(ctx: Context, uri: String): String? {
        val u = store(ctx, uri, C.TYPE_LOCK) ?: return null
        if (!set(ctx, u, WallpaperManager.FLAG_LOCK)) return null
        Store.put(ctx, u, C.TYPE_LOCK)
        Store.setCurrentLock(ctx, u)
        return u
    }

    /** Desktop: FLAG_SYSTEM only (user decision), history type 2. */
    fun applyDesktop(ctx: Context, uri: String): String? {
        val u = store(ctx, uri, C.TYPE_DESKTOP) ?: return null
        if (!set(ctx, u, WallpaperManager.FLAG_SYSTEM)) return null
        Store.put(ctx, u, C.TYPE_DESKTOP)
        Store.setCurrentDesktop(ctx, u)
        return u
    }

    /** A crop result (file: uri in the cache dir) is imported into the files dir; other uris are kept. */
    private fun store(ctx: Context, uri: String, type: Int): String? {
        if (!uri.startsWith("file:")) return uri
        val f = File(Uri.parse(uri).path ?: return null)
        val out = Store.open(ctx, uri)?.use { input -> Store.newFile(ctx, type) { input.copyTo(it) } }
        f.delete()
        return out
    }

    private fun set(ctx: Context, uri: String, which: Int): Boolean {
        return try {
            val wm = WallpaperManager.getInstance(ctx)
            Store.open(ctx, uri)?.use { wm.setStream(it, null, true, which) }
            true
        } catch (e: Exception) {
            Log.w(TAG, "cannot set wallpaper $uri", e)
            false
        }
    }

    /**
     * next_lock_wallpaper: the list rules of A11 KeyguardViewPager (types 1, 2, 4, distinct, _id DESC, at most 25),
     * the entry after the current lock wallpaper, set with FLAG_LOCK. No history row (A11 does not write one either).
     */
    @Synchronized
    fun nextLock(ctx: Context): Boolean {
        val list = Store.autoList(ctx)
        if (list.isEmpty()) return false
        val cur = Store.currentLock(ctx)
        val i = list.indexOf(cur)
        if (i >= 0 && list.size < 2) return false
        val next = list[(i + 1) % list.size]
        if (!set(ctx, next, WallpaperManager.FLAG_LOCK)) return false
        Store.setCurrentLock(ctx, next)
        return true
    }

    /** EXTERNAL_WALLPAPER_SET: another app set a wallpaper; copy it into the history (A11 WallpaperChangedReceiver). Blocking. */
    fun importExternal(ctx: Context, which: Int) {
        val wm = WallpaperManager.getInstance(ctx)
        for ((flag, type) in arrayOf(WallpaperManager.FLAG_LOCK to C.TYPE_LOCK, WallpaperManager.FLAG_SYSTEM to C.TYPE_DESKTOP)) {
            if (which and flag == 0) continue
            try {
                val pfd = wm.getWallpaperFile(flag) ?: continue
                val uri = pfd.use { p ->
                    java.io.FileInputStream(p.fileDescriptor).use { input -> Store.newFile(ctx, type) { input.copyTo(it) } }
                } ?: continue
                if (flag == WallpaperManager.FLAG_LOCK) Store.setCurrentLock(ctx, uri) else Store.setCurrentDesktop(ctx, uri)
            } catch (e: Exception) {
                Log.w(TAG, "cannot import external wallpaper $flag", e)
            }
        }
    }

    // --- settings ---
    fun autoSwitchOn(ctx: Context) = Settings.Secure.getInt(ctx.contentResolver, C.KEY_AUTO, 0) == 1
    fun stopAutoSwitch(ctx: Context) {
        Settings.Secure.putInt(ctx.contentResolver, C.KEY_AUTO, 0)
    }
}
