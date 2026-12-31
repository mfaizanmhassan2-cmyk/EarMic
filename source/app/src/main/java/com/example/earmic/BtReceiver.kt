package com.example.earmic

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class BtReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (Mode.get(c) == Mode.OFF) return
        try {
            val service = Intent(c, MicService::class.java)
            if (i.action == Intent.ACTION_BOOT_COMPLETED) {
                val keep = c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("keepAlive", true)
                if (keep || Devices.connectedNow(c)) {
                    Diag.add(c, "boot: earphones already connected, starting")
                    c.startForegroundService(service)
                }
                return
            }
            @Suppress("DEPRECATION")
            val device = if (Build.VERSION.SDK_INT >= 33)
                i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            else i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            if (!Devices.matches(c, device)) return
            if (i.action == BluetoothDevice.ACTION_ACL_CONNECTED) {
                c.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
                    .putString("lastConnected", device?.address)
                    .putString("lastConnectedName", try { device?.name } catch (e: Exception) { null }).apply()
                Diag.add(c, "earphones connected: starting")
                c.startForegroundService(service)
            } else if (i.action == BluetoothDevice.ACTION_ACL_DISCONNECTED) {
                if (c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("keepAlive", true)) {
                    Diag.add(c, "earphones disconnected: staying ready")
                } else {
                    Diag.add(c, "earphones disconnected: stopping")
                    c.stopService(service)
                }
            }
        } catch (e: Exception) {
            Diag.add(c, "auto-start problem: $e")
        }
    }
}
