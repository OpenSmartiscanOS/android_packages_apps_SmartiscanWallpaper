package org.smartiscan.wallpaper

import android.os.Bundle

/** Built-in wallpapers (A11 LockscreenWallpapersActivity): the current theme's wallpaper.gallery.* pictures. */
class BuiltinActivity : GridActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        titleBar.setTitle(R.string.builtin_title)
        val app = applicationContext
        Images.async {
            val list = Gallery.uris(app)
            runOnUiThread {
                items.clear()
                items.addAll(list)
                showEmpty(if (list.isEmpty()) R.string.builtin_empty else null)
                refresh()
            }
        }
    }

    override fun bindCell(cell: WallCell, position: Int) = loadInto(cell, items[position])

    override fun onCellClick(position: Int) = preview(position)
}
