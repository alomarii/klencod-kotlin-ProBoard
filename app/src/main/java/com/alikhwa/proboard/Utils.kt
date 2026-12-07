package com.alikhwa.proboard

import android.content.Context
import android.content.SharedPreferences
import android.util.TypedValue
import androidx.preference.PreferenceManager

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density
fun Context.spx(v: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

object Prefs {
    private var cached: SharedPreferences? = null
    fun sp(c: Context): SharedPreferences =
        cached ?: PreferenceManager.getDefaultSharedPreferences(c.applicationContext).also { cached = it }

    fun i(c: Context, k: String, d: Int): Int = try { sp(c).getInt(k, d) } catch (e: ClassCastException) { d }
    fun b(c: Context, k: String, d: Boolean): Boolean = try { sp(c).getBoolean(k, d) } catch (e: ClassCastException) { d }
    fun s(c: Context, k: String, d: String): String = try { sp(c).getString(k, d) ?: d } catch (e: ClassCastException) { d }
}
