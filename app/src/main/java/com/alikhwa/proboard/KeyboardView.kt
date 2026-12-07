package com.alikhwa.proboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.util.SparseArray
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Draws a glyph with a halo around the LETTER only (not the key). */
object GlowText {
    fun draw(
        c: Canvas, p: Paint, s: String, cx: Float, baseY: Float, size: Float,
        color: Int, glow: Int, level: Float, radius: Float, intensity: Float
    ) {
        p.textSize = size
        p.textAlign = Paint.Align.CENTER
        val lv = (level * intensity).coerceIn(0f, 1f)
        if (lv > 0.02f) {
            p.style = Paint.Style.STROKE
            p.strokeJoin = Paint.Join.ROUND
            p.strokeCap = Paint.Cap.ROUND
            val steps = 6
            for (i in steps downTo 1) {
                val f = i / steps.toFloat()
                p.strokeWidth = radius * 2f * f + size * 0.04f
                p.color = ColorUtils.setAlphaComponent(glow, (255 * lv * 0.16f * (1.1f - f * 0.3f)).toInt().coerceIn(0, 255))
                c.drawText(s, cx, baseY, p)
            }
            p.strokeWidth = size * 0.07f
            p.color = ColorUtils.setAlphaComponent(glow, (255 * lv * 0.55f).toInt().coerceIn(0, 255))
            c.drawText(s, cx, baseY, p)
        }
        p.style = Paint.Style.FILL
        p.color = ColorUtils.blendARGB(color, glow, lv * 0.8f)
        c.drawText(s, cx, baseY, p)
    }

    fun rainbow(now: Long): Int =
        Color.HSVToColor(floatArrayOf(((now / 6) % 360).toFloat(), 0.85f, 1f))
}

class KeyboardView(ctx: Context) : View(ctx) {

    interface Listener {
        fun onKeyPress(k: Key)
        fun onText(s: String)
        fun onCode(code: Int)
        fun onCursorMove(steps: Int)
        fun onLangSwitch()
    }

    var listener: Listener? = null
    var theme: KbTheme = Themes.all[0]
        set(v) { field = v; invalidate() }
    var rows: List<List<Key>> = emptyList()
    var shift = 0
        set(v) { field = v; invalidate() }
    var isArabic = true
    var spaceLabel = "العربية"

    private val d = ctx.resources.displayMetrics.density
    private var keyH = 54 * d
    private var gap = 4 * d
    private var radius = 10 * d
    private var textPx = 24 * d
    private var hintsOn = true
    private var borderOn = false
    private var glowOn = true
    private var glowIntensity = 0.85f
    private var glowRadius = 12 * d
    private var glowDur = 450
    private var idleGlow = false
    private var popupPrev = false
    private var longPressMs = 350
    private var bottomPad = 0f
    private var spaceSwipe = true

    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textP = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val hintP = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT }
    private val iconP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val tri = Path()
    private var animating = false

    private class P(var key: Key, val sx: Float, val sy: Float) {
        var alts: List<String>? = null
        var sel = 0
        var left = 0f
        var extRight = true
        var cell = 0f
        var repeated = false
        var swiped = false
        var lastX = sx
        var zone = 0
        var lp: Runnable? = null
        var rp: Runnable? = null
    }

    private val pointers = SparseArray<P>()

    init { applySettings() }

    fun applySettings() {
        val c = context
        keyH = Prefs.i(c, "key_height", 54) * d
        gap = Prefs.i(c, "key_gap", 4) * d
        radius = Prefs.i(c, "key_radius", 10) * d
        textPx = c.spx(Prefs.i(c, "text_size", 24).toFloat())
        hintsOn = Prefs.b(c, "show_hints", true)
        borderOn = Prefs.b(c, "key_border", false)
        glowOn = Prefs.b(c, "glow_enabled", true)
        glowIntensity = Prefs.i(c, "glow_intensity", 85) / 100f
        glowRadius = Prefs.i(c, "glow_radius", 12) * d
        glowDur = Prefs.i(c, "glow_duration", 450)
        idleGlow = Prefs.b(c, "glow_idle", false)
        popupPrev = Prefs.b(c, "popup_preview", false)
        longPressMs = Prefs.i(c, "long_press_ms", 350)
        bottomPad = Prefs.i(c, "bottom_pad", 0) * d
        spaceSwipe = Prefs.b(c, "space_swipe", true)
        val tf = when (Prefs.s(c, "font_style", "normal")) {
            "bold" -> Typeface.DEFAULT_BOLD
            "medium" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            "light" -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            "serif" -> Typeface.SERIF
            "mono" -> Typeface.MONOSPACE
            else -> Typeface.DEFAULT
        }
        textP.typeface = tf
        hintP.typeface = tf
        requestLayout()
        invalidate()
    }

    fun setLayout(r: List<List<Key>>) {
        for (i in 0 until pointers.size()) cancelCallbacks(pointers.valueAt(i))
        pointers.clear()
        rows = r
        requestLayout()
        layoutKeys()
        invalidate()
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val h = (rows.size * keyH + (rows.size + 1) * gap + bottomPad).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        layoutKeys()
    }

    private fun layoutKeys() {
        if (width == 0) return
        var y = gap
        for (row in rows) {
            val total = row.sumOf { it.weight.toDouble() }.toFloat()
            val availW = width - gap * (row.size + 1)
            var x = gap
            for (k in row) {
                k.w = availW * k.weight / total
                k.h = keyH
                k.x = x
                k.y = y
                x += k.w + gap
            }
            y += keyH + gap
        }
    }

    private fun applyCase(s: String) = if (shift != 0) s.uppercase() else s

    // ------------------------------------------------------------------ drawing
    private fun glowLevel(k: Key, now: Long): Float {
        if (!glowOn) return 0f
        val idle = if (idleGlow && k.code == 0) 0.2f else 0f
        val l: Float
        if (k.pressed) {
            l = min(1f, (now - k.glowStart) / 60f)
            if (l < 1f) animating = true
        } else if (k.glowEnd > 0L) {
            val t = (now - k.glowEnd) / glowDur.toFloat()
            if (t < 1f) {
                animating = true
                val r = 1f - t
                l = k.glowPeak * r * r
            } else l = 0f
        } else l = 0f
        return max(idle, l)
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(theme.bg)
        animating = false
        val now = SystemClock.uptimeMillis()
        val gc = if (theme.rainbow) GlowText.rainbow(now) else theme.glow
        for (row in rows) for (k in row) {
            if (k.code == K_NONE) continue
            drawKey(c, k, now, gc)
        }
        for (i in 0 until pointers.size()) {
            val p = pointers.valueAt(i)
            val alts = p.alts
            if (alts != null) drawAlts(c, p, alts, gc)
            else if (popupPrev && p.key.code == 0) drawPreview(c, p.key, gc)
        }
        if (animating) postInvalidateOnAnimation()
    }

    private fun drawKey(c: Canvas, k: Key, now: Long, gc: Int) {
        rect.set(k.x, k.y, k.x + k.w, k.y + k.h)
        val level = glowLevel(k, now)
        fillP.color = when {
            k.pressed -> theme.pressed
            k.code < 0 -> theme.func
            else -> theme.key
        }
        c.drawRoundRect(rect, radius, radius, fillP)
        if (borderOn) {
            strokeP.strokeWidth = 1.2f * d
            strokeP.color = theme.border
            c.drawRoundRect(rect, radius, radius, strokeP)
        }
        val cx = k.x + k.w / 2f
        val cy = k.y + k.h / 2f
        val iconColor = ColorUtils.blendARGB(theme.text, gc, (level * 0.8f).coerceIn(0f, 1f))
        when (k.code) {
            0 -> {
                val label = applyCase(k.label)
                var size = if (label.length > 1) textPx * 0.78f else textPx
                textP.textSize = size
                val tw = textP.measureText(label)
                if (tw > k.w * 0.86f) size *= k.w * 0.86f / tw
                textP.textSize = size
                val fm = textP.fontMetrics
                val baseY = cy - (fm.ascent + fm.descent) / 2f
                GlowText.draw(c, textP, label, cx, baseY, size, theme.text, gc, level, glowRadius, glowIntensity)
                if (hintsOn && k.showHint && k.hints.isNotEmpty()) {
                    hintP.textSize = textPx * 0.42f
                    hintP.color = theme.hint
                    c.drawText(k.hints[0], k.x + k.w - 5 * d, k.y + 5 * d + hintP.textSize * 0.85f, hintP)
                }
            }
            K_DEL -> { iconP.color = iconColor; Icons.draw(c, Icons.DEL, cx, cy, min(k.h, k.w) * 0.27f, iconP) }
            K_SHIFT -> {
                iconP.color = iconColor
                val t = when (shift) { 1 -> Icons.SHIFT_ON; 2 -> Icons.CAPS; else -> Icons.SHIFT }
                Icons.draw(c, t, cx, cy, min(k.h, k.w) * 0.27f, iconP)
            }
            K_ENTER -> { iconP.color = iconColor; Icons.draw(c, Icons.ENTER, cx, cy, min(k.h, k.w) * 0.27f, iconP, !isArabic) }
            K_SPACE -> drawSpace(c, k, cx, cy)
            else -> {
                var size = textPx * 0.78f
                textP.textSize = size
                val tw = textP.measureText(k.label)
                if (tw > k.w * 0.86f) size *= k.w * 0.86f / tw
                textP.textSize = size
                val fm = textP.fontMetrics
                GlowText.draw(c, textP, k.label, cx, cy - (fm.ascent + fm.descent) / 2f, size,
                    theme.text, gc, level, glowRadius, glowIntensity)
            }
        }
    }

    private fun drawSpace(c: Canvas, k: Key, cx: Float, cy: Float) {
        textP.textSize = textPx * 0.62f
        textP.style = Paint.Style.FILL
        textP.color = theme.hint
        val fm = textP.fontMetrics
        c.drawText(spaceLabel, cx, cy - (fm.ascent + fm.descent) / 2f, textP)
        fillP.color = theme.hint
        val s = 5 * d
        for (side in intArrayOf(-1, 1)) {
            val x = if (side < 0) k.x + k.w * 0.1f else k.x + k.w * 0.9f
            tri.reset()
            tri.moveTo(x + side * s * 0.6f, cy - s)
            tri.lineTo(x + side * s * 0.6f, cy + s)
            tri.lineTo(x - side * s * 0.6f, cy)
            tri.close()
            c.drawPath(tri, fillP)
        }
    }

    private fun drawPreview(c: Canvas, k: Key, gc: Int) {
        val w = k.w * 1.3f
        val h = keyH * 1.1f
        val left = (k.x + k.w / 2f - w / 2f).coerceIn(0f, max(0f, width - w))
        val top = max(0f, k.y - h - 2 * d)
        rect.set(left, top, left + w, top + h)
        fillP.color = ColorUtils.blendARGB(theme.key, theme.text, 0.12f)
        c.drawRoundRect(rect, radius * 1.3f, radius * 1.3f, fillP)
        val size = textPx * 1.5f
        textP.textSize = size
        val fm = textP.fontMetrics
        GlowText.draw(c, textP, applyCase(k.label), rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) / 2f,
            size, theme.text, gc, 1f, glowRadius, glowIntensity)
    }

    private fun drawAlts(c: Canvas, p: P, alts: List<String>, gc: Int) {
        val k = p.key
        val n = alts.size
        val cw = p.cell
        val ph = keyH * 1.05f
        val top = max(0f, k.y - ph - 4 * d)
        rect.set(p.left, top, p.left + n * cw, top + ph)
        fillP.color = ColorUtils.blendARGB(theme.key, theme.text, 0.1f)
        c.drawRoundRect(rect, radius, radius, fillP)
        strokeP.strokeWidth = 1.5f * d
        strokeP.color = gc
        c.drawRoundRect(rect, radius, radius, strokeP)
        for (i in 0 until n) {
            val cl = if (p.extRight) p.left + i * cw else p.left + (n - 1 - i) * cw
            if (i == p.sel) {
                rect.set(cl + 2 * d, top + 2 * d, cl + cw - 2 * d, top + ph - 2 * d)
                fillP.color = ColorUtils.setAlphaComponent(gc, 90)
                c.drawRoundRect(rect, radius * 0.8f, radius * 0.8f, fillP)
            }
            val size = textPx * 0.95f
            textP.textSize = size
            val fm = textP.fontMetrics
            GlowText.draw(c, textP, alts[i], cl + cw / 2f, top + ph / 2f - (fm.ascent + fm.descent) / 2f,
                size, theme.text, gc, if (i == p.sel) 1f else 0f, glowRadius * 0.6f, glowIntensity)
        }
    }

    // ------------------------------------------------------------------ touch
    private fun keyAt(x: Float, y: Float): Key? {
        if (rows.isEmpty()) return null
        var rowIdx = 0
        for (i in rows.indices) {
            val ry = rows[i][0].y
            if (y >= ry - gap / 2) rowIdx = i
        }
        val row = rows[rowIdx]
        var best: Key? = null
        for (k in row) {
            if (k.code == K_NONE) continue
            if (x >= k.x - gap / 2 && x <= k.x + k.w + gap / 2) return k
            if (best == null || abs(x - (k.x + k.w / 2)) < abs(x - (best.x + best.w / 2))) best = k
        }
        return best
    }

    private fun press(k: Key) {
        k.pressed = true
        k.glowStart = SystemClock.uptimeMillis()
        k.glowEnd = 0L
        listener?.onKeyPress(k)
    }

    private fun release(k: Key) {
        val now = SystemClock.uptimeMillis()
        k.glowPeak = if (glowOn) min(1f, (now - k.glowStart) / 60f) else 0f
        k.pressed = false
        k.glowEnd = now
    }

    private fun cancelCallbacks(p: P) {
        p.lp?.let { removeCallbacks(it) }
        p.rp?.let { removeCallbacks(it) }
        p.lp = null
        p.rp = null
    }

    private fun scheduleLong(p: P) {
        p.lp?.let { removeCallbacks(it) }
        val k = p.key
        if (k.code == 0 && k.hints.isNotEmpty()) {
            val r = Runnable { showAlts(p) }
            p.lp = r
            postDelayed(r, longPressMs.toLong())
        }
    }

    private fun showAlts(p: P) {
        val k = p.key
        val list = k.hints.map { applyCase(it) }
        p.alts = list
        p.cell = max(k.w, 42 * d)
        p.extRight = (k.x + k.w / 2f) < width / 2f
        val total = list.size * p.cell
        val x0 = if (p.extRight) k.x else k.x + k.w - total
        p.left = x0.coerceIn(0f, max(0f, width - total))
        p.sel = 0
        listener?.onKeyPress(k)
        invalidate()
    }

    private fun down(id: Int, x: Float, y: Float) {
        val k = keyAt(x, y) ?: return
        val p = P(k, x, y)
        pointers.put(id, p)
        press(k)
        scheduleLong(p)
        if (k.code == K_DEL) {
            val r = object : Runnable {
                override fun run() {
                    p.repeated = true
                    listener?.onCode(K_DEL)
                    postDelayed(this, 45)
                }
            }
            p.rp = r
            postDelayed(r, 400)
        }
        if (k.code == K_SPACE) {
            p.zone = when {
                x < k.x + k.w * 0.18f -> -1
                x > k.x + k.w * 0.82f -> 1
                else -> 0
            }
        }
        invalidate()
    }

    private fun move(id: Int, x: Float, y: Float) {
        val p = pointers.get(id) ?: return
        val alts = p.alts
        if (alts != null) {
            val vis = ((x - p.left) / p.cell).toInt().coerceIn(0, alts.size - 1)
            val sel = if (p.extRight) vis else alts.size - 1 - vis
            if (sel != p.sel) { p.sel = sel; invalidate() }
            return
        }
        val k = p.key
        if (k.code == K_SPACE) {
            if (spaceSwipe && abs(x - p.sx) > 18 * d) {
                p.swiped = true
                val step = 14 * d
                val steps = ((x - p.lastX) / step).toInt()
                if (steps != 0) {
                    p.lastX += steps * step
                    listener?.onCursorMove(steps)
                }
            }
            return
        }
        if (k.code == 0) {
            val m = 6 * d
            val inside = x >= k.x - m && x <= k.x + k.w + m && y >= k.y - m && y <= k.y + k.h + m
            if (!inside) {
                val nk = keyAt(x, y)
                if (nk != null && nk !== k && nk.code == 0) {
                    cancelCallbacks(p)
                    release(k)
                    p.key = nk
                    press(nk)
                    scheduleLong(p)
                    invalidate()
                }
            }
        }
    }

    private fun up(id: Int, cancel: Boolean) {
        val p = pointers.get(id) ?: return
        pointers.remove(id)
        cancelCallbacks(p)
        val k = p.key
        release(k)
        invalidate()
        if (cancel) return
        val alts = p.alts
        when {
            alts != null -> listener?.onText(alts[p.sel.coerceIn(0, alts.size - 1)])
            p.repeated || p.swiped -> {}
            k.code == K_SPACE -> if (p.zone != 0) listener?.onLangSwitch() else listener?.onCode(K_SPACE)
            k.code == 0 -> listener?.onText(applyCase(k.label))
            else -> listener?.onCode(k.code)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                down(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) move(e.getPointerId(i), e.getX(i), e.getY(i))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> up(e.getPointerId(e.actionIndex), false)
            MotionEvent.ACTION_CANCEL -> {
                val ids = IntArray(pointers.size()) { pointers.keyAt(it) }
                for (id in ids) up(id, true)
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        for (i in 0 until pointers.size()) {
            val p = pointers.valueAt(i)
            cancelCallbacks(p)
            p.key.pressed = false
        }
        pointers.clear()
        super.onDetachedFromWindow()
    }
}
