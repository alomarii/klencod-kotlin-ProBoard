package com.alikhwa.proboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class ThemeCard(ctx: Context, var theme: KbTheme) : View(ctx) {
    var selectedCard = false
        set(v) { field = v; invalidate() }
    private val d = ctx.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        r.set(3 * d, 3 * d, w - 3 * d, h - 3 * d)
        p.style = Paint.Style.FILL
        p.color = theme.bg
        c.drawRoundRect(r, 14 * d, 14 * d, p)
        val kw = (w - 40 * d) / 3f
        val kh = h * 0.38f
        val ky = h * 0.18f
        val gc = if (theme.rainbow) GlowText.rainbow(SystemClock.uptimeMillis()) else theme.glow
        val letters = arrayOf("أ", "ب", "ج")
        for (i in 0 until 3) {
            val x = 14 * d + i * (kw + 6 * d)
            r.set(x, ky, x + kw, ky + kh)
            p.color = theme.key
            c.drawRoundRect(r, 8 * d, 8 * d, p)
            val size = kh * 0.55f
            tp.textSize = size
            val fm = tp.fontMetrics
            GlowText.draw(c, tp, letters[i], r.centerX(), r.centerY() - (fm.ascent + fm.descent) / 2f,
                size, theme.text, gc, if (i == 1) 1f else 0f, 7 * d, 0.9f)
        }
        tp.style = Paint.Style.FILL
        tp.textSize = 13 * d
        tp.textAlign = Paint.Align.CENTER
        tp.color = if (theme.light) Color.parseColor("#222222") else Color.WHITE
        c.drawText(theme.name, w / 2f, h - 14 * d, tp)
        if (selectedCard) {
            r.set(3 * d, 3 * d, w - 3 * d, h - 3 * d)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3 * d
            p.color = gc
            c.drawRoundRect(r, 14 * d, 14 * d, p)
        }
        if (theme.rainbow) postInvalidateOnAnimation()
    }
}

class ThemeActivity : AppCompatActivity() {
    private val cards = ArrayList<ThemeCard>()
    private lateinit var kv: KeyboardView
    private lateinit var preview: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val list = Themes.all + Themes.custom(this)
        var rowLayout: LinearLayout? = null
        list.forEachIndexed { i, t ->
            if (i % 2 == 0) {
                rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                col.addView(rowLayout, LinearLayout.LayoutParams(-1, -2))
            }
            val card = ThemeCard(this, t)
            card.setOnClickListener { choose(t.id) }
            cards += card
            rowLayout!!.addView(card, LinearLayout.LayoutParams(0, dp(110), 1f))
        }
        col.addView(TextView(this).apply {
            text = "الثيم المخصص — اختر ألوانك"; textSize = 16f; setPadding(0, dp(14), 0, dp(4))
        })
        fun picker(label: String, key: String, def: String) {
            col.addView(Button(this).apply {
                text = label
                setOnClickListener {
                    ColorPickerDialog.show(this@ThemeActivity, label, Prefs.i(this@ThemeActivity, key, Color.parseColor(def))) { c ->
                        Prefs.sp(this@ThemeActivity).edit().putInt(key, c).putString("theme", "custom").apply()
                        refresh()
                    }
                }
            }, LinearLayout.LayoutParams(-1, -2))
        }
        picker("لون الخلفية", "custom_bg", "#101018")
        picker("لون الأزرار", "custom_key", "#2A2A36")
        picker("لون الحروف", "custom_text", "#FFFFFF")
        picker("لون التوهج", "custom_glow", "#FF4081")

        root.addView(ScrollView(this).apply { addView(col) }, LinearLayout.LayoutParams(-1, 0, 1f))
        preview = TextView(this).apply {
            text = "اكتب هنا للتجربة…"; textSize = 18f; setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        root.addView(preview, LinearLayout.LayoutParams(-1, -2))
        kv = KeyboardView(this)
        kv.listener = object : KeyboardView.Listener {
            override fun onKeyPress(k: Key) {}
            override fun onText(s: String) {
                preview.text = (if (preview.text.toString().startsWith("اكتب هنا")) "" else preview.text.toString()) + s
            }
            override fun onCode(code: Int) {
                val t = preview.text.toString()
                if (code == K_DEL && t.isNotEmpty()) preview.text = t.dropLast(1)
                if (code == K_SPACE) preview.text = "$t "
            }
            override fun onCursorMove(steps: Int) {}
            override fun onLangSwitch() {}
        }
        kv.setLayout(Layouts.arabic(true, true))
        root.addView(kv, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        refresh()
    }

    private fun choose(id: String) {
        Prefs.sp(this).edit().putString("theme", id).apply()
        refresh()
    }

    private fun refresh() {
        val cur = Themes.current(this)
        val all = Themes.all + Themes.custom(this)
        cards.forEachIndexed { i, c ->
            c.theme = all[i]
            c.selectedCard = all[i].id == cur.id
            c.invalidate()
        }
        kv.theme = cur
        kv.applySettings()
        preview.setTextColor(if (cur.light) Color.BLACK else Color.WHITE)
        preview.setBackgroundColor(cur.bg)
    }
}
