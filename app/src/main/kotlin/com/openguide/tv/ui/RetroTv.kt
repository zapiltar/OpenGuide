package com.openguide.tv.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.random.Random

/**
 * An old wooden TV set drawn around a 4:3 picture: a cabinet with a dark bezel, knobs and a speaker
 * grille, and scanlines, darker corners and a glint of glass over the screen. The screen itself is left
 * see-through, and the video is placed under it at [screen].
 */
class RetroTvView(ctx: Context) : View(ctx) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    init {
        // It never changes while it's up, so draw it once and keep it.
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val g = geometry(w, h)
        val layer = canvas.saveLayer(0f, 0f, w, h, null)

        // The room behind the set.
        fill.shader = RadialGradient(w / 2, h / 2, maxOf(w, h) * 0.7f, Color.rgb(38, 28, 22), Color.rgb(8, 6, 5), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, fill)

        // The wooden cabinet, with a little grain.
        val cabinetPath = Path().apply { addRoundRect(g.cabinet, g.cabinetRadius, g.cabinetRadius, Path.Direction.CW) }
        fill.shader = LinearGradient(0f, g.cabinet.top, 0f, g.cabinet.bottom, Color.rgb(112, 72, 42), Color.rgb(70, 43, 24), Shader.TileMode.CLAMP)
        canvas.drawPath(cabinetPath, fill)
        fill.shader = null
        canvas.save()
        canvas.clipPath(cabinetPath)
        val random = Random(7)
        val grain = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        var y = g.cabinet.top
        while (y < g.cabinet.bottom) {
            grain.color = if (random.nextBoolean()) Color.argb(34, 255, 220, 170) else Color.argb(40, 30, 15, 5)
            grain.strokeWidth = h * (0.002f + random.nextFloat() * 0.004f)
            val wave = h * 0.006f * (random.nextFloat() - 0.5f)
            val path = Path().apply {
                moveTo(g.cabinet.left, y)
                cubicTo(g.cabinet.left + g.cabinet.width() * 0.33f, y + wave, g.cabinet.left + g.cabinet.width() * 0.66f, y - wave, g.cabinet.right, y)
            }
            canvas.drawPath(path, grain)
            y += h * (0.008f + random.nextFloat() * 0.014f)
        }
        canvas.restore()
        // A soft edge so the cabinet looks rounded.
        grain.color = Color.argb(90, 0, 0, 0)
        grain.strokeWidth = h * 0.008f
        canvas.drawRoundRect(g.cabinet, g.cabinetRadius, g.cabinetRadius, grain)

        // The bezel around the tube.
        fill.shader = LinearGradient(0f, g.bezel.top, 0f, g.bezel.bottom, Color.rgb(40, 38, 36), Color.rgb(14, 13, 12), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(g.bezel, g.bezelRadius, g.bezelRadius, fill)
        fill.shader = null

        // The control panel: two knobs and a speaker grille.
        fill.color = Color.rgb(34, 26, 20)
        canvas.drawRoundRect(g.panel, h * 0.015f, h * 0.015f, fill)
        val knobR = g.panel.width() * 0.26f
        for (i in 0 until 2) {
            val cx = g.panel.centerX()
            val cy = g.panel.top + g.panel.height() * (0.17f + i * 0.25f)
            fill.shader = RadialGradient(cx - knobR * 0.3f, cy - knobR * 0.3f, knobR * 1.4f, Color.rgb(225, 222, 214), Color.rgb(90, 88, 84), Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, knobR, fill)
            fill.shader = null
            fill.color = Color.rgb(40, 38, 36)
            canvas.drawRect(cx - knobR * 0.08f, cy - knobR * 0.85f, cx + knobR * 0.08f, cy - knobR * 0.2f, fill)
        }
        fill.color = Color.rgb(16, 12, 10)
        val slotTop = g.panel.top + g.panel.height() * 0.58f
        val slotGap = g.panel.height() * 0.045f
        for (i in 0 until 8) {
            val sy = slotTop + i * slotGap
            canvas.drawRoundRect(g.panel.left + g.panel.width() * 0.15f, sy, g.panel.right - g.panel.width() * 0.15f, sy + slotGap * 0.45f,
                slotGap * 0.2f, slotGap * 0.2f, fill)
        }

        // Cut the screen out, so the video underneath shows through.
        canvas.drawRoundRect(g.screen, g.screenRadius, g.screenRadius, clear)
        canvas.restoreToCount(layer)

        // Over the picture: scanlines, darker corners and the glass.
        val screenPath = Path().apply { addRoundRect(g.screen, g.screenRadius, g.screenRadius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(screenPath)
        fill.shader = null
        fill.color = Color.argb(70, 0, 0, 0)
        val period = maxOf(3f, h / 360f)
        var line = g.screen.top
        while (line < g.screen.bottom) {
            canvas.drawRect(g.screen.left, line, g.screen.right, line + period / 3f, fill)
            line += period
        }
        val radius = maxOf(g.screen.width(), g.screen.height()) * 0.72f
        fill.shader = RadialGradient(g.screen.centerX(), g.screen.centerY(), radius,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(150, 0, 0, 0)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(g.screen, fill)
        fill.shader = LinearGradient(g.screen.left, g.screen.top, g.screen.centerX(), g.screen.centerY(),
            Color.argb(34, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(g.screen, fill)
        fill.shader = null
        canvas.restore()
    }

    class Geometry(
        val cabinet: RectF, val cabinetRadius: Float,
        val bezel: RectF, val bezelRadius: Float,
        val screen: RectF, val screenRadius: Float,
        val panel: RectF,
    )

    companion object {
        /** Where everything goes on a [w] by [h] screen. The tube is 4:3 and 70% of the height. */
        fun geometry(w: Float, h: Float): Geometry {
            val screenH = h * 0.70f
            val screenW = screenH * 4f / 3f
            val border = h * 0.045f
            val wood = h * 0.06f
            val panelW = h * 0.26f
            val cabinetW = wood + border + screenW + border + wood * 0.6f + panelW + wood * 0.6f
            val cabinetH = wood + border + screenH + border + wood * 1.3f
            val left = (w - cabinetW) / 2
            val top = (h - cabinetH) / 2
            val cabinet = RectF(left, top, left + cabinetW, top + cabinetH)
            val bezel = RectF(left + wood, top + wood, left + wood + border * 2 + screenW, top + wood + border * 2 + screenH)
            val screen = RectF(bezel.left + border, bezel.top + border, bezel.right - border, bezel.bottom - border)
            val panel = RectF(bezel.right + wood * 0.6f, bezel.top, cabinet.right - wood * 0.6f, bezel.bottom)
            return Geometry(cabinet, h * 0.035f, bezel, h * 0.03f, screen, screenH * 0.07f, panel)
        }
    }
}
