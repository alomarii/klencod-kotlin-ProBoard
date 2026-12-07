package com.alikhwa.proboard

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

object Icons {
    const val DEL = 1
    const val SHIFT = 2
    const val SHIFT_ON = 3
    const val CAPS = 4
    const val ENTER = 5
    const val EMOJI = 6
    const val MIC = 7
    const val GEAR = 8
    const val CLIP = 9
    const val PALETTE = 10
    const val ONE_HAND = 11
    const val MORE = 12
    const val ARROW_L = 13
    const val ARROW_R = 14

    private val path = Path()
    private val rf = RectF()

    fun draw(c: Canvas, t: Int, cx: Float, cy: Float, r: Float, p: Paint, mirror: Boolean = false) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = r * 0.16f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        path.reset()
        when (t) {
            DEL -> {
                path.moveTo(cx - r, cy); path.lineTo(cx - r * 0.45f, cy - r * 0.7f)
                path.lineTo(cx + r, cy - r * 0.7f); path.lineTo(cx + r, cy + r * 0.7f)
                path.lineTo(cx - r * 0.45f, cy + r * 0.7f); path.close()
                c.drawPath(path, p)
                val a = r * 0.28f
                val mx = cx + r * 0.18f
                c.drawLine(mx - a, cy - a, mx + a, cy + a, p)
                c.drawLine(mx - a, cy + a, mx + a, cy - a, p)
            }
            SHIFT, SHIFT_ON, CAPS -> {
                path.moveTo(cx, cy - r * 0.9f); path.lineTo(cx - r * 0.85f, cy)
                path.lineTo(cx - r * 0.4f, cy); path.lineTo(cx - r * 0.4f, cy + r * 0.7f)
                path.lineTo(cx + r * 0.4f, cy + r * 0.7f); path.lineTo(cx + r * 0.4f, cy)
                path.lineTo(cx + r * 0.85f, cy); path.close()
                if (t != SHIFT) p.style = Paint.Style.FILL_AND_STROKE
                c.drawPath(path, p)
                if (t == CAPS) {
                    p.style = Paint.Style.STROKE
                    c.drawLine(cx - r * 0.4f, cy + r * 0.98f, cx + r * 0.4f, cy + r * 0.98f, p)
                }
            }
            ENTER -> {
                val s = if (mirror) -1f else 1f
                path.moveTo(cx - s * r, cy - r * 0.7f); path.lineTo(cx - s * r, cy + r * 0.3f)
                path.lineTo(cx + s * r * 0.9f, cy + r * 0.3f)
                path.moveTo(cx + s * r * 0.4f, cy - r * 0.2f); path.lineTo(cx + s * r * 0.9f, cy + r * 0.3f)
                path.lineTo(cx + s * r * 0.4f, cy + r * 0.8f)
                c.drawPath(path, p)
            }
            EMOJI -> {
                c.drawCircle(cx, cy, r, p)
                p.style = Paint.Style.FILL
                c.drawCircle(cx - r * 0.35f, cy - r * 0.25f, r * 0.1f, p)
                c.drawCircle(cx + r * 0.35f, cy - r * 0.25f, r * 0.1f, p)
                p.style = Paint.Style.STROKE
                rf.set(cx - r * 0.55f, cy - r * 0.5f, cx + r * 0.55f, cy + r * 0.55f)
                c.drawArc(rf, 20f, 140f, false, p)
            }
            MIC -> {
                rf.set(cx - r * 0.32f, cy - r, cx + r * 0.32f, cy + r * 0.25f)
                c.drawRoundRect(rf, r * 0.32f, r * 0.32f, p)
                rf.set(cx - r * 0.6f, cy - r * 0.45f, cx + r * 0.6f, cy + r * 0.55f)
                c.drawArc(rf, 0f, 180f, false, p)
                c.drawLine(cx, cy + r * 0.55f, cx, cy + r * 0.95f, p)
                c.drawLine(cx - r * 0.3f, cy + r * 0.95f, cx + r * 0.3f, cy + r * 0.95f, p)
            }
            GEAR -> {
                c.drawCircle(cx, cy, r * 0.3f, p)
                c.drawCircle(cx, cy, r * 0.62f, p)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val cs = cos(a).toFloat()
                    val sn = sin(a).toFloat()
                    c.drawLine(cx + cs * r * 0.62f, cy + sn * r * 0.62f, cx + cs * r * 0.95f, cy + sn * r * 0.95f, p)
                }
            }
            CLIP -> {
                rf.set(cx - r * 0.7f, cy - r * 0.75f, cx + r * 0.7f, cy + r)
                c.drawRoundRect(rf, r * 0.15f, r * 0.15f, p)
                rf.set(cx - r * 0.35f, cy - r, cx + r * 0.35f, cy - r * 0.5f)
                c.drawRoundRect(rf, r * 0.12f, r * 0.12f, p)
                c.drawLine(cx - r * 0.4f, cy, cx + r * 0.4f, cy, p)
                c.drawLine(cx - r * 0.4f, cy + r * 0.4f, cx + r * 0.2f, cy + r * 0.4f, p)
            }
            PALETTE -> {
                c.drawCircle(cx, cy, r, p)
                p.style = Paint.Style.FILL
                c.drawCircle(cx - r * 0.35f, cy - r * 0.2f, r * 0.12f, p)
                c.drawCircle(cx, cy - r * 0.5f, r * 0.12f, p)
                c.drawCircle(cx + r * 0.38f, cy - r * 0.15f, r * 0.12f, p)
                c.drawCircle(cx + r * 0.1f, cy + r * 0.35f, r * 0.12f, p)
            }
            ONE_HAND -> {
                rf.set(cx - r * 0.55f, cy - r * 0.9f, cx + r * 0.55f, cy + r * 0.9f)
                c.drawRoundRect(rf, r * 0.2f, r * 0.2f, p)
                c.drawLine(cx - r * 0.25f, cy, cx + r * 0.25f, cy, p)
                c.drawLine(cx - r * 0.25f, cy, cx - r * 0.05f, cy - r * 0.2f, p)
                c.drawLine(cx - r * 0.25f, cy, cx - r * 0.05f, cy + r * 0.2f, p)
            }
            MORE -> {
                p.style = Paint.Style.FILL
                for (i in -1..1) c.drawCircle(cx + i * r * 0.6f, cy, r * 0.13f, p)
            }
            ARROW_L, ARROW_R -> {
                val s = if (t == ARROW_L) -1f else 1f
                c.drawLine(cx - s * r * 0.6f, cy, cx + s * r * 0.6f, cy, p)
                c.drawLine(cx + s * r * 0.6f, cy, cx + s * r * 0.2f, cy - r * 0.4f, p)
                c.drawLine(cx + s * r * 0.6f, cy, cx + s * r * 0.2f, cy + r * 0.4f, p)
                c.drawLine(cx - s * r * 0.85f, cy - r * 0.6f, cx - s * r * 0.85f, cy + r * 0.6f, p)
            }
        }
    }
}
