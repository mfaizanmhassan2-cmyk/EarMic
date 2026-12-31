package com.example.earmic

import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

object Devices {
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // Devices the user left out. Exclusion always wins over "chosen" and "preferred".
    fun excludedRaw(c: Context): Set<String> =
        prefs(c).getStringSet("excluded", emptySet()) ?: emptySet()

    fun excluded(c: Context): Set<String> = excludedRaw(c)

    fun isExcluded(c: Context, address: String?): Boolean =
        address != null && excludedRaw(c).any { it.equals(address, true) }

    private fun excludedNames(c: Context): Set<String> = try {
        val adapter = c.getSystemService(BluetoothManager::class.java)?.adapter
        adapter?.bondedDevices?.filter { isExcluded(c, it.address) }
            ?.mapNotNull { it.name?.lowercase() }?.toSet() ?: emptySet()
    } catch (e: Exception) { emptySet() }

    private fun isExcludedRoute(c: Context, d: AudioDeviceInfo): Boolean {
        if (excludedRaw(c).isEmpty()) return false
        if (isExcluded(c, d.address)) return true
        val n = d.productName?.toString()?.lowercase()
        return n != null && n != Build.MODEL.lowercase() && excludedNames(c).contains(n)
    }

    fun selected(c: Context): Set<String> =
        (prefs(c).getStringSet("devices", emptySet()) ?: emptySet()).filter { !isExcluded(c, it) }.toSet()

    // "any" = every Bluetooth audio device; "chosen" = only the ticked ones
    fun restricted(c: Context): Boolean {
        val m = prefs(c).getString("devMode", null) ?: if (selected(c).isNotEmpty()) "chosen" else "any"
        return m == "chosen"
    }

    // Earphones Android reports as connected (music or call profile). Refreshed by the service.
    @Volatile var connected: List<BluetoothDevice> = emptyList()
    @Volatile var connectedKnown = false

    fun refreshConnected(c: Context, done: () -> Unit) {
        val adapter = try { c.getSystemService(BluetoothManager::class.java)?.adapter } catch (e: Exception) { null }
        if (adapter == null) return
        val found = LinkedHashMap<String, BluetoothDevice>()
        var pending = 2
        fun finish() {
            pending--
            if (pending == 0) { connected = found.values.toList(); connectedKnown = true; done() }
        }
        for (profile in listOf(BluetoothProfile.HEADSET, BluetoothProfile.A2DP)) {
            var handled = false
            try {
                val ok = adapter.getProfileProxy(c, object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                        if (handled) return
                        handled = true
                        try { proxy.connectedDevices.forEach { found[it.address] = it } } catch (e: Exception) { }
                        try { adapter.closeProfileProxy(p, proxy) } catch (e: Exception) { }
                        finish()
                    }
                    override fun onServiceDisconnected(p: Int) {}
                }, profile)
                if (!ok) { handled = true; finish() }
            } catch (e: Exception) { if (!handled) { handled = true; finish() } }
        }
    }

    // The user's priority list: addresses, first = tried first. Older versions stored one "preferred".
    fun order(c: Context): List<String> {
        val p = prefs(c)
        val s = p.getString("order", null)
        if (!s.isNullOrBlank()) return s.split(",").filter { it.isNotBlank() }
        val one = p.getString("preferred", null)
        return if (one.isNullOrBlank()) emptyList() else listOf(one)
    }

    fun rank(order: List<String>, address: String?): Int {
        if (address == null) return Int.MAX_VALUE
        val i = order.indexOfFirst { it.equals(address, true) }
        return if (i < 0) Int.MAX_VALUE else i
    }

    // Name of the earphones in use: the chosen / preferred one if several are connected
    fun activeName(c: Context): String? {
        val conn = connected.filter { !isExcluded(c, it.address) }
        val candidates = if (restricted(c)) conn.filter { inSelection(c, it.address) } else conn
        if (candidates.isEmpty()) return null
        val ord = order(c)
        val hit = candidates.minByOrNull { rank(ord, it.address) } ?: candidates.first()
        val n = try { hit.name } catch (e: Exception) { null }
        return if (n.isNullOrBlank()) "Bluetooth earphones" else n
    }

    fun isBt(type: Int) =
        type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || type == AudioDeviceInfo.TYPE_BLE_HEADSET

    private fun inSelection(c: Context, address: String?): Boolean =
        address != null && selected(c).any { it.equals(address, true) }

    // Should this connecting device start EarMic?
    fun matches(c: Context, d: BluetoothDevice?): Boolean {
        if (d == null) return false
        if (isExcluded(c, d.address)) return false
        if (!restricted(c)) return true
        return inSelection(c, d.address)
    }

    // With several earphones connected, follow the "Preferred" or "Latest connected" setting
    fun pick(c: Context, am: AudioManager): AudioDeviceInfo? {
        // Android may report the call route with a blank address, so it can't be matched to a device.
        // If the only Bluetooth devices connected are ones the user left out, do not switch at all.
        if (connectedKnown && connected.isNotEmpty() && connected.none { !isExcluded(c, it.address) }) return null
        val all = Compat.routes(am).filter { isBt(it.type) && !isExcludedRoute(c, it) }
        val chosen = all.filter { inSelection(c, it.address) }
        // Android's route addresses do not always match the paired device's address, so when the
        // chosen earphones are connected by the profile check, use the available Bluetooth routes
        val chosenConnected = connected.any { inSelection(c, it.address) }
        val pool = if (!restricted(c)) all
            else if (chosen.isNotEmpty()) chosen
            else if (chosenConnected || !connectedKnown) all
            else emptyList()
        if (pool.size > 1) {
            // Go down the user's list: the first connected, not excluded device wins
            val ord = order(c)
            val top = connected.filter { !isExcluded(c, it.address) &&
                    (!restricted(c) || inSelection(c, it.address)) }
                .minByOrNull { rank(ord, it.address) }
            if (top != null) {
                val byAddress = pool.firstOrNull { it.address.equals(top.address, true) }
                if (byAddress != null) return byAddress
                val topName = try { top.name?.lowercase() } catch (e: Exception) { null }
                val byName = pool.firstOrNull { topName != null && it.productName?.toString()?.lowercase() == topName }
                if (byName != null) return byName
            }
            val byRank = pool.filter { rank(ord, it.address) < Int.MAX_VALUE }.minByOrNull { rank(ord, it.address) }
            if (byRank != null) return byRank
        }
        return pool.firstOrNull()
    }

    // Real name of the earphones (Android reports the phone's model for some Bluetooth routes)
    fun nameOf(c: Context, d: AudioDeviceInfo?): String? {
        if (d == null) return null
        try {
            val adapter = c.getSystemService(BluetoothManager::class.java)?.adapter
            val n = adapter?.bondedDevices?.firstOrNull { it.address.equals(d.address, true) }?.name
            if (!n.isNullOrBlank()) return n
        } catch (e: Exception) { }
        val p = d.productName?.toString()
        if (!p.isNullOrBlank() && p != Build.MODEL) return p
        // Name saved when the earphones connected
        val saved = prefs(c).getString("lastConnectedName", null)
        return if (!saved.isNullOrBlank() && !excludedNames(c).contains(saved.lowercase())) saved
            else "Bluetooth earphones"
    }

    fun connectedNow(c: Context): Boolean {
        val am = c.getSystemService(AudioManager::class.java)
        val all = Compat.routes(am).filter { isBt(it.type) && !isExcludedRoute(c, it) }
        if (Compat.legacy) return (!restricted(c) && all.isNotEmpty()) || connected.any { matches(c, it) }
        return if (!restricted(c)) all.isNotEmpty()
            else all.any { inSelection(c, it.address) } || connected.any { inSelection(c, it.address) }
    }
}
