package com.alikhwa.proboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

class TopBar(ctx: Context) : View(ctx) {

    interface Listener {
        fun onTool(id: Int)
        fun onSuggestion(s: String)
    }

    companion object {
        const val T_EMOJI = 1
        const val T_CLIP = 2
        const val T_MIC = 3
        const val T_THEME = 4
        const val T_ONEHAND = 5
        const val T_SETTINGS = 6
    }

    var listener: Listener? = null
    var theme: KbTheme = Themes.all[0]
        set(v) { field = v; invalidate() }
    var listening = false
        set(v) { field = v; invalidate() }

    private var suggestions: List<String> = emptyList()
    private var status: String? = null
    private var forceToolbar = false
    private val tools = intArrayOf(T_EMOJI, T_CLIP, T_MIC, T_THEME, T_ONEHAND, T_SETTINGS)
    private val d = ctx.resources.displayMetrics.density
    private val toggleW = 40 * d
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    fun setSuggestions(list: List<String>) {
        suggestions = list.take(3)
        if (suggestions.isEmpty()) forceToolbar = false
        invalidate()
    }

    fun setStatus(s: String?) { status = s; invalidate() }

    private fun showingSuggestions() = status == null && suggestions.isNotEmpty() && !forceToolbar

    override fun onDraw(c: Canvas) {
        c.drawColor(theme.bg)
        val w = width.toFloat()
        val h = height.toFloat()
        val cy = h / 2f
        val r = h * 0.27f
        val st = status
        if (st != null) {
            p.color = if (listening) Color.parseColor("#FF5252") else theme.text
            Icons.draw(c, Icons.MIC, 24 * d, cy, r, p)
            tp.textSize = 15 * d
            tp.color = theme.text
            val fm = tp.fontMetrics
            c.drawText(fitText(st, w - 70 * d), w / 2f, cy - (fm.ascent + fm.descent) / 2f, tp)
            if (listening) postInvalidateOnAnimation()
            return
        }
        val hasToggle = suggestions.isNotEmpty()
        val startX = if (hasToggle) toggleW else 0f
        if (hasToggle) {
            p.color = theme.hint
            Icons.draw(c, if (forceToolbar) Icons.MORE else Icons.MORE, toggleW / 2f, cy, r * 0.9f, p)
        }
        if (showingSuggestions()) {
            val slotW = (w - startX) / 3f
            val order = intArrayOf(1, 0, 2)
            tp.textSize = 17 * d
            val fm = tp.fontMetrics
            for (slot in 0 until 3) {
                val idx = order[slot]
                val s = suggestions.getOrNull(idx) ?: continue
                tp.color = if (idx == 0) theme.text else theme.hint
                tp.isFakeBoldText = idx == 0
                val cx = startX + slotW * slot + slotW / 2f
                c.drawText(fitText(s, slotW - 12 * d), cx, cy - (fm.ascent + fm.descent) / 2f, tp)
                if (slot > 0) {
                    p.color = theme.hint
                    p.alpha = 70
                    c.drawRect(startX + slotW * slot, h * 0.25f, startX + slotW * slot + 1f, h * 0.75f, p)
                    p.alpha = 255
                }
            }
            tp.isFakeBoldText = false
        } else {
            val slotW = (w - startX) / tools.size
            for (i in tools.indices) {
                val cx = startX + slotW * i + slotW / 2f
                p.color = if (tools[i] == T_MIC && listening) Color.parseColor("#FF5252") else theme.text
                val icon = when (tools[i]) {
                    T_EMOJI -> Icons.EMOJI
                    T_CLIP -> Icons.CLIP
                    T_MIC -> Icons.MIC
                    T_THEME -> Icons.PALETTE
                    T_ONEHAND -> Icons.ONE_HAND
                    else -> Icons.GEAR
                }
                Icons.draw(c, icon, cx, cy, r, p)
            }
        }
    }

    private fun fitText(s: String, maxW: Float): String {
        var t = s
        while (t.length > 1 && tp.measureText(t) > maxW) t = t.dropLast(1)
        return t
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            val x = e.x
            if (status != null) { listener?.onTool(T_MIC); return true }
            val hasToggle = suggestions.isNotEmpty()
            val startX = if (hasToggle) toggleW else 0f
            val w = width.toFloat()
            if (hasToggle && x < startX) { forceToolbar = !forceToolbar; invalidate(); return true }
            if (showingSuggestions()) {
                val slotW = (w - startX) / 3f
                val slot = ((x - startX) / slotW).toInt().coerceIn(0, 2)
                val idx = intArrayOf(1, 0, 2)[slot]
                suggestions.getOrNull(idx)?.let { listener?.onSuggestion(it) }
            } else {
                val slotW = (w - startX) / tools.size
                val i = ((x - startX) / slotW).toInt().coerceIn(0, tools.size - 1)
                listener?.onTool(tools[i])
            }
        }
        return true
    }
}

class SideBar(ctx: Context, private val onTap: () -> Unit) : View(ctx) {
    var theme: KbTheme = Themes.all[0]
        set(v) { field = v; invalidate() }
    var rightSide = true
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        c.drawColor(theme.bg)
        p.color = theme.text
        val r = min(width, height) * 0.2f
        Icons.draw(c, if (rightSide) Icons.ARROW_L else Icons.ARROW_R, width / 2f, height / 2f, r, p)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) onTap()
        return true
    }
}
