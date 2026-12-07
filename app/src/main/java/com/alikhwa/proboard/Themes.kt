package com.alikhwa.proboard

import android.content.Context
import android.graphics.Color
import androidx.core.graphics.ColorUtils

data class KbTheme(
    val id: String, val name: String,
    val bg: Int, val key: Int, val func: Int, val pressed: Int,
    val text: Int, val hint: Int, val glow: Int, val border: Int,
    val rainbow: Boolean = false, val light: Boolean = false
)

object Themes {
    fun build(id: String, name: String, b: Int, k: Int, t: Int, g: Int, light: Boolean, rainbow: Boolean = false) =
        KbTheme(
            id, name, b, k,
            ColorUtils.blendARGB(k, b, 0.35f),
            ColorUtils.blendARGB(k, g, if (light) 0.25f else 0.18f),
            t, ColorUtils.blendARGB(t, k, 0.5f), g,
            ColorUtils.blendARGB(k, g, 0.45f), rainbow, light
        )

    private fun mk(id: String, name: String, bg: String, key: String, text: String, glow: String,
                   light: Boolean = false, rainbow: Boolean = false) =
        build(id, name, Color.parseColor(bg), Color.parseColor(key), Color.parseColor(text),
            Color.parseColor(glow), light, rainbow)

    val all: List<KbTheme> = listOf(
        mk("midnight", "منتصف الليل", "#0B0B0D", "#2B2B2E", "#FFFFFF", "#7FD1FF"),
        mk("neon_blue", "أزرق نيون", "#050816", "#0F1A3A", "#E6F9FF", "#00E5FF"),
        mk("neon_pink", "وردي نيون", "#0D0412", "#26102F", "#FFE8F8", "#FF2BD6"),
        mk("neon_green", "أخضر نيون", "#020A05", "#0C2315", "#E8FFF0", "#39FF14"),
        mk("cyber_red", "أحمر سايبر", "#0A0203", "#2A0A0E", "#FFEAEA", "#FF1744"),
        mk("gold", "ذهبي ملكي", "#0C0A05", "#2A2312", "#FFF4D6", "#FFC400"),
        mk("purple", "بنفسجي", "#0A0613", "#231A3D", "#F2EAFF", "#B388FF"),
        mk("ocean", "المحيط", "#03111A", "#0C2F42", "#E6F7FF", "#40C4FF"),
        mk("sunset", "الغروب", "#140806", "#3E1D13", "#FFEEE2", "#FF8A3D"),
        mk("mint", "نعناع", "#06130F", "#13372D", "#E9FFF7", "#64FFDA"),
        mk("ice", "جليد", "#0E1218", "#222C3A", "#FFFFFF", "#B3E5FC"),
        mk("amoled", "أموليد", "#000000", "#121212", "#FFFFFF", "#FFFFFF"),
        mk("matrix", "ماتريكس", "#000000", "#07140A", "#00FF41", "#00FF41"),
        mk("rainbow", "قوس قزح", "#08080C", "#1E1E26", "#FFFFFF", "#FFFFFF", rainbow = true),
        mk("light", "فاتح", "#E6E8ED", "#FFFFFF", "#14161A", "#2979FF", light = true)
    )

    fun custom(ctx: Context): KbTheme {
        val bg = Prefs.i(ctx, "custom_bg", Color.parseColor("#101018"))
        val key = Prefs.i(ctx, "custom_key", Color.parseColor("#2A2A36"))
        val text = Prefs.i(ctx, "custom_text", Color.parseColor("#FFFFFF"))
        val glow = Prefs.i(ctx, "custom_glow", Color.parseColor("#FF4081"))
        return build("custom", "مخصص", bg, key, text, glow, ColorUtils.calculateLuminance(bg) > 0.6)
    }

    fun byId(ctx: Context, id: String): KbTheme =
        if (id == "custom") custom(ctx) else all.firstOrNull { it.id == id } ?: all[0]

    fun current(ctx: Context): KbTheme = byId(ctx, Prefs.s(ctx, "theme", "midnight"))
}
