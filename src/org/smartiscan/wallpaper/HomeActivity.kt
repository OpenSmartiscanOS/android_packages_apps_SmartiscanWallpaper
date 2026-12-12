package org.smartiscan.wallpaper

import android.app.WallpaperManager
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

/** "Themes, Wallpapers, Icons" (A11 WallpaperFragment): lock and desktop wallpaper rows (no app icons, no online). */
class HomeActivity : BaseActivity() {
    private lateinit var lockItem: ThumbItem
    private lateinit var homeItem: ThumbItem

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        titleBar.setTitle(R.string.home_title)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(d(30), d(36), d(30), d(36))
        col.clipChildren = false
        col.clipToPadding = false
        lockItem = ThumbItem(this).apply {
            setTexts(getString(R.string.lock_title), getString(R.string.lock_sub))
            background = groupBackground("top")
            setOnClickListener { go(C.ACTION_LOCK) }
        }
        homeItem = ThumbItem(this).apply {
            setTexts(getString(R.string.desktop_title), getString(R.string.desktop_sub))
            background = groupBackground("bottom")
            setOnClickListener { go(C.ACTION_DESKTOP) }
        }
        col.addView(lockItem, LinearLayout.LayoutParams(-1, -2))
        col.addView(homeItem, LinearLayout.LayoutParams(-1, -2))
        val sv = ScrollView(this)
        sv.overScrollMode = View.OVER_SCROLL_ALWAYS
        sv.clipChildren = false
        sv.clipToPadding = false
        sv.addView(col)
        setBody(sv)
    }

    override fun onResume() {
        super.onResume()
        bindThumb(lockItem, WallpaperManager.FLAG_LOCK)
        bindThumb(homeItem, WallpaperManager.FLAG_SYSTEM)
    }

    private fun go(action: String) = startActivity(Intent(action).setPackage(packageName))

    /** The wallpaper in use, as the system has it (A11 shows the current wallpaper's thumbnail). */
    private fun bindThumb(item: ThumbItem, which: Int) {
        val app = applicationContext
        val w = d(ThumbItem.THUMB_W)
        val h = d(ThumbItem.THUMB_H)
        Images.async {
            val b = try {
                // no separate lock wallpaper: the lock screen shows the system one
                val wm = WallpaperManager.getInstance(app)
                (wm.getWallpaperFile(which) ?: wm.getWallpaperFile(WallpaperManager.FLAG_SYSTEM))?.use { p ->
                    val bytes = java.io.FileInputStream(p.fileDescriptor).readBytes()
                    Images.decodeBytes(bytes, w, h)
                }
            } catch (e: Exception) {
                null
            }
            runOnUiThread { if (b != null) item.thumb.setImageDrawable(BitmapDrawable(resources, b)) }
        }
    }
}
