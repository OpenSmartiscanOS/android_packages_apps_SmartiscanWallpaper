package org.smartiscan.wallpaper

import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.ImageView

/**
 * Previous wallpapers (A11 PhoneHistoryWallpaperActivity): first cell adds a picture from the photos, then the history
 * of types 1 and 2 newest first; an edit mode deletes entries.
 */
class HistoryActivity : GridActivity() {
    override val lead = 1
    private var editing = false
    private val selected = LinkedHashSet<String>()
    private var first = true
    private var pickCancelledFirst = false
    private var loaded = false
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        first = savedInstanceState == null
        titleBar.setTitle(R.string.history_title)
        contentResolver.registerContentObserver(C.TABLE, false, observer)
        updateBar()
        reload()
    }

    override fun onDestroy() {
        contentResolver.unregisterContentObserver(observer)
        super.onDestroy()
    }

    private fun reload() {
        val app = applicationContext
        Images.async {
            val list = Store.history(app)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                items.clear()
                items.addAll(list)
                selected.retainAll(list.toSet())
                refresh()
                updateBar()
                if (!loaded) {
                    loaded = true
                    if (first && list.isEmpty()) pick()
                }
            }
        }
    }

    private fun hasEditable() = items.any { it !in currentUris() }

    private fun updateBar() {
        titleBar.removeAllLeftViews()
        titleBar.removeAllRightViews()
        if (editing) {
            titleBar.addLeftIcon("app.wallpaper.icon_cancel").setOnClickListener { setEditing(false) }
            val del = titleBar.addRightIcon("app.wallpaper.icon_delete")
            del.isEnabled = selected.isNotEmpty()
            del.setOnClickListener { if (selected.isNotEmpty()) deleteSelected() }
        } else {
            titleBar.addLeftIcon("widget.titlebar.back").setOnClickListener { finish() }
            val edit = titleBar.addRightIcon("app.wallpaper.icon_select")
            edit.isEnabled = hasEditable()
            edit.setOnClickListener { if (hasEditable()) setEditing(true) }
        }
    }

    private fun setEditing(on: Boolean) {
        editing = on
        selected.clear()
        updateBar()
        refresh()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (editing) setEditing(false) else super.onBackPressed()
    }

    private fun deleteSelected() {
        val app = applicationContext
        val del = ArrayList(selected)
        Images.async {
            for (u in del) Store.deleteUri(app, u)
            runOnUiThread { setEditing(false) }
        }
    }

    override fun bindCell(cell: WallCell, position: Int) {
        if (position == 0) {
            cell.image.tag = null
            cell.image.scaleType = ImageView.ScaleType.FIT_XY
            cell.image.setBackgroundColor(0)
            cell.image.setImageDrawable(themeDrawableOrNull(if (editing) "disabled" else "normal"))
            cell.image.contentDescription = getString(R.string.add_wallpaper)
            cell.setMark(null)
            return
        }
        cell.image.scaleType = ImageView.ScaleType.CENTER_CROP
        cell.image.setBackgroundColor(0x14000000)
        cell.image.contentDescription = null
        val uri = items[position - 1]
        loadInto(cell, uri)
        if (editing) {
            val on = uri in selected
            cell.setMark(themeDrawable(if (on) "app.wallpaper.select_on" else "app.wallpaper.select_off"), fill = on)
        } else {
            cell.setMark(null)
        }
    }

    /** The add cell picture is a stateful theme key; the disabled look is the "disabled" state. */
    private fun themeDrawableOrNull(state: String) = themeDrawable("app.wallpaper.add")?.also {
        if (state == "disabled") it.state = intArrayOf(-android.R.attr.state_enabled)
    }

    override fun onCellClick(position: Int) {
        if (position == 0) {
            if (!editing) pick()
            return
        }
        val uri = items[position - 1]
        if (editing) {
            if (uri in currentUris()) {
                toast(R.string.current_cannot_delete)
                return
            }
            if (!selected.remove(uri)) selected.add(uri)
            updateBar()
            refresh()
        } else {
            preview(position - 1)
        }
    }

    private fun pick() {
        try {
            startActivityForResult(Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), REQ_PICK)
        } catch (e: Exception) {
            toast(R.string.crop_failed)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        when (requestCode) {
            REQ_PICK -> {
                val u = data?.data
                if (resultCode == RESULT_OK && u != null) {
                    startActivityForResult(Intent(this, CropActivity::class.java).setData(u).putExtra("type", type), REQ_CROP)
                } else if (first && items.isEmpty()) {
                    finish()
                }
            }
            REQ_CROP -> {
                val out = data?.getStringExtra("output")
                if (resultCode == RESULT_OK && out != null) {
                    startActivity(
                        Intent(this, PreviewActivity::class.java)
                            .putStringArrayListExtra("uris", arrayListOf(out))
                            .putExtra("index", 0)
                            .putExtra("type", type)
                    )
                }
            }
        }
    }

    companion object {
        private const val REQ_PICK = 1
        private const val REQ_CROP = 2
    }
}
