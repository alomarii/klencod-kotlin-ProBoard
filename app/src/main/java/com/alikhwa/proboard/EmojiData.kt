package com.alikhwa.proboard

import android.graphics.Paint

/** Builds the emoji set at runtime from Unicode ranges, keeping only glyphs this device can draw. */
object EmojiData {
    class Cat(val icon: String, val items: List<String>)

    private var cache: List<Cat>? = null
    private val paint = Paint()
    val tones = listOf("\uD83C\uDFFB", "\uD83C\uDFFC", "\uD83C\uDFFD", "\uD83C\uDFFE", "\uD83C\uDFFF")

    private val toneRanges = listOf(
        0x261D..0x261D, 0x26F9..0x26F9, 0x270A..0x270D, 0x1F385..0x1F385, 0x1F3C2..0x1F3C4, 0x1F3C7..0x1F3C7,
        0x1F3CA..0x1F3CC, 0x1F442..0x1F443, 0x1F446..0x1F450, 0x1F466..0x1F478, 0x1F47C..0x1F47C,
        0x1F481..0x1F483, 0x1F485..0x1F487, 0x1F4AA..0x1F4AA, 0x1F574..0x1F575, 0x1F57A..0x1F57A,
        0x1F590..0x1F590, 0x1F595..0x1F596, 0x1F645..0x1F647, 0x1F64B..0x1F64F, 0x1F6A3..0x1F6A3,
        0x1F6B4..0x1F6B6, 0x1F6C0..0x1F6C0, 0x1F6CC..0x1F6CC, 0x1F90C..0x1F90C, 0x1F90F..0x1F90F,
        0x1F918..0x1F91F, 0x1F926..0x1F926, 0x1F930..0x1F939, 0x1F93C..0x1F93E, 0x1F977..0x1F977,
        0x1F9B5..0x1F9B6, 0x1F9B8..0x1F9B9, 0x1F9BB..0x1F9BB, 0x1F9CD..0x1F9CF, 0x1F9D1..0x1F9DD
    )

    fun toneVariants(e: String): List<String>? {
        if (e.codePointCount(0, e.length) > 2) return null
        val cp = e.codePointAt(0)
        if (toneRanges.none { cp in it }) return null
        val base = String(Character.toChars(cp))
        val vars = tones.map { base + it }.filter { paint.hasGlyph(it) }
        return if (vars.isEmpty()) null else listOf(e) + vars
    }

    private fun cps(vararg r: IntRange): List<String> {
        val out = LinkedHashSet<String>()
        for (rg in r) for (cp in rg) {
            if (cp in 0x1F3FB..0x1F3FF) continue
            var s = String(Character.toChars(cp))
            if (cp < 0x1F000) s += "\uFE0F"
            if (paint.hasGlyph(s)) out.add(s)
        }
        return out.toList()
    }

    private fun z(vararg parts: Int): String {
        val sb = StringBuilder()
        parts.forEachIndexed { i, p ->
            if (i > 0) sb.append('\u200D')
            sb.appendCodePoint(p)
            if (p == 0x2764 || p == 0x2695 || p == 0x2696 || p == 0x2708 || p == 0x2620 || p == 0x2744 || p == 0x1F3F3) sb.append('\uFE0F')
        }
        return sb.toString()
    }

    private fun sequences(): List<String> {
        val out = ArrayList<String>()
        val persons = intArrayOf(0x1F468, 0x1F469, 0x1F9D1)
        val jobs = intArrayOf(0x2695, 0x1F393, 0x1F3EB, 0x2696, 0x1F33E, 0x1F373, 0x1F527, 0x1F3ED, 0x1F4BC,
            0x1F52C, 0x1F4BB, 0x1F3A4, 0x1F3A8, 0x2708, 0x1F680, 0x1F692)
        for (p in persons) for (j in jobs) out += z(p, j)
        out += z(0x1F468, 0x1F469, 0x1F466); out += z(0x1F468, 0x1F469, 0x1F467)
        out += z(0x1F468, 0x1F469, 0x1F467, 0x1F466); out += z(0x1F469, 0x1F469, 0x1F467)
        out += z(0x1F468, 0x1F468, 0x1F466); out += z(0x1F469, 0x1F466); out += z(0x1F468, 0x1F467)
        out += z(0x1F469, 0x2764, 0x1F468); out += z(0x1F469, 0x2764, 0x1F469); out += z(0x1F468, 0x2764, 0x1F468)
        out += z(0x1F3F3, 0x1F308); out += z(0x1F3F4, 0x2620); out += z(0x2764, 0x1F525); out += z(0x1F43B, 0x2744)
        return out.filter { paint.hasGlyph(it) }
    }

    private fun flags(): List<String> {
        val codes = ("SA AE EG KW QA BH OM JO LB SY IQ YE PS LY TN DZ MA SD SO DJ KM MR TR IR PK AF IN BD LK NP MY ID SG TH VN PH " +
                "CN JP KR KP TW HK RU UA BY PL CZ SK HU RO BG GR CY MT IT ES PT FR BE NL LU DE AT CH LI GB IE IS NO SE FI DK EE LV LT " +
                "US CA MX BR AR CL CO PE VE EC BO PY UY CU DO PR JM HT PA CR NI HN SV GT AU NZ FJ ZA NG GH KE ET TZ UG SN CI CM AO MZ " +
                "ZW ZM MG RW ER SS IL AM AZ GE KZ UZ TM KG TJ MN KH LA MM BN MV BT AL RS HR SI BA ME MK XK MD MC SM VA AD EU UN").split(" ")
        val out = ArrayList<String>()
        out += listOf("\uD83C\uDFC1", "\uD83D\uDEA9", "\uD83C\uDFF4", "\uD83C\uDFF3\uFE0F").filter { paint.hasGlyph(it) }
        for (c in codes) {
            val s = String(Character.toChars(0x1F1E6 + (c[0] - 'A'))) + String(Character.toChars(0x1F1E6 + (c[1] - 'A')))
            if (paint.hasGlyph(s)) out += s
        }
        return out
    }

    @Synchronized
    fun categories(): List<Cat> {
        cache?.let { return it }
        val list = ArrayList<Cat>()
        list += Cat("😀", cps(0x1F600..0x1F644, 0x1F910..0x1F915, 0x1F917..0x1F917, 0x1F920..0x1F925,
            0x1F927..0x1F92F, 0x1F970..0x1F976, 0x1F978..0x1F97A, 0x1F9D0..0x1F9D0, 0x1F479..0x1F47F,
            0x1F4A9..0x1F4A9, 0x1F480..0x1F480, 0x1F648..0x1F64A, 0x263A..0x263A, 0x2639..0x2639))
        list += Cat("👋", cps(0x1F44B..0x1F450, 0x1F466..0x1F478, 0x1F47C..0x1F47C, 0x1F481..0x1F487,
            0x1F645..0x1F647, 0x1F64B..0x1F64F, 0x1F90C..0x1F91F, 0x1F926..0x1F926, 0x1F930..0x1F939,
            0x1F9D1..0x1F9DD, 0x1F440..0x1F445, 0x1F4AA..0x1F4AA, 0x270A..0x270D, 0x261D..0x261D,
            0x1F595..0x1F596, 0x1F590..0x1F590, 0x1F6B6..0x1F6B6, 0x1F3C3..0x1F3C3, 0x1F483..0x1F483,
            0x1F57A..0x1F57A) + sequences())
        list += Cat("🐶", cps(0x1F400..0x1F43F, 0x1F985..0x1F9AE, 0x1F980..0x1F984, 0x1F330..0x1F344,
            0x1F300..0x1F320, 0x26A1..0x26A1, 0x2744..0x2744, 0x1F525..0x1F525, 0x1F4A7..0x1F4A7, 0x2600..0x2601))
        list += Cat("🍔", cps(0x1F345..0x1F37F, 0x1F950..0x1F96F, 0x1F32D..0x1F32F, 0x1F9C0..0x1F9C2))
        list += Cat("⚽", cps(0x1F380..0x1F393, 0x1F3A0..0x1F3CA, 0x1F3CF..0x1F3D3, 0x26BD..0x26BE,
            0x1F93A..0x1F94F, 0x1F9E7..0x1F9FF))
        list += Cat("🚗", cps(0x1F680..0x1F6C5, 0x1F3D4..0x1F3DF, 0x1F3E0..0x1F3F0, 0x1F30D..0x1F30F,
            0x1F5FA..0x1F5FF, 0x1F6D0..0x1F6D2, 0x1F6E0..0x1F6EC, 0x26F0..0x26FA, 0x2693..0x2693, 0x2708..0x2708))
        list += Cat("💡", cps(0x1F4A1..0x1F4A1, 0x1F4B0..0x1F4FF, 0x1F507..0x1F52E, 0x1F550..0x1F567,
            0x1F9E0..0x1F9E6, 0x1F5A5..0x1F5A5))
        list += Cat("❤️", cps(0x2764..0x2764, 0x1F493..0x1F49F, 0x1F90D..0x1F90E, 0x1F9E1..0x1F9E1, 0x1F5A4..0x1F5A4,
            0x1F500..0x1F53D, 0x1F7E0..0x1F7EB, 0x2705..0x2705, 0x274C..0x274E, 0x2757..0x2757, 0x2753..0x2755,
            0x2728..0x2728, 0x2B50..0x2B50, 0x1F4AF..0x1F4AF, 0x1F4A2..0x1F4A2, 0x1F4A5..0x1F4AD, 0x1F4A4..0x1F4A4,
            0x2660..0x2660, 0x2663..0x2663, 0x2665..0x2666, 0x203C..0x203C, 0x2049..0x2049, 0x2795..0x2797,
            0x25B6..0x25B6, 0x25C0..0x25C0, 0x1F170..0x1F171, 0x1F17E..0x1F17F, 0x1F18E..0x1F18E))
        list += Cat("🏳️", flags())
        cache = list.filter { it.items.isNotEmpty() }
        return cache!!
    }

    fun recents(ctx: android.content.Context): List<String> =
        Prefs.s(ctx, "emoji_recent", "").split("|").filter { it.isNotEmpty() }

    fun addRecent(ctx: android.content.Context, e: String) {
        val l = ArrayList(recents(ctx))
        l.remove(e)
        l.add(0, e)
        Prefs.sp(ctx).edit().putString("emoji_recent", l.take(40).joinToString("|")).apply()
    }
}
