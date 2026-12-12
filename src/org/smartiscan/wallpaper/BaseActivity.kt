package org.smartiscan.wallpaper

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.RelativeLayout
import org.smartiscan.ui.widget.TitleBar

/** Title bar on top (with the status bar area), content below, system bar insets applied. */
abstract class BaseActivity : Activity() {
    lateinit var root: RelativeLayout
    lateinit var header: FrameLayout
    lateinit var titleBar: TitleBar
    protected var bottomInset = 0
    private var content: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.slide_in_right, R.anim.slide_out_left)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.slide_in_left, R.anim.slide_out_right)
        root = RelativeLayout(this)
        root.clipChildren = false
        root.clipToPadding = false
        titleBar = TitleBar(this)
        header = FrameLayout(this)
        header.id = View.generateViewId()
        header.clipChildren = false
        header.setBackgroundColor(Color.WHITE)
        header.addView(titleBar, FrameLayout.LayoutParams(-1, -2))
        titleBar.addLeftIcon("widget.titlebar.back").setOnClickListener { finish() }
        root.setOnApplyWindowInsetsListener { _, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            header.setPadding(b.left, b.top, b.right, 0)
            bottomInset = b.bottom
            onInsets(b.left, b.top, b.right, b.bottom)
            ins
        }
        setContentView(root)
    }

    /** Adds [view] below the title bar; the header is added last so its shadow lies over the content. */
    protected fun setBody(view: View) {
        content?.let { root.removeView(it) }
        content = view
        root.removeView(header)
        root.addView(view, RelativeLayout.LayoutParams(-1, -1).apply { addRule(RelativeLayout.BELOW, header.id) })
        root.addView(header, RelativeLayout.LayoutParams(-1, -2).apply { addRule(RelativeLayout.ALIGN_PARENT_TOP) })
    }

    protected open fun onInsets(l: Int, t: Int, r: Int, b: Int) {}

    protected fun toast(resId: Int) = android.widget.Toast.makeText(this, resId, android.widget.Toast.LENGTH_LONG).show()

    fun open(i: Intent) = startActivity(i)
}
