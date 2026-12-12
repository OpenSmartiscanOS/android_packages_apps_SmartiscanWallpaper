package org.smartiscan.wallpaper

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.smartiscan.sdk.theme.ThemeManager
import org.smartiscan.ui.Fonts
import org.smartiscan.ui.widget.ListItem
import org.smartiscan.ui.widget.ListItemCheck
import org.smartiscan.ui.widget.ListItemSwitch

/**
 * "Lockscreen Wallpaper" / "Launcher Wallpaper" (A11 ChooseWallpaperTypeFragment): built-in, previous wallpapers,
 * four-finger switch, auto switch with its interval list; for the desktop the blur switch. Online wallpapers are hidden.
 */
class TypeActivity : BaseActivity() {
    private var lock = true
    private lateinit var scroll: ScrollView
    private lateinit var col: LinearLayout
    private var freqBox: LinearLayout? = null
    private var autoItem: ListItemSwitch? = null
    private val freqRows = ArrayList<ListItemCheck>()
    private var anim: ValueAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lock = intent.action != C.ACTION_DESKTOP
        titleBar.setTitle(if (lock) R.string.lock_title else R.string.desktop_title)
        val cr = contentResolver
        col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, d(36), 0, d(36))
        col.clipChildren = false
        col.clipToPadding = false

        val builtin = ThumbItem(this)
        builtin.setTexts(getString(R.string.builtin_title), getString(if (lock) R.string.builtin_sub_lock else R.string.builtin_sub_desktop))
        ThemeManager.from(this).getDrawable("app.wallpaper.thumb_classic")?.let { builtin.thumb.setImageDrawable(it) }
        builtin.setOnClickListener { sub(BuiltinActivity::class.java) }
        add(builtin, 30)
        col.addView(spacer(36))

        val hist = ThumbItem(this)
        hist.setTexts(getString(R.string.history_title), getString(if (lock) R.string.history_sub_lock else R.string.history_sub_desktop))
        ThemeManager.from(this).getDrawable("app.wallpaper.thumb_customize")?.let { hist.thumb.setImageDrawable(it) }
        hist.setOnClickListener { sub(HistoryActivity::class.java) }
        add(hist, 30)
        col.addView(spacer(36))

        if (lock) {
            val four = switchItem(R.string.four_finger, Settings.Secure.getInt(cr, C.KEY_FOUR_FINGER, 1) == 1) {
                Settings.Secure.putInt(cr, C.KEY_FOUR_FINGER, if (it) 1 else 0)
            }
            add(four, 30)
            add(TipView(this, getString(R.string.four_finger_tip)), 0)
            val auto = switchItem(R.string.auto_switch, Settings.Secure.getInt(cr, C.KEY_AUTO, 0) == 1) {
                Settings.Secure.putInt(cr, C.KEY_AUTO, if (it) 1 else 0)
                updateFrequency(true)
            }
            autoItem = auto
            add(auto, 30)
            add(TipView(this, getString(R.string.auto_switch_tip)), 0)
            buildFrequency()
        } else {
            val blur = switchItem(R.string.blur, Settings.Secure.getInt(cr, C.KEY_BLUR, 1) == 1) {
                Settings.Secure.putInt(cr, C.KEY_BLUR, if (it) 1 else 0)
            }
            add(blur, 30)
        }
        scroll = ScrollView(this)
        scroll.clipChildren = false
        scroll.clipToPadding = false
        scroll.overScrollMode = View.OVER_SCROLL_ALWAYS
        scroll.addView(col)
        setBody(scroll)
        updateFrequency(false)
    }

    private fun add(v: View, side: Int) {
        col.addView(v, LinearLayout.LayoutParams(-1, -2).apply { leftMargin = d(side); rightMargin = d(side) })
    }

    private fun sub(cls: Class<*>) = startActivity(Intent(this, cls).putExtra("type", if (lock) C.TYPE_LOCK else C.TYPE_DESKTOP))

    private fun switchItem(title: Int, on: Boolean, change: (Boolean) -> Unit): ListItemSwitch =
        ListItemSwitch(this).apply {
            setTitle(title)
            groupPosition = ListItem.GroupPosition.SINGLE
            isChecked = on
            setOnCheckedChangeListener { _, c -> change(c) }
        }

    private fun buildFrequency() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.clipChildren = false
        val title = TextView(this)
        title.setText(R.string.freq_title)
        // A11 SettingItemTitleStyle
        title.designSize(33.75f)
        title.typeface = Fonts.typeface(this, Fonts.WEIGHT_MEDIUM)
        title.setTextColor(0x99000000.toInt())
        title.gravity = Gravity.CENTER_VERTICAL
        box.addView(title, LinearLayout.LayoutParams(-2, d(46)).apply { leftMargin = d(42.5f); topMargin = d(36); bottomMargin = d(9) })
        val names = intArrayOf(R.string.freq_0, R.string.freq_15, R.string.freq_30, R.string.freq_60, R.string.freq_120, R.string.freq_240, R.string.freq_480, R.string.freq_1440)
        val cur = Settings.Secure.getInt(contentResolver, C.KEY_AUTO_MINUTES, 0)
        for ((i, m) in C.FREQUENCIES.withIndex()) {
            val row = ListItemCheck(this)
            row.setTitle(names[i])
            row.groupPosition = when (i) {
                0 -> ListItem.GroupPosition.TOP
                C.FREQUENCIES.size - 1 -> ListItem.GroupPosition.BOTTOM
                else -> ListItem.GroupPosition.MIDDLE
            }
            row.isChecked = m == cur
            row.setOnClickListener {
                Settings.Secure.putInt(contentResolver, C.KEY_AUTO_MINUTES, m)
                for ((j, r) in freqRows.withIndex()) r.isChecked = j == i
            }
            freqRows.add(row)
            box.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
        freqBox = box
        col.addView(box, LinearLayout.LayoutParams(-1, -2).apply { leftMargin = d(32.5f); rightMargin = d(32.5f) })
    }

    /** A11 updateFrequency: alpha 0..1 and the height growing over 300 ms; the scroll follows the growth. */
    private fun updateFrequency(animate: Boolean) {
        val box = freqBox ?: return
        val on = autoItem?.isChecked == true
        anim?.cancel()
        if (!animate) {
            box.visibility = if (on) View.VISIBLE else View.GONE
            return
        }
        box.measure(View.MeasureSpec.makeMeasureSpec(col.width - d(65), View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        val full = box.measuredHeight
        val switchTop = (autoItem?.top ?: 0) - d(36)
        box.visibility = View.VISIBLE
        val a = ValueAnimator.ofFloat(if (on) 0f else 1f, if (on) 1f else 0f).setDuration(300)
        a.interpolator = AccelerateDecelerateInterpolator()
        val startScroll = scroll.scrollY
        a.addUpdateListener {
            val f = it.animatedValue as Float
            val h = (full * f).toInt()
            box.alpha = f
            box.layoutParams = box.layoutParams.apply { height = h }
            // A11: the scroll follows the growth until the switch row reaches the title bar
            if (on) scroll.post { scroll.scrollTo(0, minOf(switchTop, startScroll + h).coerceAtLeast(startScroll)) }
        }
        a.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                box.layoutParams = box.layoutParams.apply { height = -2 }
                box.alpha = 1f
                box.visibility = if (on) View.VISIBLE else View.GONE
            }
        })
        anim = a
        a.start()
    }
}
