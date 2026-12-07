package com.alikhwa.proboard

const val K_NONE = -99
const val K_SHIFT = -1
const val K_DEL = -2
const val K_ENTER = -3
const val K_SYM = -4
const val K_ABC = -5
const val K_SYM2 = -6
const val K_SPACE = 32

class Key(
    val label: String,
    val code: Int = 0,
    val hints: List<String> = emptyList(),
    val weight: Float = 1f,
    val showHint: Boolean = true
) {
    var x = 0f
    var y = 0f
    var w = 0f
    var h = 0f
    var pressed = false
    var glowStart = 0L
    var glowEnd = 0L
    var glowPeak = 0f
}

object Layouts {
    private fun k(label: String, vararg hints: String) = Key(label, 0, hints.toList())

    private fun numbers(arabic: Boolean): List<Key> {
        val ar = "١٢٣٤٥٦٧٨٩٠"
        val en = "1234567890"
        return en.indices.map { i ->
            if (arabic) Key(ar[i].toString(), 0, listOf(en[i].toString()), 1f, false)
            else Key(en[i].toString(), 0, emptyList(), 1f, false)
        }
    }

    private fun bottom(arabic: Boolean): List<Key> = listOf(
        Key(if (arabic) "!#1" else "?123", K_SYM, weight = 1.6f),
        if (arabic) k("-", "_", "–", "—") else k(",", "-", "_", ";"),
        Key("", K_SPACE, weight = 5.2f),
        if (arabic) k(".", "،", "؟", "!", ":", "؛", "…") else k(".", "?", "!", ":", "…", "\""),
        Key("↵", K_ENTER, weight = 1.6f)
    )

    fun arabic(digitsArabic: Boolean, numberRow: Boolean): List<List<Key>> {
        val rows = mutableListOf<List<Key>>()
        if (numberRow) rows += numbers(digitsArabic)
        rows += listOf(
            k("ض", "+"), k("ص", "×"), k("ث", "÷"), k("ق", "="), k("ف", "/"), k("غ", "_"),
            k("ع", "<"), k("ه", ">"), k("خ", "["), k("ح", "]"), k("ج", "~")
        )
        rows += listOf(
            k("ش", "!"), k("س", "@"), k("ي", "#", "ئ"), k("ب", "\$"), k("ل", "%"),
            k("ا", "إ", "أ", "آ", "ٱ"), k("ت", "^"), k("ن", "&"), k("م", "*"), k("ك", "("), k("ط", ")")
        )
        rows += listOf(
            k("ذ", "-"), k("ء", "'"), k("ؤ", "\""), k("ر", ":"), k("ى", "ئ"), k("ة", "؛"),
            k("و", "،"), k("ز", "؟"), k("ظ", "\\"), k("د", "`"), Key("⌫", K_DEL)
        )
        rows += bottom(true)
        return rows
    }

    fun english(numberRow: Boolean): List<List<Key>> {
        val rows = mutableListOf<List<Key>>()
        if (numberRow) rows += numbers(false)
        val h1 = listOf("+", "×", "÷", "=", "/", "_", "<", ">", "[", "]")
        rows += "qwertyuiop".mapIndexed { i, c -> k(c.toString(), h1[i]) }
        val h2 = listOf("!", "@", "#", "\$", "%", "^", "&", "*", "(")
        rows += listOf(Key("", K_NONE, weight = 0.5f)) +
                "asdfghjkl".mapIndexed { i, c -> k(c.toString(), h2[i]) } +
                listOf(Key("", K_NONE, weight = 0.5f))
        val h3 = listOf("-", "'", "\"", ":", ";", ",", "?")
        rows += listOf(Key("⇧", K_SHIFT, weight = 1.5f)) +
                "zxcvbnm".mapIndexed { i, c -> k(c.toString(), h3[i]) } +
                listOf(Key("⌫", K_DEL, weight = 1.5f))
        rows += bottom(false)
        return rows
    }

    fun symbols(arabic: Boolean): List<List<Key>> {
        val r1 = "1234567890".map { Key(it.toString()) }
        val r2 = "@#\$_&-+()/".map { Key(it.toString()) }
        val mid = if (arabic) listOf("*", "\"", "،", "؛", "؟", "«", "»") else listOf("*", "\"", "'", ":", ";", "!", "?")
        val r3 = listOf(Key("=\\<", K_SYM2, weight = 1.5f)) + mid.map { Key(it) } + listOf(Key("⌫", K_DEL, weight = 1.5f))
        return listOf(r1, r2, r3, symBottom(arabic))
    }

    fun symbols2(arabic: Boolean): List<List<Key>> {
        val r1 = "~`|•√π÷×¶∆".map { Key(it.toString()) }
        val r2 = "£¢€¥^°={}\\".map { Key(it.toString()) }
        val r3 = listOf(Key("1/2", K_SYM, weight = 1.5f)) +
                "%©®™✓[]".map { Key(it.toString()) } + listOf(Key("⌫", K_DEL, weight = 1.5f))
        return listOf(r1, r2, r3, symBottom(arabic))
    }

    private fun symBottom(arabic: Boolean): List<Key> = listOf(
        Key(if (arabic) "أبج" else "ABC", K_ABC, weight = 1.6f),
        Key(if (arabic) "،" else ","),
        Key("", K_SPACE, weight = 5.2f),
        Key("."),
        Key("↵", K_ENTER, weight = 1.6f)
    )
}
