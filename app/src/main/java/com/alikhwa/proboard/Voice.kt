package com.alikhwa.proboard

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

object ModelManager {
    fun dir(ctx: Context, lang: String) = File(ctx.filesDir, "models/$lang")

    fun has(ctx: Context, lang: String) = File(dir(ctx, lang), "am").isDirectory

    /** Extracts a Vosk model zip (any top-level folder name) into models/<lang>. */
    fun installZip(ctx: Context, input: InputStream, lang: String) {
        val tmp = File(ctx.filesDir, "models/tmp_$lang")
        tmp.deleteRecursively()
        tmp.mkdirs()
        val tmpPath = tmp.canonicalPath
        ZipInputStream(input.buffered()).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                val out = File(tmp, e.name)
                if (!out.canonicalPath.startsWith(tmpPath)) throw SecurityException("bad zip entry")
                if (e.isDirectory) out.mkdirs()
                else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { zis.copyTo(it) }
                }
                e = zis.nextEntry
            }
        }
        val root = tmp.walkTopDown().firstOrNull { it.isDirectory && File(it, "am").isDirectory }
            ?: throw IllegalStateException("الملف ليس نموذج Vosk صالحاً")
        val target = dir(ctx, lang)
        target.deleteRecursively()
        target.parentFile?.mkdirs()
        if (!root.renameTo(target)) {
            root.copyRecursively(target, true)
        }
        tmp.deleteRecursively()
    }
}

class CountingInput(i: InputStream, private val cb: (Long) -> Unit) : FilterInputStream(i) {
    private var n = 0L
    private var lastMb = -1L
    private fun bump(r: Int) {
        if (r > 0) {
            n += r
            val mb = n / (1024 * 1024)
            if (mb != lastMb) { lastMb = mb; cb(n) }
        }
    }
    override fun read(): Int { val r = super.read(); if (r >= 0) bump(1); return r }
    override fun read(b: ByteArray, off: Int, len: Int): Int { val r = super.read(b, off, len); bump(r); return r }
}

class VoiceInput(private val ctx: Context, private val cb: Callback) {

    interface Callback {
        fun onPartial(t: String)
        fun onResult(t: String)
        fun onStatus(msg: String)
        fun onStopped()
    }

    private val main = Handler(Looper.getMainLooper())
    private var service: SpeechService? = null
    private var model: Model? = null
    private var modelLang: String? = null
    private var sys: SpeechRecognizer? = null
    var listening = false
        private set
    private var loading = false

    fun toggle(lang: String) { if (listening || loading) stop() else start(lang) }

    fun start(lang: String) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ctx.startActivity(Intent(ctx, VoicePermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            cb.onStatus("امنح إذن المايكروفون ثم اضغط الميكروفون")
            return
        }
        val engine = Prefs.s(ctx, "voice_engine", "vosk")
        if (engine == "vosk") {
            if (ModelManager.has(ctx, lang)) startVosk(lang)
            else {
                cb.onStatus("لا يوجد نموذج صوتي – حمّله من الإعدادات")
                startSystem(lang)
            }
        } else startSystem(lang)
    }

    private fun startVosk(lang: String) {
        loading = true
        cb.onStatus("جاري تجهيز النموذج…")
        Thread {
            try {
                if (model == null || modelLang != lang) {
                    model?.close()
                    model = Model(ModelManager.dir(ctx, lang).absolutePath)
                    modelLang = lang
                }
                main.post {
                    try {
                        service?.shutdown()
                        val rec = Recognizer(model, 16000f)
                        val s = SpeechService(rec, 16000f)
                        service = s
                        s.startListening(listener)
                        listening = true
                        loading = false
                        cb.onStatus("🎤 تحدّث الآن")
                    } catch (e: Exception) {
                        loading = false
                        cb.onStatus("خطأ: ${e.message}")
                        cb.onStopped()
                    }
                }
            } catch (e: Throwable) {
                main.post { loading = false; cb.onStatus("تعذر تحميل النموذج: ${e.message}"); cb.onStopped() }
            }
        }.start()
    }

    private val listener = object : RecognitionListener {
        override fun onPartialResult(h: String?) {
            val t = parse(h, "partial")
            if (t.isNotBlank()) cb.onPartial(t)
        }
        override fun onResult(h: String?) {
            val t = parse(h, "text")
            if (t.isNotBlank()) cb.onResult(t)
        }
        override fun onFinalResult(h: String?) {
            val t = parse(h, "text")
            if (t.isNotBlank()) cb.onResult(t)
        }
        override fun onError(e: Exception?) { cb.onStatus("خطأ: ${e?.message}"); stop() }
        override fun onTimeout() { stop() }
    }

    private fun parse(h: String?, key: String): String =
        try { JSONObject(h ?: "{}").optString(key, "") } catch (_: Exception) { "" }

    private fun startSystem(lang: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) { cb.onStatus("لا يوجد محرك تعرّف على الصوت في الجهاز"); cb.onStopped(); return }
        val r = SpeechRecognizer.createSpeechRecognizer(ctx)
        sys = r
        r.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) { listening = true; cb.onStatus("🎤 تحدّث الآن") }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(code: Int) { cb.onStatus("تعذّر التعرف على الصوت ($code)"); stop() }
            override fun onResults(b: Bundle?) {
                b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { cb.onResult(it) }
                stop()
            }
            override fun onPartialResults(b: Bundle?) {
                b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { cb.onPartial(it) }
            }
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (lang == "ar") "ar-SA" else "en-US")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        r.startListening(i)
    }

    fun stop() {
        try { service?.stop() } catch (_: Exception) {}
        try { sys?.stopListening(); sys?.destroy() } catch (_: Exception) {}
        sys = null
        listening = false
        loading = false
        cb.onStopped()
    }

    fun release() {
        stop()
        try { service?.shutdown() } catch (_: Exception) {}
        service = null
        model?.close()
        model = null
    }
}

class VoicePermissionActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 23) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        else finish()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        finish()
    }
}
