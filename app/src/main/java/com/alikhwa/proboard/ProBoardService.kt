package com.alikhwa.proboard

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout

class ProBoardService : InputMethodService(), KeyboardView.Listener, TopBar.Listener, VoiceInput.Callback {

    companion object {
        const val P_LETTERS = 0
        const val P_SYM1 = 1
        const val P_SYM2 = 2
        private val IGNORED_KEYS = setOf("emoji_recent", "clip_history", "last_lang", "dict_epoch")
    }

    private lateinit var root: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var holder: FrameLayout
    private lateinit var topBar: TopBar
    private lateinit var kv: KeyboardView
    private lateinit var side: SideBar
    private var emoji: EmojiPanel? = null
    private var clip: ClipPanel? = null
    private lateinit var feedback: Feedback
    private lateinit var voice: VoiceInput
    private var theme: KbTheme = Themes.all[0]

    private var lang = "ar"
    private var page = P_LETTERS
    private var lastShiftTap = 0L
    private var noSuggest = false
    private var numeric = false
    private var forceEnglish = false
    private var lastCorr: Triple<String, String, String>? = null
    private val predictors = HashMap<String, WordPredictor>()
    private val ui = Handler(Looper.getMainLooper())
    private var cm: ClipboardManager? = null

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        try {
            val t = cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
            if (!t.isNullOrBlank()) ClipStore.add(this, t)
        } catch (_: Exception) {}
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "dict_epoch") { predictors.values.forEach { it.save() }; predictors.clear() }
        else if (key !in IGNORED_KEYS && ::kv.isInitialized) applyAll()
    }

    override fun onCreate() {
        super.onCreate()
        feedback = Feedback(this)
        voice = VoiceInput(this, this)
        lang = Prefs.s(this, "last_lang", Prefs.s(this, "default_lang", "ar"))
        cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm?.addPrimaryClipChangedListener(clipListener)
        Prefs.sp(this).registerOnSharedPreferenceChangeListener(prefListener)
    }

    override fun onDestroy() {
        cm?.removePrimaryClipChangedListener(clipListener)
        Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(prefListener)
        predictors.values.forEach { it.save() }
        voice.release()
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode() = false

    override fun onCreateInputView(): View {
        topBar = TopBar(this).also { it.listener = this }
        kv = KeyboardView(this).also { it.listener = this }
        holder = FrameLayout(this)
        holder.addView(kv, FrameLayout.LayoutParams(-1, -2))
        side = SideBar(this) { Prefs.sp(this).edit().putString("one_hand", "off").apply() }
        body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar, LinearLayout.LayoutParams(-1, dp(44)))
            addView(body, LinearLayout.LayoutParams(-1, -2))
        }
        applyAll()
        return root
    }

    private fun applyAll() {
        theme = Themes.current(this)
        kv.theme = theme
        kv.applySettings()
        topBar.theme = theme
        side.theme = theme
        root.setBackgroundColor(theme.bg)
        emoji?.applyTheme(theme)
        clip?.applyTheme(theme)

        val mode = Prefs.s(this, "one_hand", "off")
        val scale = Prefs.i(this, "one_hand_scale", 78) / 100f
        val sw = resources.displayMetrics.widthPixels
        body.removeAllViews()
        (holder.parent as? android.view.ViewGroup)?.removeView(holder)
        (side.parent as? android.view.ViewGroup)?.removeView(side)
        when (mode) {
            "right" -> {
                side.rightSide = true
                body.addView(side, LinearLayout.LayoutParams(0, -1, 1f))
                body.addView(holder, LinearLayout.LayoutParams((sw * scale).toInt(), -2))
            }
            "left" -> {
                side.rightSide = false
                body.addView(holder, LinearLayout.LayoutParams((sw * scale).toInt(), -2))
                body.addView(side, LinearLayout.LayoutParams(0, -1, 1f))
            }
            else -> body.addView(holder, LinearLayout.LayoutParams(-1, -2))
        }
        buildLayout()
    }

    private fun buildLayout() {
        if (!::kv.isInitialized) return
        val ar = lang == "ar"
        val numRow = Prefs.b(this, "show_number_row", true)
        val digitsAr = Prefs.s(this, "digits", "arabic") == "arabic"
        val rows = when (page) {
            P_LETTERS -> if (ar) Layouts.arabic(digitsAr, numRow) else Layouts.english(numRow)
            P_SYM1 -> Layouts.symbols(ar)
            else -> Layouts.symbols2(ar)
        }
        kv.isArabic = ar
        kv.spaceLabel = if (ar) "العربية" else "English"
        if (ar || page != P_LETTERS) kv.shift = 0
        kv.setLayout(rows)
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!::kv.isInitialized) return
        val cls = info.inputType and InputType.TYPE_MASK_CLASS
        val v = info.inputType and InputType.TYPE_MASK_VARIATION
        noSuggest = (info.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0
        numeric = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
        val pwd = (cls == InputType.TYPE_CLASS_TEXT && (v == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
                (cls == InputType.TYPE_CLASS_NUMBER && v == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        val mail = cls == InputType.TYPE_CLASS_TEXT && (v == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                v == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS || v == InputType.TYPE_TEXT_VARIATION_URI)
        forceEnglish = pwd || mail
        if (pwd || mail) noSuggest = true
        lang = Prefs.s(this, "last_lang", Prefs.s(this, "default_lang", "ar"))
        if (forceEnglish) lang = "en"
        page = if (numeric) P_SYM1 else P_LETTERS
        hidePanels()
        lastCorr = null
        buildLayout()
        topBar.setSuggestions(emptyList())
        autoCap()
        updateSuggestions()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        voice.stop()
        predictors.values.forEach { it.save() }
    }

    override fun onUpdateSelection(a: Int, b: Int, c: Int, d: Int, e: Int, f: Int) {
        super.onUpdateSelection(a, b, c, d, e, f)
        if (::kv.isInitialized) updateSuggestions()
    }

    // ---------------------------------------------------------------- keyboard callbacks
    override fun onKeyPress(k: Key) = feedback.key(k)

    override fun onText(s: String) {
        val ic = currentInputConnection ?: return
        lastCorr = null
        if (s.length == 1 && !isWordChar(s[0])) finishWord(s)
        ic.commitText(s, 1)
        if (kv.shift == 1) kv.shift = 0
        autoCap()
        updateSuggestions()
    }

    override fun onCode(code: Int) {
        when (code) {
            K_DEL -> handleDelete()
            K_SPACE -> handleSpace()
            K_ENTER -> handleEnter()
            K_SHIFT -> {
                val now = SystemClock.uptimeMillis()
                kv.shift = when {
                    kv.shift == 2 -> 0
                    kv.shift == 1 && now - lastShiftTap < 350 -> 2
                    kv.shift == 1 -> 0
                    else -> 1
                }
                lastShiftTap = now
            }
            K_SYM -> { page = P_SYM1; buildLayout() }
            K_SYM2 -> { page = P_SYM2; buildLayout() }
            K_ABC -> { page = P_LETTERS; buildLayout(); autoCap() }
        }
    }

    override fun onCursorMove(steps: Int) {
        val key = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(steps)) { sendDownUpKeyEvents(key) }
    }

    override fun onLangSwitch() {
        val enabled = ArrayList<String>()
        if (Prefs.b(this, "lang_ar", true)) enabled += "ar"
        if (Prefs.b(this, "lang_en", true)) enabled += "en"
        if (enabled.size < 2) return
        lang = if (lang == "ar") "en" else "ar"
        if (!forceEnglish) Prefs.sp(this).edit().putString("last_lang", lang).apply()
        page = P_LETTERS
        buildLayout()
        autoCap()
        updateSuggestions()
    }

    // ---------------------------------------------------------------- text logic
    private fun isWordChar(c: Char) =
        Character.isLetter(c) || c == '\'' || Character.getType(c) == Character.NON_SPACING_MARK.toInt()

    private fun currentWord(): String {
        val before = currentInputConnection?.getTextBeforeCursor(40, 0)?.toString() ?: return ""
        var i = before.length
        while (i > 0 && isWordChar(before[i - 1])) i--
        return before.substring(i).trimStart('\'')
    }

    private fun prevWord(cur: String): String? {
        val before = currentInputConnection?.getTextBeforeCursor(80, 0)?.toString() ?: return null
        val rest = before.dropLast(cur.length)
        val trimmed = rest.trimEnd(' ')
        if (trimmed.length == rest.length) return null
        var i = trimmed.length
        while (i > 0 && isWordChar(trimmed[i - 1])) i--
        val w = trimmed.substring(i)
        return if (w.isEmpty()) null else w
    }

    private fun wordLang(w: String): String = when {
        w.any { it in '\u0600'..'\u06FF' } -> "ar"
        w.any { it in 'a'..'z' || it in 'A'..'Z' } -> "en"
        else -> lang
    }

    private fun predictor(l: String) = predictors.getOrPut(l) { WordPredictor(this, l) }

    private fun finishWord(sep: String) {
        val w = currentWord()
        if (w.isEmpty() || noSuggest) return
        val ic = currentInputConnection ?: return
        val p = predictor(wordLang(w))
        val prev = prevWord(w)
        if (Prefs.b(this, "autocorrect", true) && sep != "'") {
            val c = p.autocorrect(w, prev)
            if (c != null && c != w) {
                ic.deleteSurroundingText(w.length, 0)
                ic.commitText(c, 1)
                lastCorr = Triple(w, c, sep)
                if (Prefs.b(this, "learn", true)) p.learn(c, prev)
                return
            }
        }
        if (Prefs.b(this, "learn", true)) p.learn(w, prev)
    }

    private fun handleSpace() {
        val ic = currentInputConnection ?: return
        lastCorr = null
        finishWord(" ")
        val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
        if (Prefs.b(this, "double_space", true) && before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
        } else ic.commitText(" ", 1)
        autoCap()
        updateSuggestions()
    }

    private fun handleDelete() {
        val ic = currentInputConnection ?: return
        val lc = lastCorr
        if (lc != null) {
            val tail = lc.second + lc.third
            val before = ic.getTextBeforeCursor(tail.length, 0)?.toString()
            if (before == tail) {
                ic.deleteSurroundingText(tail.length, 0)
                ic.commitText(lc.first, 1)
                predictor(wordLang(lc.first)).learn(lc.first, null)
                lastCorr = null
                updateSuggestions()
                return
            }
        }
        lastCorr = null
        val sel = ic.getSelectedText(0)
        if (!sel.isNullOrEmpty()) ic.commitText("", 1) else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        autoCap()
        updateSuggestions()
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        lastCorr = null
        finishWord("\n")
        val ei = currentInputEditorInfo
        val action = ei.imeOptions and EditorInfo.IME_MASK_ACTION
        if ((ei.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 &&
            action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
        ) ic.performEditorAction(action)
        else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        autoCap()
        updateSuggestions()
    }

    private fun autoCap() {
        if (!Prefs.b(this, "autocap", true) || lang != "en" || page != P_LETTERS || kv.shift == 2) return
        val ei = currentInputEditorInfo ?: return
        val caps = currentInputConnection?.getCursorCapsMode(ei.inputType) ?: 0
        kv.shift = if (caps != 0) 1 else 0
    }

    private fun updateSuggestions() {
        if (!::topBar.isInitialized) return
        if (noSuggest || !Prefs.b(this, "suggestions", true)) { topBar.setSuggestions(emptyList()); return }
        val cur = currentWord()
        val prev = prevWord(cur)
        val l = if (cur.isEmpty()) lang else wordLang(cur)
        val p = predictor(l)
        val out = ArrayList<String>()
        if (cur.isEmpty()) {
            if (prev == null) { topBar.setSuggestions(emptyList()); return }
            p.emojiFor(prev)?.let { out += it }
            out += p.nextWords(prev, 3)
        } else {
            out += p.suggest(cur, prev, 4)
            if (!p.known(cur) && cur !in out) out.add(minOf(1, out.size), cur)
        }
        topBar.setSuggestions(out.distinct().take(3))
    }

    override fun onSuggestion(s: String) {
        val ic = currentInputConnection ?: return
        val cur = currentWord()
        val prev = prevWord(cur)
        lastCorr = null
        if (cur.isNotEmpty()) ic.deleteSurroundingText(cur.length, 0)
        val isEmoji = !Character.isLetterOrDigit(s.codePointAt(0))
        ic.commitText(if (isEmoji || !Prefs.b(this, "auto_space", true)) s else "$s ", 1)
        if (!isEmoji && Prefs.b(this, "learn", true)) predictor(wordLang(s)).learn(s, prev)
        if (kv.shift == 1) kv.shift = 0
        autoCap()
        updateSuggestions()
    }

    // ---------------------------------------------------------------- toolbar
    override fun onTool(id: Int) {
        when (id) {
            TopBar.T_EMOJI -> showEmoji()
            TopBar.T_CLIP -> showClip()
            TopBar.T_MIC -> voice.toggle(lang)
            TopBar.T_THEME -> {
                val all = Themes.all
                val i = all.indexOfFirst { it.id == theme.id }
                Prefs.sp(this).edit().putString("theme", all[(i + 1) % all.size].id).apply()
            }
            TopBar.T_ONEHAND -> {
                val next = when (Prefs.s(this, "one_hand", "off")) { "off" -> "right"; "right" -> "left"; else -> "off" }
                Prefs.sp(this).edit().putString("one_hand", next).apply()
            }
            TopBar.T_SETTINGS -> startActivity(
                Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun showEmoji() {
        voice.stop()
        val p = emoji ?: EmojiPanel(this, { insertEmoji(it) }, { handleDelete() }, { hidePanels() }).also {
            emoji = it
            holder.addView(it, FrameLayout.LayoutParams(-1, -1))
        }
        p.applyTheme(theme)
        p.show()
        clip?.visibility = View.GONE
        p.visibility = View.VISIBLE
        kv.visibility = View.INVISIBLE
    }

    private fun showClip() {
        voice.stop()
        val p = clip ?: ClipPanel(this, { currentInputConnection?.commitText(it, 1); hidePanels() }, { hidePanels() }).also {
            clip = it
            holder.addView(it, FrameLayout.LayoutParams(-1, -1))
        }
        p.applyTheme(theme)
        p.show()
        emoji?.visibility = View.GONE
        p.visibility = View.VISIBLE
        kv.visibility = View.INVISIBLE
    }

    private fun hidePanels() {
        emoji?.visibility = View.GONE
        clip?.visibility = View.GONE
        if (::kv.isInitialized) kv.visibility = View.VISIBLE
    }

    private fun insertEmoji(e: String) {
        lastCorr = null
        currentInputConnection?.commitText(e, 1)
        EmojiData.addRecent(this, e)
    }

    // ---------------------------------------------------------------- voice callbacks
    override fun onPartial(t: String) { topBar.listening = true; topBar.setStatus("🎤 $t") }

    override fun onResult(t: String) {
        val ic = currentInputConnection ?: return
        lastCorr = null
        ic.commitText("$t ", 1)
        updateSuggestions()
        if (voice.listening) topBar.setStatus("🎤 تحدّث الآن")
    }

    override fun onStatus(msg: String) {
        topBar.listening = voice.listening || msg.startsWith("🎤")
        topBar.setStatus(msg)
        ui.removeCallbacksAndMessages(null)
        if (!msg.startsWith("🎤")) ui.postDelayed({ if (!voice.listening) topBar.setStatus(null) }, 3000)
    }

    override fun onStopped() {
        topBar.listening = false
        ui.postDelayed({ if (!voice.listening) topBar.setStatus(null) }, 1500)
    }
}
