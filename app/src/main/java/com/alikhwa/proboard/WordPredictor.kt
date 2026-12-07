package com.alikhwa.proboard

import android.content.Context
import java.io.File
import java.io.InputStream
import java.util.TreeMap
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min

/**
 * Offline predictor: prefix completion + typo correction + next-word (bigram) prediction,
 * Arabic normalization, Arabic clitic handling, and on-device learning.
 */
class WordPredictor(private val ctx: Context, private val lang: String) {

    class E(val word: String, val norm: String, var freq: Int)

    private val index = TreeMap<String, MutableList<E>>()
    private val exact = HashMap<String, E>()
    private val bigrams = HashMap<String, HashMap<String, Int>>()
    private val userFreq = HashMap<String, Int>()
    private val userBi = HashMap<String, HashMap<String, Int>>()
    private val pending = HashMap<String, Int>()
    private var top: List<String> = emptyList()
    private var dirty = 0

    init { load() }

    companion object {
        fun norm(s: String): String {
            val sb = StringBuilder(s.length)
            for (ch in s.lowercase()) {
                when {
                    ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ٱ' -> sb.append('ا')
                    ch == 'ى' || ch == 'ئ' -> sb.append('ي')
                    ch == 'ة' -> sb.append('ه')
                    ch == 'ؤ' -> sb.append('و')
                    ch == 'ـ' || ch == '\'' || ch == '’' -> {}
                    ch in '\u064B'..'\u065F' || ch == '\u0670' -> {}
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun isArabicWord(w: String) = w.any { it in '\u0600'..'\u06FF' }

        fun clearUser(ctx: Context) {
            File(ctx.filesDir, "user_ar.txt").delete()
            File(ctx.filesDir, "user_en.txt").delete()
            File(ctx.filesDir, "user_ar_bi.txt").delete()
            File(ctx.filesDir, "user_en_bi.txt").delete()
            Prefs.sp(ctx).edit().putLong("dict_epoch", System.nanoTime()).apply()
        }

        fun importWords(ctx: Context, input: InputStream): Int {
            val ar = StringBuilder()
            val en = StringBuilder()
            var n = 0
            input.bufferedReader().useLines { lines ->
                for (l in lines) {
                    val t = l.trim().split(Regex("[\\s\\t,]+"))
                    val w = t.getOrNull(0) ?: continue
                    if (w.length < 2 || !w.any { it.isLetter() }) continue
                    val f = t.getOrNull(1)?.toIntOrNull() ?: 30
                    (if (isArabicWord(w)) ar else en).append(w).append('\t').append(f).append('\n')
                    n++
                }
            }
            if (ar.isNotEmpty()) File(ctx.filesDir, "user_ar.txt").appendText(ar.toString())
            if (en.isNotEmpty()) File(ctx.filesDir, "user_en.txt").appendText(en.toString())
            Prefs.sp(ctx).edit().putLong("dict_epoch", System.nanoTime()).apply()
            return n
        }

        private val emojiMap = mapOf(
            "ar" to mapOf(
                "حب" to "❤️", "احبك" to "❤️", "قلب" to "❤️", "ضحك" to "😂", "هههه" to "😂", "شكرا" to "🙏",
                "مبروك" to "🎉", "تهنئة" to "🎉", "حزين" to "😢", "زعلان" to "😢", "نار" to "🔥", "سلام" to "👋",
                "مرحبا" to "👋", "اهلا" to "👋", "وردة" to "🌹", "قهوه" to "☕", "شاي" to "🍵", "نوم" to "😴",
                "تعبان" to "😩", "سعيد" to "😊", "بخير" to "😊", "صباح" to "☀️", "مساء" to "🌙", "ممتاز" to "👍",
                "تمام" to "👌", "الله" to "🤲", "دعاء" to "🤲", "رمضان" to "🌙", "عيد" to "🎊", "هديه" to "🎁"
            ),
            "en" to mapOf(
                "love" to "❤️", "haha" to "😂", "lol" to "😂", "thanks" to "🙏", "thank" to "🙏", "congrats" to "🎉",
                "happy" to "😊", "sad" to "😢", "fire" to "🔥", "hello" to "👋", "hi" to "👋", "hey" to "👋",
                "coffee" to "☕", "tea" to "🍵", "sleep" to "😴", "tired" to "😩", "morning" to "☀️", "night" to "🌙",
                "good" to "👍", "ok" to "👌", "okay" to "👌", "pray" to "🤲", "birthday" to "🎂", "gift" to "🎁",
                "party" to "🎉", "food" to "🍔", "pizza" to "🍕", "money" to "💰", "car" to "🚗", "home" to "🏠"
            )
        )
    }

    // ------------------------------------------------------------------ data
    private fun add(word: String, freq: Int) {
        val e = exact[word]
        if (e != null) e.freq += freq
        else {
            val n = norm(word)
            if (n.isEmpty()) return
            val ne = E(word, n, freq)
            exact[word] = ne
            index.getOrPut(n) { mutableListOf() }.add(ne)
        }
    }

    private fun addBigram(map: HashMap<String, HashMap<String, Int>>, prev: String, next: String, n: Int) {
        val m = map.getOrPut(prev) { HashMap() }
        m[next] = (m[next] ?: 0) + n
    }

    private fun load() {
        try {
            ctx.assets.open("dict/$lang.txt").bufferedReader().useLines { lines ->
                for (l in lines) {
                    val t = l.split('\t')
                    if (t.isNotEmpty() && t[0].isNotBlank()) add(t[0].trim(), t.getOrNull(1)?.toIntOrNull() ?: 10)
                }
            }
        } catch (_: Exception) {}
        try {
            ctx.assets.open("dict/${lang}_bi.txt").bufferedReader().useLines { lines ->
                for (l in lines) {
                    val t = l.split('\t')
                    if (t.size >= 2) addBigram(bigrams, norm(t[0]), t[1], t.getOrNull(2)?.toIntOrNull() ?: 5)
                }
            }
        } catch (_: Exception) {}
        try {
            val f = File(ctx.filesDir, "user_$lang.txt")
            if (f.exists()) f.useLines { lines ->
                for (l in lines) {
                    val t = l.split('\t')
                    if (t.isNotEmpty() && t[0].isNotBlank()) {
                        val fr = t.getOrNull(1)?.toIntOrNull() ?: 5
                        add(t[0], fr)
                        userFreq[t[0]] = (userFreq[t[0]] ?: 0) + fr
                    }
                }
            }
        } catch (_: Exception) {}
        try {
            val f = File(ctx.filesDir, "user_${lang}_bi.txt")
            if (f.exists()) f.useLines { lines ->
                for (l in lines) {
                    val t = l.split('\t')
                    if (t.size >= 3) {
                        val c = t[2].toIntOrNull() ?: 1
                        addBigram(bigrams, t[0], t[1], c)
                        addBigram(userBi, t[0], t[1], c)
                    }
                }
            }
        } catch (_: Exception) {}
        top = exact.values.sortedByDescending { it.freq }.take(40).map { it.word }
    }

    fun save() {
        try {
            File(ctx.filesDir, "user_$lang.txt")
                .writeText(userFreq.entries.joinToString("\n") { "${it.key}\t${it.value}" })
            val sb = StringBuilder()
            for ((p, m) in userBi) for ((n, c) in m) sb.append(p).append('\t').append(n).append('\t').append(c).append('\n')
            File(ctx.filesDir, "user_${lang}_bi.txt").writeText(sb.toString())
        } catch (_: Exception) {}
        dirty = 0
    }

    // ------------------------------------------------------------------ queries
    fun known(w: String): Boolean = index[norm(w)]?.isNotEmpty() == true

    fun emojiFor(w: String): String? = emojiMap[lang]?.get(norm(w))

    private fun caseLike(prefix: String, w: String): String {
        if (lang != "en" || prefix.isEmpty()) return w
        return when {
            prefix.length > 1 && prefix.all { it.isUpperCase() } -> w.uppercase()
            prefix[0].isUpperCase() -> w.replaceFirstChar { it.uppercase() }
            else -> w
        }
    }

    private fun dist(a: String, b: String, max: Int): Int {
        val n = a.length
        val m = b.length
        if (abs(n - m) > max) return max + 1
        var prev2 = IntArray(m + 1)
        var prev = IntArray(m + 1) { it }
        var cur = IntArray(m + 1)
        for (i in 1..n) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = min(min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = min(v, prev2[j - 2] + 1)
                cur[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > max) return max + 1
            val t = prev2
            prev2 = prev
            prev = cur
            cur = t
        }
        return prev[m]
    }

    fun nextWords(prev: String?, limit: Int): List<String> {
        val res = ArrayList<String>()
        val bi = prev?.let { bigrams[norm(it)] }
        if (bi != null) res += bi.entries.sortedByDescending { it.value }.map { it.key }.take(limit)
        if (res.size < limit) for (w in top) {
            if (w !in res) res += w
            if (res.size >= limit) break
        }
        return res.take(limit)
    }

    fun suggest(prefix: String, prev: String?, limit: Int): List<String> {
        val np = norm(prefix)
        if (np.isEmpty()) return nextWords(prev, limit)
        val scores = HashMap<String, Float>()
        val bi = prev?.let { bigrams[norm(it)] }
        fun bonus(w: String): Float = bi?.get(w)?.let { 2.5f + ln(it + 1f) } ?: 0f
        fun put(w: String, s: Float) { val o = scores[w]; if (o == null || s > o) scores[w] = s }

        for ((_, list) in index.subMap(np, true, np + '\uffff', true)) for (e in list) {
            put(e.word, ln(e.freq + 1f) + bonus(e.word) - 0.12f * (e.norm.length - np.length) + (if (e.norm == np) 0.8f else 0f))
        }

        // Arabic clitics: وال / بال / ال / و / ف / ب / ل / ك + word
        if (lang == "ar" && scores.size < limit && np.length >= 3) {
            for (pre in listOf("وال", "بال", "فال", "كال", "لل", "ال", "و", "ف", "ب", "ل", "ك")) {
                if (np.startsWith(pre) && np.length > pre.length + 1 && prefix.length >= pre.length) {
                    val rest = np.substring(pre.length)
                    val raw = prefix.substring(0, pre.length)
                    for ((_, list) in index.subMap(rest, true, rest + '\uffff', true)) for (e in list) {
                        put(raw + e.word, ln(e.freq + 1f) - 1.2f - 0.12f * (e.norm.length - rest.length))
                    }
                    break
                }
            }
        }

        // typo correction
        if (np.length >= 2 && scores.size < limit + 3) {
            val first = np.substring(0, 1)
            val maxD = if (np.length <= 3) 1 else 2
            for ((n, list) in index.subMap(first, true, first + '\uffff', true)) {
                if (abs(n.length - np.length) > maxD) continue
                val dd = dist(np, n, maxD)
                if (dd == 0 || dd > maxD) continue
                for (e in list) put(e.word, ln(e.freq + 1f) - 2.2f * dd + bonus(e.word) - 1f)
            }
        }
        return scores.entries.sortedByDescending { it.value }.take(limit).map { caseLike(prefix, it.key) }
    }

    /** Returns a replacement for [word] if it is probably a typo, else null. */
    fun autocorrect(word: String, prev: String?): String? {
        if (word.length < 3 || known(word) || !word.all { it.isLetter() || it == '\'' }) return null
        val np = norm(word)
        if (np.isEmpty()) return null
        val bi = prev?.let { bigrams[norm(it)] }
        val maxD = if (np.length <= 4) 1 else 2
        val first = np.substring(0, 1)
        var best: E? = null
        var bestScore = -1e9f
        for ((n, list) in index.subMap(first, true, first + '\uffff', true)) {
            if (abs(n.length - np.length) > maxD) continue
            val dd = dist(np, n, maxD)
            if (dd == 0 || dd > maxD) continue
            for (e in list) {
                if (e.freq < 40) continue
                val s = ln(e.freq + 1f) - 3f * dd + (bi?.get(e.word)?.let { 2f } ?: 0f)
                if (s > bestScore) { bestScore = s; best = e }
            }
        }
        val b = best ?: return null
        return caseLike(word, b.word)
    }

    // ------------------------------------------------------------------ learning
    fun learn(word: String, prev: String?) {
        if (word.length < 2 || !word.any { it.isLetter() }) return
        val w = if (lang == "en") word.lowercase() else word
        if (!known(w)) {
            val c = (pending[w] ?: 0) + 1
            pending[w] = c
            if (c < 2) return
            pending.remove(w)
        }
        add(w, 5)
        userFreq[w] = (userFreq[w] ?: 0) + 5
        if (prev != null && prev.isNotBlank()) {
            val pn = norm(prev)
            addBigram(bigrams, pn, w, 1)
            addBigram(userBi, pn, w, 1)
        }
        if (++dirty >= 15) save()
    }
}
