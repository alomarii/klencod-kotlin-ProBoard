package com.alikhwa.proboard

import android.content.Context
import android.graphics.Color
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

object ColorPickerDialog {
    fun show(ctx: Context, title: String, initial: Int, onPick: (Int) -> Unit) {
        val hsv = FloatArray(3)
        Color.colorToHSV(initial, hsv)
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(20), ctx.dp(12), ctx.dp(20), 0)
        }
        val preview = View(ctx)
        fun upd() = preview.setBackgroundColor(Color.HSVToColor(hsv))
        col.addView(preview, LinearLayout.LayoutParams(-1, ctx.dp(48)))
        fun seek(label: String, max: Int, init: Int, set: (Int) -> Unit) {
            col.addView(TextView(ctx).apply { text = label; setPadding(0, ctx.dp(10), 0, 0) })
            col.addView(SeekBar(ctx).apply {
                this.max = max
                progress = init
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { set(p); upd() }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            })
        }
        seek("اللون", 360, hsv[0].toInt()) { hsv[0] = it.toFloat() }
        seek("التشبّع", 100, (hsv[1] * 100).toInt()) { hsv[1] = it / 100f }
        seek("السطوع", 100, (hsv[2] * 100).toInt()) { hsv[2] = it / 100f }
        upd()
        AlertDialog.Builder(ctx).setTitle(title).setView(col)
            .setPositiveButton("تم") { _, _ -> onPick(Color.HSVToColor(hsv)) }
            .setNegativeButton("إلغاء", null).show()
    }
}
