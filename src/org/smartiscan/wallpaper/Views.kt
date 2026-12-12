package org.smartiscan.wallpaper

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.smartiscan.sdk.theme.ThemeManager
import org.smartiscan.ui.Design
import org.smartiscan.ui.Fonts

/** Design pixels (1080 canvas) to device pixels. */
fun Context.d(x: Float): Int = Design.px(this, x)
fun Context.d(x: Int): Int = Design.px(this, x.toFloat())

fun Context.themeDrawable(key: String): Drawable? = ThemeManager.from(this).getDrawable(key)

fun TextView.designSize(designPx: Float) = setTextSize(TypedValue.COMPLEX_UNIT_PX, Design.textPx(context, designPx))

/** A rounded group background with its shadow around it (A11 ShadowDrawable): the shadow is outset by its own padding. */
class GroupBackground(private val shadow: Drawable?, private val bg: Drawable?) : Drawable(), Drawable.Callback {
    private val inset = Rect()

    init {
        shadow?.getPadding(inset)
        shadow?.callback = this
        bg?.callback = this
    }

    override fun onBoundsChange(b: Rect) {
        bg?.bounds = b
        shadow?.setBounds(b.left - inset.left, b.top - inset.top, b.right + inset.right, b.bottom + inset.bottom)
    }

    override fun getPadding(padding: Rect): Boolean {
        if (bg?.getPadding(padding) != true) padding.set(0, 0, 0, 0)
        return true
    }

    override fun isStateful() = (bg?.isStateful ?: false) || (shadow?.isStateful ?: false)
    override fun onStateChange(state: IntArray): Boolean {
        var c = bg?.setState(state) ?: false
        c = (shadow?.setState(state) ?: false) || c
        return c
    }

    override fun draw(canvas: Canvas) {
        shadow?.draw(canvas)
        bg?.draw(canvas)
    }

    override fun isProjected() = true
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
    override fun invalidateDrawable(who: Drawable) = invalidateSelf()
    override fun scheduleDrawable(who: Drawable, what: Runnable, whenMs: Long) = scheduleSelf(what, whenMs)
    override fun unscheduleDrawable(who: Drawable, what: Runnable) = unscheduleSelf(what)
}

fun Context.groupBackground(pos: String): Drawable = GroupBackground(themeDrawable("widget.list.shadow.$pos"), themeDrawable("widget.list.bg.$pos"))

/**
 * A settings item with a thumbnail on the left, a title, a summary of up to 3 lines and an arrow
 * (A11 SettingItemTextVertical, wallpaper_settings_item_height 305).
 */
class ThumbItem(ctx: Context) : FrameLayout(ctx) {
    val thumb = ImageView(ctx)
    val frame = ImageView(ctx)
    val titleView = TextView(ctx)
    val summaryView = TextView(ctx)
    private val arrow = ImageView(ctx)

    init {
        isClickable = true
        minimumHeight = ctx.d(ITEM_HEIGHT)
        background = ctx.groupBackground("single")
        clipChildren = false
        clipToPadding = false

        // A11 iconFrame thumbnail_bg, stretched around the thumbnail (10 px each side, measured on the A11 screenshot)
        frame.scaleType = ImageView.ScaleType.FIT_XY
        addView(frame, LayoutParams(ctx.d(FRAME_W), ctx.d(FRAME_H), Gravity.CENTER_VERTICAL or Gravity.START).apply { leftMargin = ctx.d(FRAME_LEFT) })
        thumb.scaleType = ImageView.ScaleType.CENTER_CROP
        addView(thumb, LayoutParams(ctx.d(THUMB_W), ctx.d(THUMB_H), Gravity.CENTER_VERTICAL or Gravity.START).apply { leftMargin = ctx.d(THUMB_LEFT) })

        val texts = LinearLayout(ctx)
        texts.orientation = LinearLayout.VERTICAL
        texts.gravity = Gravity.CENTER_VERTICAL
        titleView.designSize(42.5f)
        titleView.typeface = Fonts.typeface(ctx, Fonts.WEIGHT_REGULAR)
        titleView.setTextColor(0xCC000000.toInt())
        titleView.maxLines = 1
        titleView.ellipsize = TextUtils.TruncateAt.END
        summaryView.designSize(33.75f)
        summaryView.typeface = Fonts.typeface(ctx, Fonts.WEIGHT_REGULAR)
        summaryView.setTextColor(0x80000000.toInt())
        summaryView.maxLines = 3
        summaryView.ellipsize = TextUtils.TruncateAt.END
        summaryView.setLineSpacing(0f, 0.9f)
        texts.addView(titleView, LinearLayout.LayoutParams(-2, -2))
        texts.addView(summaryView, LinearLayout.LayoutParams(-2, -2).apply { topMargin = ctx.d(5) })
        addView(texts, LayoutParams(-1, -2, Gravity.CENTER_VERTICAL).apply {
            leftMargin = ctx.d(TEXT_LEFT)
            rightMargin = ctx.d(TEXT_RIGHT)
        })

        arrow.setImageDrawable(ctx.themeDrawable("widget.list.arrow"))
        addView(arrow, LayoutParams(-2, -2, Gravity.CENTER_VERTICAL or Gravity.END).apply { rightMargin = ctx.d(12) })

        val tf = ThemeManager.from(ctx)
        frame.setImageDrawable(tf.getDrawable("app.wallpaper.thumb_frame"))
    }

    fun setTexts(title: CharSequence, summary: CharSequence?) {
        titleView.text = title
        summaryView.text = summary
        summaryView.visibility = if (summary.isNullOrEmpty()) GONE else VISIBLE
    }

    companion object {
        const val ITEM_HEIGHT = 305
        const val THUMB_W = 132.5f
        const val THUMB_H = 170f
        const val THUMB_LEFT = 56f
        const val FRAME_W = 152f
        const val FRAME_H = 190f
        const val FRAME_LEFT = 46f
        const val TEXT_LEFT = 230f
        const val TEXT_RIGHT = 164f
    }
}

/** The small grey text under a switch (A11 TipsView): 13.5sp, 50% black, 30dp side padding. */
class TipView(ctx: Context, text: CharSequence) : TextView(ctx) {
    init {
        this.text = text
        designSize(33.75f)
        typeface = Fonts.typeface(ctx, Fonts.WEIGHT_REGULAR)
        setTextColor(0x80000000.toInt())
        gravity = Gravity.CENTER
        setPadding(ctx.d(75), ctx.d(15), ctx.d(75), ctx.d(30))
    }
}

fun Context.spacer(designPx: Int): View = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, d(designPx)) }

/** A grid cell: a picture (centerCrop) with a placeholder colour, a pressed shade and an optional centre mark. */
class WallCell(ctx: Context) : FrameLayout(ctx) {
    val image = ImageView(ctx)
    private val mark = ImageView(ctx)
    private val shade = View(ctx)

    init {
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        image.setBackgroundColor(0x14000000)
        addView(image, LayoutParams(-1, -1))
        shade.setBackgroundColor(0x19000000)
        shade.visibility = GONE
        addView(shade, LayoutParams(-1, -1))
        mark.visibility = GONE
        addView(mark, LayoutParams(-2, -2, Gravity.CENTER))
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        shade.visibility = if (pressed) VISIBLE else GONE
    }

    /** [fill]: a nine-patch stretched over the whole cell (A11 photo_selected: a white veil with the check in the middle). */
    fun setMark(d: Drawable?, fill: Boolean = false) {
        mark.setImageDrawable(null)
        mark.background = null
        if (fill) mark.background = d else mark.setImageDrawable(d)
        mark.layoutParams = LayoutParams(if (fill) -1 else -2, if (fill) -1 else -2, Gravity.CENTER)
        mark.visibility = if (d == null) GONE else VISIBLE
    }
}

fun placeholder() = ColorDrawable(0x14000000)

fun View.lp(w: Int, h: Int) = ViewGroup.LayoutParams(w, h)

val BOLD: Typeface get() = Typeface.DEFAULT_BOLD
