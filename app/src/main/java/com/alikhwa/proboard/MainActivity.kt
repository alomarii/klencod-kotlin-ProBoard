package com.alikhwa.proboard

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        col.addView(TextView(this).apply {
            text = "كيبورد برو"; textSize = 28f; setTypeface(null, Typeface.BOLD)
        })
        col.addView(TextView(this).apply {
            text = "كيبورد عربي/إنجليزي بتحكم كامل، تنبؤ بالكلمات، إيموجي، كتابة صوتية بدون إنترنت، وتوهج للحروف."
            textSize = 15f; setPadding(0, dp(6), 0, dp(14))
        })
        status = TextView(this).apply { textSize = 15f; setPadding(0, 0, 0, dp(10)) }
        col.addView(status)

        fun btn(t: String, onClick: () -> Unit) {
            col.addView(Button(this).apply { text = t; setOnClickListener { onClick() } },
                LinearLayout.LayoutParams(-1, -2))
        }
        btn("١) تفعيل الكيبورد في النظام") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        btn("٢) اختيار كيبورد برو") {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }
        btn("إعدادات الكيبورد") { startActivity(Intent(this, SettingsActivity::class.java)) }
        btn("الثيمات والتوهج") { startActivity(Intent(this, ThemeActivity::class.java)) }

        col.addView(EditText(this).apply {
            hint = "جرّب الكيبورد هنا…"; minLines = 4; gravity = android.view.Gravity.TOP or android.view.Gravity.START
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })

        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onResume() {
        super.onResume()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_INPUT_METHODS) ?: ""
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: ""
        val isEnabled = enabled.contains(packageName)
        val isCurrent = current.contains(packageName)
        status.text = (if (isEnabled) "✓ الكيبورد مفعّل" else "✗ الكيبورد غير مفعّل") + "\n" +
                (if (isCurrent) "✓ هو الكيبورد الحالي" else "✗ ليس الكيبورد الحالي")
    }
}