package com.alikhwa.proboard

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import java.net.HttpURLConnection
import java.net.URL

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        if (b == null) supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, SettingsFragment()).commit()
    }
}

class SettingsFragment : PreferenceFragmentCompat() {

    private val pickDict = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            try {
                val n = requireContext().contentResolver.openInputStream(it)!!.use { s -> WordPredictor.importWords(requireContext(), s) }
                toast("تم استيراد $n كلمة")
            } catch (e: Exception) { toast("فشل الاستيراد: ${e.message}") }
        }
    }
    private val pickModelAr = registerForActivityResult(ActivityResultContracts.OpenDocument()) { importModel(it, "ar") }
    private val pickModelEn = registerForActivityResult(ActivityResultContracts.OpenDocument()) { importModel(it, "en") }

    override fun onCreatePreferences(saved: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.prefs, rootKey)
        act("open_themes") { startActivity(Intent(requireContext(), ThemeActivity::class.java)) }
        act("dict_import") { pickDict.launch(arrayOf("*/*")) }
        act("dict_clear") {
            AlertDialog.Builder(requireContext()).setTitle("مسح الكلمات المتعلَّمة؟")
                .setPositiveButton("مسح") { _, _ -> WordPredictor.clearUser(requireContext()); toast("تم المسح") }
                .setNegativeButton("إلغاء", null).show()
        }
        act("model_dl_ar") { download("ar") }
        act("model_dl_en") { download("en") }
        act("model_import_ar") { pickModelAr.launch(arrayOf("*/*")) }
        act("model_import_en") { pickModelEn.launch(arrayOf("*/*")) }
        act("enable_ime") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        act("pick_ime") {
            (requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }
        act("reset_all") {
            AlertDialog.Builder(requireContext()).setTitle("إعادة ضبط كل الإعدادات؟")
                .setPositiveButton("نعم") { _, _ ->
                    Prefs.sp(requireContext()).edit().clear().apply()
                    requireActivity().recreate()
                }
                .setNegativeButton("إلغاء", null).show()
        }
        refreshModelSummaries()
    }

    private fun act(key: String, f: () -> Unit) {
        findPreference<Preference>(key)?.setOnPreferenceClickListener { f(); true }
    }

    private fun toast(s: String) = Toast.makeText(requireContext(), s, Toast.LENGTH_LONG).show()

    private fun refreshModelSummaries() {
        val c = requireContext()
        findPreference<Preference>("model_dl_ar")?.summary = if (ModelManager.has(c, "ar")) "✓ النموذج العربي جاهز" else "غير مثبّت"
        findPreference<Preference>("model_dl_en")?.summary = if (ModelManager.has(c, "en")) "✓ النموذج الإنجليزي جاهز" else "غير مثبّت"
    }

    private fun importModel(uri: Uri?, lang: String) {
        if (uri == null) return
        val ctx = requireContext().applicationContext
        val dlg = AlertDialog.Builder(requireContext()).setTitle("استيراد النموذج")
            .setMessage("جاري الاستخراج… قد يستغرق دقائق").setCancelable(false).create()
        dlg.show()
        Thread {
            try {
                ctx.contentResolver.openInputStream(uri)!!.use { ModelManager.installZip(ctx, it, lang) }
                activity?.runOnUiThread { dlg.dismiss(); toast("تم تثبيت النموذج ✓"); refreshModelSummaries() }
            } catch (e: Exception) {
                activity?.runOnUiThread { dlg.setMessage("فشل: ${e.message}"); dlg.setCancelable(true) }
            }
        }.start()
    }

    private fun download(lang: String) {
        val ctx = requireContext().applicationContext
        val url = Prefs.s(ctx, "vosk_url_$lang", "")
        val dlg = AlertDialog.Builder(requireContext()).setTitle("تحميل النموذج")
            .setMessage("جاري الاتصال…").setCancelable(false).create()
        dlg.show()
        Thread {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.connect()
                if (conn.responseCode != 200) throw java.io.IOException("HTTP ${conn.responseCode}")
                val input = CountingInput(conn.inputStream) { n ->
                    activity?.runOnUiThread { dlg.setMessage("تم تحميل ${n / (1024 * 1024)} MB…") }
                }
                input.use { ModelManager.installZip(ctx, it, lang) }
                activity?.runOnUiThread { dlg.dismiss(); toast("تم تثبيت النموذج ✓"); refreshModelSummaries() }
            } catch (e: Exception) {
                activity?.runOnUiThread { dlg.setMessage("فشل: ${e.message}\nتأكد من الرابط أو استورد الملف يدوياً."); dlg.setCancelable(true) }
            }
        }.start()
    }
}
