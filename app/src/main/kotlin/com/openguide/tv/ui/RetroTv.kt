package com.openguide.tv.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import com.openguide.tv.R

/**
 * An old TV set around a 4:3 picture: a photo of the set, whose screen is see-through, fitted to the
 * screen, with scanlines, darker corners and a glint of glass over the picture. The video goes under it
 * at [Style.screenOn].
 */
class RetroTvView(ctx: Context) : View(ctx) {
    /**
     * A TV set. [screen] is where the picture shows through, in the photo's pixels, out to where its
     * dark rim fades.
     */
    enum class Style(val id: String, val label: String, val drawable: Int, val width: Int, val height: Int, val screen: Rect) {
        WOOD("wood", "Wood console", R.drawable.retro_tv_wood, 690, 431, Rect(100, 56, 494, 351)),
        BLACK("black", "Black set", R.drawable.retro_tv_black, 1920, 1080, Rect(299, 36, 1625, 1044));

        /** Where the photo goes on a [w] by [h] screen: as big as fits, in the middle. */
        fun placeOn(w: Float, h: Float): RectF {
            val scale = minOf(w / width, h / height)
            val left = (w - width * scale) / 2
            val top = (h - height * scale) / 2
            return RectF(left, top, left + width * scale, top + height * scale)
        }

        /** Where the picture shows through, on a [w] by [h] screen. */
        fun screenOn(w: Float, h: Float): RectF {
            val at = placeOn(w, h)
            val scale = at.width() / width
            return RectF(at.left + screen.left * scale, at.top + screen.top * scale, at.left + screen.right * scale, at.top + screen.bottom * scale)
        }

        companion object {
            fun of(id: String?) = entries.firstOrNull { it.id == id }
        }
    }

    var style: Style = Style.WOOD
        set(v) {
            if (field == v && bitmap != null) return
            field = v
            bitmap = null
            invalidate()
        }
    private var bitmap: Bitmap? = null
    private val photo = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        // It never changes while it's up, so draw it once and keep it.
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val bmp = bitmap ?: BitmapFactory.decodeResource(resources, style.drawable).also { bitmap = it }
        val at = style.placeOn(w, h)
        val screen = style.screenOn(w, h)

        // Black where the photo doesn't reach, around the see-through screen.
        fill.shader = null
        fill.color = Color.BLACK
        canvas.drawRect(0f, 0f, w, at.top, fill)
        canvas.drawRect(0f, at.bottom, w, h, fill)
        canvas.drawRect(0f, at.top, at.left, at.bottom, fill)
        canvas.drawRect(at.right, at.top, w, at.bottom, fill)

        // Over the picture: scanlines, darker corners and the glass, under the set's own rim.
        val radius = screen.height() * 0.06f
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(screen, radius, radius, Path.Direction.CW) })
        fill.color = Color.argb(70, 0, 0, 0)
        val period = maxOf(3f, h / 360f)
        var line = screen.top
        while (line < screen.bottom) {
            canvas.drawRect(screen.left, line, screen.right, line + period / 3f, fill)
            line += period
        }
        fill.shader = RadialGradient(screen.centerX(), screen.centerY(), maxOf(screen.width(), screen.height()) * 0.72f,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(130, 0, 0, 0)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(screen, fill)
        fill.shader = LinearGradient(screen.left, screen.top, screen.centerX(), screen.centerY(),
            Color.argb(30, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(screen, fill)
        fill.shader = null
        canvas.restore()

        canvas.drawBitmap(bmp, null, at, photo)
    }
}
