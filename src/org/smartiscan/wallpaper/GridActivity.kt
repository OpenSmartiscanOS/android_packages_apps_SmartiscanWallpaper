package org.smartiscan.wallpaper

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.TextView
import org.smartiscan.ui.Fonts

/** Shared by the built-in and previous wallpapers pages: a 3 column grid of 320 x 525 cells, 30 px gaps and margins. */
abstract class GridActivity : BaseActivity() {
    protected lateinit var grid: GridView
    protected lateinit var body: FrameLayout
    protected var type = C.TYPE_LOCK
    protected val items = ArrayList<String>()
    private val cellW get() = d(320)
    private val cellH get() = d(525)
    private var empty: TextView? = null

    /** Number of cells before the items (the history page has the "add" cell). */
    protected open val lead = 0

    abstract fun bindCell(cell: WallCell, position: Int)
    abstract fun onCellClick(position: Int)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        type = intent.getIntExtra("type", C.TYPE_LOCK)
        root.setBackgroundColor(0xFFFFFFFF.toInt())
        grid = GridView(this)
        grid.numColumns = 3
        grid.columnWidth = cellW
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.horizontalSpacing = d(30)
        grid.verticalSpacing = d(30)
        grid.setPadding(d(30), d(30), d(30), d(60))
        grid.clipToPadding = false
        grid.selector = android.graphics.drawable.ColorDrawable(0)
        grid.setBackgroundColor(0xFFFFFFFF.toInt())
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, pos, _ -> onCellClick(pos) }
        body = FrameLayout(this)
        body.addView(grid, FrameLayout.LayoutParams(-1, -1))
        setBody(body)
    }

    override fun onInsets(l: Int, t: Int, r: Int, b: Int) {
        grid.setPadding(d(30), d(30), d(30), d(60) + b)
    }

    protected fun refresh() = adapter.notifyDataSetChanged()

    protected fun showEmpty(text: Int?) {
        if (text == null) {
            empty?.let { body.removeView(it) }
            empty = null
            return
        }
        if (empty == null) {
            empty = TextView(this).apply {
                designSize(42.5f)
                typeface = Fonts.typeface(this@GridActivity, Fonts.WEIGHT_REGULAR)
                setTextColor(0x80000000.toInt())
                gravity = Gravity.CENTER
                setPadding(d(90), 0, d(90), d(240))
            }
            body.addView(empty, FrameLayout.LayoutParams(-1, -1))
        }
        empty!!.setText(text)
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = lead + items.size
        override fun getItem(p: Int) = null
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convert: View?, parent: ViewGroup): View {
            val cell = (convert as? WallCell) ?: WallCell(this@GridActivity).apply {
                layoutParams = android.widget.AbsListView.LayoutParams(cellW, cellH)
            }
            bindCell(cell, p)
            return cell
        }
    }

    protected fun loadInto(cell: WallCell, uri: String) = Images.load(this, cell.image, uri, cellW, cellH)

    protected fun preview(index: Int) {
        startActivity(
            Intent(this, PreviewActivity::class.java)
                .putStringArrayListExtra("uris", ArrayList(items))
                .putExtra("index", index)
                .putExtra("type", type)
        )
    }
}

fun Context.currentUris(): Set<String> = setOfNotNull(Store.currentLock(this), Store.currentDesktop(this))
