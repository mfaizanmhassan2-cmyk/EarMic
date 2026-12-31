package com.example.earmic

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

// Everything that differs between Android 12+ (current method) and older Android (Bluetooth call-audio method)
object Compat {
    // True on Android 11 and older
    val legacy: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S

    fun hasBt(c: Context): Boolean = legacy ||
        c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    // Bluetooth call-audio routes the phone offers right now
    fun routes(am: AudioManager): List<AudioDeviceInfo> =
        if (!legacy) am.availableCommunicationDevices
        else am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }

    fun isHuawei(): Boolean = Build.MANUFACTURER.lowercase() in listOf("huawei", "honor")
}
