package com.example.earmic

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Diag {
    fun add(c: Context, msg: String) {
        val p = c.getSharedPreferences("diag", Context.MODE_PRIVATE)
        val t = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val lines = (p.getString("log", "") ?: "").split("\n").filter { it.isNotBlank() }.takeLast(9) + "$t $msg"
        p.edit().putString("log", lines.joinToString("\n")).commit()
    }

    fun read(c: Context): String =
        c.getSharedPreferences("diag", Context.MODE_PRIVATE).getString("log", "(empty)") ?: "(empty)"
}
