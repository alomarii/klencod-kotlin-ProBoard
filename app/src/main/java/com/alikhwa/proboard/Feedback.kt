package com.alikhwa.proboard

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator

class Feedback(private val ctx: Context) {
    @Suppress("DEPRECATION")
    private val vib = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Suppress("DEPRECATION")
    fun key(k: Key) {
        if (Prefs.b(ctx, "vibrate", true)) {
            val ms = Prefs.i(ctx, "vibrate_ms", 14).toLong().coerceAtLeast(1)
            val amp = Prefs.i(ctx, "vibrate_strength", 120).coerceIn(1, 255)
            try {
                if (Build.VERSION.SDK_INT >= 26) vib?.vibrate(VibrationEffect.createOneShot(ms, amp))
                else vib?.vibrate(ms)
            } catch (_: Exception) {}
        }
        if (Prefs.b(ctx, "sound", false)) {
            val fx = when (k.code) {
                K_DEL -> AudioManager.FX_KEYPRESS_DELETE
                K_SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                K_ENTER -> AudioManager.FX_KEYPRESS_RETURN
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
            am.playSoundEffect(fx, Prefs.i(ctx, "sound_volume", 50) / 100f)
        }
    }
}
