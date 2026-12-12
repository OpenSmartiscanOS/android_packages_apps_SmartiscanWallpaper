package org.smartiscan.wallpaper

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import org.smartiscan.ui.widget.SmallButton

/**
 * The minimal crop page (user decision 5): the crop frame has the screen's aspect ratio, the picture moves and zooms
 * (pinch), no rotation. The result is a JPEG in our cache; PreviewActivity stores it when the user presses "Use".
 */
class CropActivity : BaseActivity() {
    private lateinit var view: CropView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        titleBar.setTitle(R.string.crop_title)
        val done = SmallButton(this).apply {
            buttonStyle = SmallButton.Style.HIGHLIGHT
            setText(R.string.crop_done)
        }
        titleBar.addRightView(done)
        view = CropView(this)
        setBody(view)
        val src = intent.data
        if (src == null) {
            fail()
            return
        }
        val bounds = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val sw = min(bounds.width(), bounds.height())
        val sh = max(bounds.width(), bounds.height())
        view.aspect = sw.toFloat() / sh
        Images.async {
            val bmp = try {
                contentResolver.openInputStream(src)?.use { it.readBytes() }?.let { bytes ->
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { d, info, _ ->
                        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val longest = max(info.size.width, info.size.height)
                        if (longest > MAX_SIDE) {
                            val s = MAX_SIDE.toFloat() / longest
                            d.setTargetSize(max(1, (info.size.width * s).toInt()), max(1, (info.size.height * s).toInt()))
                        }
                    }
                }
            } catch (e: Exception) {
                null
            }
            runOnUiThread { if (bmp == null) fail() else view.setImage(bmp) }
        }
        done.setOnClickListener {
            done.isEnabled = false
            val cache = cacheDir
            Images.async {
                val out = view.cropTo(sw, sh)?.let { save(cache, it) }
                runOnUiThread {
                    if (out == null) {
                        done.isEnabled = true
                        toast(R.string.crop_failed)
                    } else {
                        setResult(RESULT_OK, Intent().putExtra("output", Uri.fromFile(out).toString()))
                        finish()
                    }
                }
            }
        }
    }

    override fun onInsets(l: Int, t: Int, r: Int, b: Int) {
        view.setPadding(0, 0, 0, b)
    }

    private fun fail() {
        toast(R.string.crop_failed)
        finish()
    }

    private fun save(dir: File, b: Bitmap): File? = try {
        File(dir, "crop_${System.currentTimeMillis()}.jpg").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) } }
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val MAX_SIDE = 4096
    }
}

/** Picture under a fixed crop frame: drag and pinch, always covering the frame. */
class CropView(ctx: Context) : View(ctx) {
    var aspect = 0.5f // frame width / height
    private var bmp: Bitmap? = null
    private val m = Matrix()
    private val frame = RectF()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dim = Paint().apply { color = 0x99000000.toInt() }
    private val line = Paint().apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = ctx.d(3).toFloat() }
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false
    private val scaler = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val b = bmp ?: return true
            val cur = scaleOf()
            val s = (cur * d.scaleFactor).coerceIn(coverScale(b), coverScale(b) * MAX_ZOOM) / cur
            m.postScale(s, s, d.focusX, d.focusY)
            clamp()
            invalidate()
            return true
        }
    })

    init {
        setBackgroundColor(Color.BLACK)
    }

    fun setImage(b: Bitmap) {
        bmp = b
        layoutFrame()
        val s = coverScale(b)
        m.reset()
        m.postScale(s, s)
        m.postTranslate(frame.centerX() - b.width * s / 2, frame.centerY() - b.height * s / 2)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        layoutFrame()
        bmp?.let { setImage(it) }
    }

    override fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        val changed = bottom != paddingBottom
        super.setPadding(left, top, right, bottom)
        if (changed && width > 0) {
            layoutFrame()
            bmp?.let { setImage(it) }
        }
    }

    private fun layoutFrame() {
        val margin = context.d(30).toFloat()
        var fw = width - 2 * margin
        val h = height - paddingBottom
        var fh = fw / aspect
        if (fh > h - 2 * margin) {
            fh = h - 2 * margin
            fw = fh * aspect
        }
        if (fw <= 0 || fh <= 0) return
        frame.set((width - fw) / 2, (h - fh) / 2, (width + fw) / 2, (h + fh) / 2)
    }

    private fun coverScale(b: Bitmap) = max(frame.width() / b.width, frame.height() / b.height)

    private fun scaleOf(): Float {
        val v = FloatArray(9)
        m.getValues(v)
        return v[Matrix.MSCALE_X]
    }

    private fun clamp() {
        val b = bmp ?: return
        val r = RectF(0f, 0f, b.width.toFloat(), b.height.toFloat())
        m.mapRect(r)
        var dx = 0f
        var dy = 0f
        if (r.left > frame.left) dx = frame.left - r.left else if (r.right < frame.right) dx = frame.right - r.right
        if (r.top > frame.top) dy = frame.top - r.top else if (r.bottom < frame.bottom) dy = frame.bottom - r.bottom
        m.postTranslate(dx, dy)
    }

    override fun onDraw(c: Canvas) {
        val b = bmp ?: return
        c.drawBitmap(b, m, paint)
        c.drawRect(0f, 0f, width.toFloat(), frame.top, dim)
        c.drawRect(0f, frame.bottom, width.toFloat(), height.toFloat(), dim)
        c.drawRect(0f, frame.top, frame.left, frame.bottom, dim)
        c.drawRect(frame.right, frame.top, width.toFloat(), frame.bottom, dim)
        c.drawRect(frame, line)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (bmp == null) return false
        scaler.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x
                lastY = e.y
                dragging = true
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                // restart the drag from the remaining pointers' centroid
                dragging = false
                if (e.actionMasked == MotionEvent.ACTION_POINTER_UP && e.pointerCount == 2) {
                    val keep = if (e.actionIndex == 0) 1 else 0
                    lastX = e.getX(keep)
                    lastY = e.getY(keep)
                    dragging = true
                }
            }
            MotionEvent.ACTION_MOVE -> if (dragging && e.pointerCount == 1 && !scaler.isInProgress) {
                m.postTranslate(e.x - lastX, e.y - lastY)
                clamp()
                lastX = e.x
                lastY = e.y
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = false
        }
        return true
    }

    /** The part under the frame, [w] x [h] px. */
    fun cropTo(w: Int, h: Int): Bitmap? {
        val b = bmp ?: return null
        if (frame.width() <= 0) return null
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val k = w / frame.width()
        c.scale(k, k)
        c.translate(-frame.left, -frame.top)
        c.drawBitmap(b, m, paint)
        return out
    }

    companion object {
        private const val MAX_ZOOM = 6f
    }
}
