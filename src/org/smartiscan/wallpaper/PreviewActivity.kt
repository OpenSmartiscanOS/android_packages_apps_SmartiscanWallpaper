package org.smartiscan.wallpaper

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.Shader
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import org.smartiscan.sdk.theme.ThemeManager
import org.smartiscan.ui.app.AlertDialog
import org.smartiscan.ui.widget.SmallButton

/** The miniature of the lock screen or desktop in a phone frame (A11 LockscreenPreview), strip of thumbnails, "Use". */
class PreviewActivity : BaseActivity() {
    private lateinit var uris: List<String>
    private var index = 0
    private var type = C.TYPE_LOCK
    private lateinit var screen: FrameLayout
    private lateinit var wp: ImageView
    private lateinit var overlay: ImageView
    private lateinit var frame: ImageView
    private lateinit var stripBox: FrameLayout
    private lateinit var hsv: HorizontalScrollView
    private lateinit var strip: LinearLayout
    private val checks = ArrayList<ImageView>()
    private var full = false
    private var fullAnim: ValueAnimator? = null
    private var f = 0f // 0 = in the frame, 1 = full screen
    private var holeX = 0f
    private var holeY = 0f
    private var holeW = 1f
    private var holeH = 1f
    private var loading: String? = null
    private lateinit var useBtn: SmallButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        uris = intent.getStringArrayListExtra("uris") ?: emptyList<String>().also { finish() }
        index = intent.getIntExtra("index", 0).coerceIn(0, maxOf(0, uris.size - 1))
        type = intent.getIntExtra("type", C.TYPE_LOCK)
        titleBar.setTitle(R.string.preview_title)
        useBtn = SmallButton(this).apply {
            buttonStyle = SmallButton.Style.HIGHLIGHT
            setText(R.string.use)
            setOnClickListener { onUse() }
        }
        titleBar.addRightView(useBtn)

        // background: the grey texture
        val bg = View(this)
        val tex = ThemeManager.from(this).getDrawable("app.wallpaper.preview_bg")
        if (tex is BitmapDrawable) {
            tex.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            bg.background = tex
        } else {
            bg.setBackgroundColor(0xFFE8E8E8.toInt())
        }
        root.addView(bg, RelativeLayout.LayoutParams(-1, -1))

        screen = FrameLayout(this)
        screen.setBackgroundColor(Color.BLACK)
        wp = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        overlay = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY }
        screen.addView(wp, FrameLayout.LayoutParams(-1, -1))
        screen.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        screen.pivotX = 0f
        screen.pivotY = 0f
        screen.setOnClickListener { setFull(!full) }
        root.addView(screen, RelativeLayout.LayoutParams(-1, -1))

        frame = ImageView(this)
        frame.scaleType = ImageView.ScaleType.FIT_XY
        frame.setImageDrawable(ThemeManager.from(this).getDrawable("app.wallpaper.device_frame"))
        frame.isClickable = false
        root.addView(frame, RelativeLayout.LayoutParams(d(FRAME_W), d(FRAME_H)))

        strip = LinearLayout(this)
        strip.orientation = LinearLayout.HORIZONTAL
        strip.setPadding(d(15), d(27), d(15), 0)
        hsv = HorizontalScrollView(this)
        hsv.isHorizontalScrollBarEnabled = false
        hsv.addView(strip)
        stripBox = FrameLayout(this)
        val sliderBg = ThemeManager.from(this).getDrawable("app.wallpaper.slider_bg")
        if (sliderBg != null) stripBox.background = sliderBg else stripBox.setBackgroundColor(0xFFFAFAFA.toInt())
        stripBox.addView(hsv, FrameLayout.LayoutParams(-1, -1))
        root.addView(stripBox, RelativeLayout.LayoutParams(-1, d(STRIP_H)).apply { addRule(RelativeLayout.ALIGN_PARENT_BOTTOM) })
        buildStrip()

        root.removeView(header)
        root.addView(header, RelativeLayout.LayoutParams(-1, -2).apply { addRule(RelativeLayout.ALIGN_PARENT_TOP) })
        root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or2, ob -> if (r - l != or2 - ol || b - t != ob - ot) place() }
        header.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
        select(index, false)
        // A11 hides the navigation bar on this page (systemUiVisibility 5894). On A16 that shows the native
        // "full screen" confirmation, so the gesture bar stays and the strip grows by its height; the status bar
        // is hidden in full screen only.
        window.insetsController?.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onInsets(l: Int, t: Int, r: Int, b: Int) {
        // the header keeps the status bar height while the status bar is hidden in full screen
        if (full && t == 0) header.setPadding(header.paddingLeft, statusTop, header.paddingRight, 0) else statusTop = t
        stripBox.layoutParams = (stripBox.layoutParams as RelativeLayout.LayoutParams).apply { height = d(STRIP_H) + b }
        stripBox.setPadding(0, 0, 0, b)
        place()
    }

    private var statusTop = 0

    private fun buildStrip() {
        val w = d(105)
        val h = d(227.5f)
        for ((i, u) in uris.withIndex()) {
            val cell = FrameLayout(this)
            val iv = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(0x14000000)
            }
            cell.addView(iv, FrameLayout.LayoutParams(-1, -1))
            val ck = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_XY
                setImageDrawable(ThemeManager.from(this@PreviewActivity).getDrawable("app.wallpaper.thumb_selected"))
                visibility = View.GONE
            }
            cell.addView(ck, FrameLayout.LayoutParams(-1, -1))
            checks.add(ck)
            cell.setOnClickListener { select(i, true) }
            strip.addView(cell, LinearLayout.LayoutParams(w, h).apply { rightMargin = d(14) })
            Images.load(this, iv, u, w, h)
        }
    }

    /** Frame centred between the title bar and the strip; the screen mock sits in its hole. */
    private fun place() {
        val rw = root.width
        val rh = root.height
        if (rw == 0 || rh == 0) return
        val top = header.bottom
        // A11 centres the frame between the title bar and a strip without navigation bar (it is hidden there)
        val bottom = rh - d(STRIP_H)
        val fw = d(FRAME_W)
        val fh = d(FRAME_H)
        val fx = (rw - fw) / 2
        val fy = top + maxOf(0, (bottom - top - fh) / 2)
        frame.layoutParams = (frame.layoutParams as RelativeLayout.LayoutParams).apply { leftMargin = fx; topMargin = fy; width = fw; height = fh }
        holeX = (fx + d((FRAME_W - HOLE_W) / 2)).toFloat()
        holeY = (fy + d(HOLE_TOP)).toFloat()
        holeW = d(HOLE_W).toFloat()
        holeH = d(HOLE_H).toFloat()
        apply(f)
    }

    private fun apply(t: Float) {
        f = t
        val rw = root.width.toFloat()
        val rh = root.height.toFloat()
        if (rw == 0f) return
        val sx = holeW / rw + (1f - holeW / rw) * t
        val sy = holeH / rh + (1f - holeH / rh) * t
        screen.scaleX = sx
        screen.scaleY = sy
        screen.translationX = holeX * (1 - t)
        screen.translationY = holeY * (1 - t)
        frame.alpha = 1 - t
        header.translationY = -(header.height + d(30)) * t
        stripBox.translationY = stripBox.height * t
    }

    /** A11 switch2FullPreview: 300 ms DecelerateInterpolator(1.5). */
    private fun setFull(on: Boolean) {
        if (on == full) return
        full = on
        window.insetsController?.let {
            if (on) it.hide(android.view.WindowInsets.Type.statusBars()) else it.show(android.view.WindowInsets.Type.statusBars())
        }
        fullAnim?.cancel()
        val a = ValueAnimator.ofFloat(f, if (on) 1f else 0f).setDuration(300)
        a.interpolator = DecelerateInterpolator(1.5f)
        a.addUpdateListener { apply(it.animatedValue as Float) }
        fullAnim = a
        a.start()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (full) setFull(false) else super.onBackPressed()
    }

    private fun select(i: Int, scroll: Boolean) {
        index = i
        for ((j, c) in checks.withIndex()) c.visibility = if (j == i) View.VISIBLE else View.GONE
        val uri = uris[i]
        loading = uri
        val rw = maxOf(1, resources.displayMetrics.widthPixels)
        val rh = maxOf(1, resources.displayMetrics.heightPixels)
        val app = applicationContext
        Images.async {
            val b = Images.decode(app, uri, rw, rh)
            runOnUiThread { if (loading == uri && b != null) show(b) }
        }
        strip.post {
            val cell = strip.getChildAt(i) ?: return@post
            val x = cell.left + cell.width / 2 - hsv.width / 2
            if (scroll) hsv.smoothScrollTo(x, 0) else hsv.scrollTo(x, 0)
        }
    }

    private fun show(b: Bitmap) {
        wp.setImageBitmap(b)
        val dark = Images.isDark(b)
        val key = if (type == C.TYPE_LOCK) {
            if (dark) "app.wallpaper.lock_overlay_dark" else "app.wallpaper.lock_overlay_light"
        } else {
            if (dark) "app.wallpaper.home_overlay_dark" else "app.wallpaper.home_overlay_light"
        }
        overlay.setImageDrawable(ThemeManager.from(this).getDrawable(key))
    }

    private fun onUse() {
        if (type == C.TYPE_LOCK && Actions.autoSwitchOn(this)) {
            AlertDialog.Builder(this)
                .setTitle(R.string.reminder)
                .setMessage(R.string.stop_auto_msg)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.ok) { _, _ ->
                    Actions.stopAutoSwitch(this)
                    doUse()
                }
                .show()
        } else {
            doUse()
        }
    }

    private fun doUse() {
        useBtn.isEnabled = false
        val uri = uris[index]
        val app = applicationContext
        val lock = type == C.TYPE_LOCK
        Images.async {
            val r = if (lock) Actions.applyLock(app, uri) else Actions.applyDesktop(app, uri)
            runOnUiThread {
                if (r != null) {
                    android.widget.Toast.makeText(app, if (lock) R.string.lock_set else R.string.desktop_set, android.widget.Toast.LENGTH_LONG).show()
                    setResult(RESULT_OK)
                    finish()
                } else {
                    useBtn.isEnabled = true
                    android.widget.Toast.makeText(app, R.string.set_failed, android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    companion object {
        // A11 lockscreen_preview_* dimens (R2 = DARWIN class), design px
        const val FRAME_W = 719f
        const val FRAME_H = 1604f
        const val HOLE_W = 627.5f
        const val HOLE_H = 1357f
        const val HOLE_TOP = 122f
        const val STRIP_H = 317.5f
    }
}
