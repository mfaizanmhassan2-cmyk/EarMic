package com.example.earmic

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object Haptics {
    fun level(c: Context): Int =
        c.getSharedPreferences("settings", Context.MODE_PRIVATE).getInt("vibe", 10)

    fun hasAmplitude(c: Context): Boolean =
        c.getSystemService(Vibrator::class.java)?.hasAmplitudeControl() == true

    // level 0..100, 0 = off. A very short, light tick.
    @Suppress("DEPRECATION")
    fun buzz(c: Context, level: Int) {
        if (level <= 0) return
        try {
            val managed: Vibrator? = if (Build.VERSION.SDK_INT >= 31)
                c.getSystemService(VibratorManager::class.java)?.defaultVibrator else null
            val v = managed ?: c.getSystemService(Vibrator::class.java) ?: return
            val effect = if (v.hasAmplitudeControl()) {
                val amp = (level * 255 / 100).coerceIn(1, 255)
                VibrationEffect.createOneShot(20L + level / 4, amp)
            } else if (Build.VERSION.SDK_INT >= 29) {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
            } else {
                VibrationEffect.createOneShot(25L, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            v.vibrate(effect, attrs)
            Diag.add(c, "buzz level $level")
        } catch (e: Exception) {
            Diag.add(c, "vibrate failed: $e")
        }
    }
}
