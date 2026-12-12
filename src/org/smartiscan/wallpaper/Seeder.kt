package org.smartiscan.wallpaper

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import org.smartiscan.sdk.theme.ThemeManager

/**
 * First-run content of the history (A11 WallpaperDbHelper.onCreate): the default history as type 2, the desktop default,
 * and a type 4 pool of photographs up to 25 distinct wallpapers. The wallpapers come from the theme, which may not be
 * ready yet (or have none), so this retries until the theme has some and then never runs again.
 */
object Seeder {
    private val DEFAULT_HISTORY = listOf("three_horse", "zebra", "smartisan_lockscreen_32", "smartisan_lockscreen_25", "smartisan_lockscreen_11")
    private const val DEFAULT_DESKTOP = "smartisan_lockscreen_30"
    private const val TRIES = 30
    private const val RETRY_MS = 4000L

    @Volatile private var started = false
    private lateinit var handler: Handler

    @Synchronized
    fun start(ctx: Context) {
        if (started) return
        started = true
        val app = ctx.applicationContext ?: ctx
        if (Store.prefs(app).getBoolean("seeded", false)) return
        val t = HandlerThread("wp-seed").also { it.start() }
        handler = Handler(t.looper)
        var n = 0
        val run = object : Runnable {
            override fun run() {
                val ok = try {
                    seed(app)
                } catch (e: Exception) {
                    false
                }
                if (!ok && ++n < TRIES) handler.postDelayed(this, RETRY_MS) else t.quitSafely()
            }
        }
        handler.post(run)
        // a theme switched later may bring wallpapers
        ThemeManager.from(app).addListener({ handler.post(run) }) { }
    }

    @Synchronized
    private fun seed(ctx: Context): Boolean {
        val prefs = Store.prefs(ctx)
        if (prefs.getBoolean("seeded", false)) return true
        val keys = Gallery.keys(ctx)
        val present = Store.themeKeys(ctx)
        if (keys.isEmpty() && "wallpaper.home.default" !in present) return false
        val names = keys.map { it.removePrefix(C.GALLERY_PREFIX) }
        val have = names.toHashSet()
        val distinct = LinkedHashSet<String>()
        // type 4 pool: photographs only (A11: names not starting with wallpaper_)
        val pool = ArrayList<String>()
        for (n in names) {
            if (!n.startsWith("wallpaper_") && !n.startsWith("wallpaper") && have.contains(n)) pool.add(n)
        }
        val hist = DEFAULT_HISTORY.filter { it in have }
        val firstDefault = if (hist.isNotEmpty()) null else if ("wallpaper.home.default" in present) "wallpaper.home.default" else null
        val now = System.currentTimeMillis()
        var order = 0L
        // pool first: it has the lowest _id, the default history the highest (the lock list is _id DESC)
        for (n in pool) {
            if (distinct.size >= C.MAX_LIST) break
            if (n in hist || n == DEFAULT_DESKTOP) continue
            distinct.add(n)
            Store.put(ctx, C.themeUri(C.GALLERY_PREFIX + n), C.TYPE_AUTO, now + order++)
        }
        if (DEFAULT_DESKTOP in have) Store.put(ctx, C.themeUri(C.GALLERY_PREFIX + DEFAULT_DESKTOP), C.TYPE_DESKTOP, 500)
        for ((i, n) in hist.reversed().withIndex()) {
            Store.put(ctx, C.themeUri(C.GALLERY_PREFIX + n), C.TYPE_DESKTOP, 1000L - (hist.size - 1 - i))
        }
        if (firstDefault != null) Store.put(ctx, C.themeUri(firstDefault), C.TYPE_DESKTOP, 1000)
        if (Store.currentLock(ctx) == null) {
            (hist.firstOrNull()?.let { C.GALLERY_PREFIX + it } ?: firstDefault)?.let { Store.setCurrentLock(ctx, C.themeUri(it)) }
        }
        if (Store.currentDesktop(ctx) == null) {
            (hist.firstOrNull()?.let { C.GALLERY_PREFIX + it } ?: firstDefault)?.let { Store.setCurrentDesktop(ctx, C.themeUri(it)) }
        }
        prefs.edit().putBoolean("seeded", true).apply()
        return true
    }
}
