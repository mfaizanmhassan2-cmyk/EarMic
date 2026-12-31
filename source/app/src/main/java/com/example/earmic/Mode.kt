package com.example.earmic

import android.content.Context
import android.content.Intent

object Mode {
    const val OFF = "off"
    const val AUTO = "auto"
    const val ON = "on"

    fun get(c: Context): String =
        c.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("mode", AUTO) ?: AUTO

    fun next(m: String) = when (m) { OFF -> AUTO; AUTO -> ON; else -> OFF }

    fun set(c: Context, m: String) {
        c.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("mode", m).apply()
        val svc = Intent(c, MicService::class.java)
        try {
            if (m == OFF) c.stopService(svc) else c.startForegroundService(svc)
        } catch (e: Exception) {
            Diag.add(c, "could not change mode: $e")
        }
        MicTile.refresh(c)
    }
}
