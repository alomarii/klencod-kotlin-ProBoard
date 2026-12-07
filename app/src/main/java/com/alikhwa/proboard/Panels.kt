package com.alikhwa.proboard

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONArray
import kotlin.math.max

object ClipStore {
    fun list(ctx: Context): List<String> {
        val out = ArrayList<String>()
        try {
            val a = JSONArray(Prefs.s(ctx, "clip_history", "[]"))
            for (i in 0 until a.length()) out += a.getString(i)
        } catch (_: Exception) {}
        return out
    }

    fun add(ctx: Context, t: String) {
        if (t.isBlank() || t.length > 2000) return
        val l = ArrayList(list(ctx))
        l.remove(t)
        l.add(0, t)
        save(ctx, l.take(30))
    }

    fun save(ctx: Context, l: List<String>) {
        val a = JSONArray()
        l.forEach { a.put(it) }
        Prefs.sp(ctx).edit().putString("clip_history", a.toString()).apply()
    }
}

private fun barButton(ctx: Context, text: String, theme: KbTheme): TextView = TextView(ctx).apply {
    this.text = text
    textSize = 16f
    gravity = Gravity.CENTER
    setTextColor(theme.text)
    setPadding(ctx.dp(18), 0, ctx.dp(18), 0)
    background = GradientDrawable().apply { setColor(theme.key); cornerRadius = ctx.dpf(10f) }
}

class EmojiPanel(
    ctx: Context,
    private val onEmoji: (String) -> Unit,
    private val onDelete: () -> Unit,
    private val onBack: () -> Unit
) : LinearLayout(ctx) {

    private var theme: KbTheme = Themes.all[0]
    private val catBar = LinearLayout(ctx)
    private val scroll = HorizontalScrollView(ctx)
    private val grid = RecyclerView(ctx)
    private val bottom = LinearLayout(ctx)
    private var cats: List<EmojiData.Cat> = emptyList()
    private var items: List<String> = emptyList()
    private var current = 0
    private var popup: PopupWindow? = null
    private val adapter = Adapter()

    init {
        orientation = VERTICAL
        scroll.isHorizontalScrollBarEnabled = false
        scroll.addView(catBar, ViewGroup.LayoutParams(-2, -1))
        addView(scroll, LayoutParams(-1, ctx.dp(42)))
        grid.layoutManager = GridLayoutManager(ctx, 8)
        grid.adapter = adapter
        addView(grid, LayoutParams(-1, 0, 1f))
        bottom.orientation = HORIZONTAL
        bottom.gravity = Gravity.CENTER_VERTICAL
        addView(bottom, LayoutParams(-1, ctx.dp(44)))
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        (grid.layoutManager as GridLayoutManager).spanCount = max(5, w / context.dp(46))
    }

    fun applyTheme(t: KbTheme) {
        theme = t
        setBackgroundColor(t.bg)
        rebuildBottom()
        adapter.notifyDataSetChanged()
    }

    private fun rebuildBottom() {
        bottom.removeAllViews()
        val back = barButton(context, "ABC", theme)
        back.setOnClickListener { onBack() }
        bottom.addView(back, LayoutParams(-2, -1).apply { setMargins(context.dp(6), context.dp(4), 0, context.dp(4)) })
        bottom.addView(View(context), LayoutParams(0, 1, 1f))
        val del = barButton(context, "⌫", theme)
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val rep = object : Runnable {
            override fun run() { onDelete(); handler.postDelayed(this, 60) }
        }
        del.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { onDelete(); handler.postDelayed(rep, 400) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(rep)
            }
            true
        }
        bottom.addView(del, LayoutParams(-2, -1).apply { setMargins(0, context.dp(4), context.dp(6), context.dp(4)) })
    }

    fun show() {
        val recent = EmojiData.recents(context)
        val base = EmojiData.categories()
        cats = if (recent.isNotEmpty()) listOf(EmojiData.Cat("🕘", recent)) + base else base
        catBar.removeAllViews()
        cats.forEachIndexed { i, c ->
            val tv = TextView(context).apply {
                text = c.icon
                textSize = 22f
                gravity = Gravity.CENTER
                setPadding(context.dp(14), 0, context.dp(14), 0)
                setOnClickListener { select(i) }
            }
            catBar.addView(tv, LayoutParams(-2, -1))
        }
        select(if (current < cats.size) current else 0)
        rebuildBottom()
    }

    private fun select(i: Int) {
        current = i
        items = cats.getOrNull(i)?.items ?: emptyList()
        for (j in 0 until catBar.childCount) {
            catBar.getChildAt(j).setBackgroundColor(if (j == i) theme.key else Color.TRANSPARENT)
        }
        adapter.notifyDataSetChanged()
        grid.scrollToPosition(0)
    }

    private fun showTones(anchor: View, variants: List<String>) {
        popup?.dismiss()
        val row = LinearLayout(context)
        row.background = GradientDrawable().apply { setColor(theme.key); cornerRadius = context.dpf(12f) }
        row.setPadding(context.dp(6), context.dp(4), context.dp(6), context.dp(4))
        val pw = PopupWindow(row, -2, -2)
        pw.isOutsideTouchable = true
        pw.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        for (v in variants) {
            val tv = TextView(context).apply {
                text = v
                textSize = 26f
                gravity = Gravity.CENTER
                setPadding(context.dp(8), context.dp(4), context.dp(8), context.dp(4))
                setOnClickListener { onEmoji(v); pw.dismiss() }
            }
            row.addView(tv)
        }
        popup = pw
        pw.showAsDropDown(anchor, 0, -(anchor.height + context.dp(58)))
    }

    private inner class VH(val tv: TextView) : RecyclerView.ViewHolder(tv)

    private inner class Adapter : RecyclerView.Adapter<VH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val tv = TextView(parent.context).apply {
                textSize = 26f
                gravity = Gravity.CENTER
                layoutParams = RecyclerView.LayoutParams(-1, parent.context.dp(46))
            }
            return VH(tv)
        }

        override fun getItemCount() = items.size

        override fun onBindViewHolder(h: VH, pos: Int) {
            val e = items[pos]
            h.tv.text = e
            h.tv.setOnClickListener { onEmoji(e) }
            val tones = EmojiData.toneVariants(e)
            if (tones != null) h.tv.setOnLongClickListener { showTones(h.tv, tones); true }
            else h.tv.setOnLongClickListener(null)
        }
    }
}

class ClipPanel(
    ctx: Context,
    private val onPick: (String) -> Unit,
    private val onBack: () -> Unit
) : LinearLayout(ctx) {

    private var theme: KbTheme = Themes.all[0]
    private val list = LinearLayout(ctx)
    private val header = LinearLayout(ctx)

    init {
        orientation = VERTICAL
        header.orientation = HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        addView(header, LayoutParams(-1, ctx.dp(44)))
        list.orientation = VERTICAL
        val sv = ScrollView(ctx)
        sv.addView(list, ViewGroup.LayoutParams(-1, -2))
        addView(sv, LayoutParams(-1, 0, 1f))
    }

    fun applyTheme(t: KbTheme) { theme = t; setBackgroundColor(t.bg) }

    fun show() {
        header.removeAllViews()
        val back = barButton(context, "ABC", theme)
        back.setOnClickListener { onBack() }
        header.addView(back, LayoutParams(-2, -1).apply { setMargins(context.dp(6), context.dp(4), 0, context.dp(4)) })
        val title = TextView(context).apply {
            text = "الحافظة"
            setTextColor(theme.text)
            textSize = 16f
            gravity = Gravity.CENTER
        }
        header.addView(title, LayoutParams(0, -1, 1f))
        val clear = barButton(context, "مسح الكل", theme)
        clear.setOnClickListener { ClipStore.save(context, emptyList()); show() }
        header.addView(clear, LayoutParams(-2, -1).apply { setMargins(0, context.dp(4), context.dp(6), context.dp(4)) })

        list.removeAllViews()
        val items = ClipStore.list(context)
        if (items.isEmpty()) {
            list.addView(TextView(context).apply {
                text = "لا يوجد شيء منسوخ بعد"
                setTextColor(theme.hint)
                gravity = Gravity.CENTER
                setPadding(0, context.dp(40), 0, 0)
            })
        }
        for (t in items) {
            val tv = TextView(context).apply {
                text = t
                maxLines = 3
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(theme.text)
                textSize = 15f
                setPadding(context.dp(14), context.dp(10), context.dp(14), context.dp(10))
                background = GradientDrawable().apply { setColor(theme.key); cornerRadius = context.dpf(10f) }
                setOnClickListener { onPick(t) }
            }
            list.addView(tv, LayoutParams(-1, -2).apply { setMargins(context.dp(8), context.dp(3), context.dp(8), context.dp(3)) })
        }
    }
}
