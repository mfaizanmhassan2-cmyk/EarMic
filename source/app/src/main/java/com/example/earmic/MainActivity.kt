package com.example.earmic

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.ClipData
import android.content.ComponentName
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.text.InputFilter
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.SeekBar
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {
    private class Item(val name: String, val done: Boolean, val action: () -> Unit)

    private val ui = Handler(Looper.getMainLooper())
    private val modes = listOf(Mode.OFF to "Off", Mode.AUTO to "Auto", Mode.ON to "Always on")
    private val positions = listOf("top_left" to "Top left", "top_center" to "Top center",
        "top_right" to "Top right", "bottom_left" to "Bottom left", "bottom" to "Bottom center",
        "bottom_right" to "Bottom right")
    private val delays = listOf("500" to "0.5 s", "1000" to "1 s", "2000" to "2 s", "3000" to "3 s")
    private val modeSegs = mutableListOf<TextView>()
    private val posSegs = mutableListOf<TextView>()
    private val delaySegs = mutableListOf<TextView>()
    private lateinit var info: TextView
    private lateinit var details: TextView
    private lateinit var setupCard: LinearLayout
    private val devSegs = mutableListOf<TextView>()
    private lateinit var warnLine: TextView
    private lateinit var devBox: LinearLayout
    private lateinit var exclBox: LinearLayout
    private var exclSig = ""
    private var devSig = ""
    private lateinit var multiBox: LinearLayout
    private var multiSig = ""
    private var setupSig = ""
    private val bg = Color.rgb(18, 19, 22)
    private val card = Color.rgb(30, 32, 37)
    private val accent = Color.rgb(59, 130, 246)

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()
    private fun prefs() = getSharedPreferences("settings", MODE_PRIVATE)

    private fun shape(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun tr(s: String) = L.t(this, s)

    private fun label(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = tr(t)
        textDirection = View.TEXT_DIRECTION_LTR
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
    }

    private fun block(top: Int = 0) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }

    private fun button(text: String, onClick: () -> Unit) = label(text, 15f, Color.WHITE).apply {
        gravity = Gravity.CENTER
        background = shape(Color.TRANSPARENT, dp(26), Color.DKGRAY)
        setPadding(dp(12), dp(14), dp(12), dp(14))
        layoutParams = block(12)
        setOnClickListener { onClick() }
    }

    private fun segmented(items: List<Pair<String, String>>, segs: MutableList<TextView>,
                          size: Float, pad: Int, onPick: (String) -> Unit): LinearLayout {
        val track = LinearLayout(this).apply {
            background = shape(card, dp(30))
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        for ((key, name) in items) {
            val seg = label(name, size, Color.GRAY, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(pad), 0, dp(pad))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { onPick(key) }
            }
            segs.add(seg)
            track.addView(seg)
        }
        return track
    }

    private fun styleSegs(segs: List<TextView>, keys: List<String>, selected: String) {
        segs.forEachIndexed { i, s ->
            val on = keys[i] == selected
            s.background = if (on) shape(accent, dp(26)) else null
            s.setTextColor(if (on) Color.WHITE else Color.GRAY)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            if (details.visibility == View.VISIBLE) details.text = describe()
            ui.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                android.app.NotificationChannel("mic3", "EarMic (silent, no status bar icon)",
                    NotificationManager.IMPORTANCE_MIN))
            if (hasBt()) restartService()
        } catch (e: Exception) { Diag.add(this, "start on open failed: $e") }
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val ask = ArrayList<String>()
        if (!Compat.legacy) ask.add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= 33) ask.add("android.permission.POST_NOTIFICATIONS")
        if (ask.isNotEmpty()) requestPermissions(ask.toTypedArray(), 1)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(56), dp(20), dp(32))
        }
        // Never mirror the layout, whatever the language
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(label("EarMic", 34f, Color.WHITE, true))
        titleCol.addView(label("${tr("Version")} ${versionName()}", 13f, Color.GRAY)
            .apply { setPadding(dp(2), 0, 0, dp(4)) })
        header.addView(titleCol)
        root.addView(header)
        warnLine = label("", 14f, Color.rgb(255, 193, 7)).apply {
            visibility = View.GONE
            setPadding(0, dp(12), 0, 0)
        }
        root.addView(warnLine)
        info = label("", 15f, Color.LTGRAY).apply { setPadding(0, dp(8), 0, dp(24)) }
        root.addView(info)
        root.addView(segmented(modes, modeSegs, 16f, 16) { choose(it) })
        root.addView(label("Yellow dot: switching to your earphones.\nGreen dot: ready to talk.", 13f, Color.GRAY)
            .apply { setPadding(0, dp(16), 0, dp(8)) })

        setupCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(card, dp(20))
            setPadding(dp(18), dp(16), dp(18), dp(16))
            layoutParams = block(16)
        }
        root.addView(setupCard)

        if (Compat.isHuawei()) {
            val hw = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = shape(card, dp(20))
                setPadding(dp(18), dp(16), dp(18), dp(16))
                layoutParams = block(12)
            }
            hw.addView(label("Huawei phone", 17f, Color.WHITE, true))
            hw.addView(label("Huawei closes background apps aggressively. In Battery, App launch, find EarMic, " +
                "switch to Manage manually and allow Auto-launch, Secondary launch and Run in background.",
                13f, Color.LTGRAY).apply { setPadding(0, dp(6), 0, 0) })
            hw.addView(button("Open Huawei battery settings") { openHuaweiPower() })
            root.addView(hw)
        }

        root.addView(label("Start EarMic for", 14f, Color.GRAY).apply { setPadding(0, dp(24), 0, dp(4)) })
        root.addView(segmented(listOf("any" to "Any sound device", "chosen" to "Chosen earphones"),
            devSegs, 14f, 14) { m ->
            prefs().edit().putString("devMode", m).apply(); pokeService()
            refresh()
        })
        devBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(devBox)
        exclBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(exclBox)
        multiBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(multiBox)

        val keepSub = label("", 12f, Color.GRAY).apply { setPadding(0, dp(2), 0, 0) }
        fun keepText() {
            keepSub.text = tr(if (prefs().getBoolean("keepAlive", true))
                "EarMic stays ready even when your earphones are away, so it never misses them coming back. The notification stays."
            else "EarMic stops when your earphones disconnect and the notification goes away. It may miss them coming back on some phones.")
        }
        val keepSwitch = Switch(this).apply {
            isChecked = prefs().getBoolean("keepAlive", true)
            setOnCheckedChangeListener { _, on ->
                prefs().edit().putBoolean("keepAlive", on).apply()
                keepText()
                try {
                    if (on && Mode.get(this@MainActivity) != Mode.OFF)
                        startForegroundService(Intent(this@MainActivity, MicService::class.java))
                    else if (!on && !Devices.connectedNow(this@MainActivity))
                        stopService(Intent(this@MainActivity, MicService::class.java))
                    else pokeService()
                } catch (e: Exception) { }
            }
        }
        val keepBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(24), 0, dp(4))
        }
        if (L.isAr(this)) {
            keepBox.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(keepSwitch)
                addView(label("Keep waiting in the background for earphones", 16f, Color.WHITE).apply {
                    textDirection = View.TEXT_DIRECTION_RTL
                    gravity = Gravity.RIGHT
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
            })
            keepSub.textDirection = View.TEXT_DIRECTION_RTL
            keepSub.gravity = Gravity.RIGHT
        } else {
            keepSwitch.apply {
                text = tr("Keep waiting in the background for earphones")
                textDirection = View.TEXT_DIRECTION_LTR
                setTextColor(Color.WHITE)
                textSize = 16f
            }
            keepBox.addView(keepSwitch)
        }
        keepBox.addView(keepSub)
        keepText()
        root.addView(keepBox)

        root.addView(label("Dot position", 14f, Color.GRAY).apply { setPadding(0, dp(24), 0, dp(8)) })
        val posTrack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(card, dp(30))
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        for (r in 0..1) {
            val rowView = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in 0..2) {
                val (key, name) = positions[r * 3 + i]
                val seg = label(name, 13f, Color.GRAY, true).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, dp(14), 0, dp(14))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        prefs().edit().putString("pos", key).apply()
                        if (MicService.running) try {
                            startForegroundService(Intent(this@MainActivity, MicService::class.java))
                        } catch (e: Exception) { }
                        refresh()
                    }
                }
                posSegs.add(seg)
                rowView.addView(seg)
            }
            posTrack.addView(rowView)
        }
        root.addView(posTrack)

        root.addView(label("Stop delay after recording ends", 14f, Color.GRAY).apply { setPadding(0, dp(24), 0, dp(8)) })
        root.addView(segmented(delays, delaySegs, 14f, 12) { v ->
            prefs().edit().putLong("stopDelay", v.toLong()).apply()
            refresh()
        })

        root.addView(label("Vibration when ready (0 = off)", 14f, Color.GRAY).apply { setPadding(0, dp(24), 0, dp(8)) })
        val vibeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val seek = SeekBar(this).apply {
            max = 100
            progress = Haptics.level(this@MainActivity)
            progressTintList = ColorStateList.valueOf(accent)
            thumbTintList = ColorStateList.valueOf(accent)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val box = EditText(this).apply {
            setText(Haptics.level(this@MainActivity).toString())
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(3))
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = shape(card, dp(14))
            setPadding(dp(8), dp(10), dp(8), dp(10))
            imeOptions = EditorInfo.IME_ACTION_DONE
            layoutParams = LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { marginStart = dp(12) }
        }
        fun setLevel(v: Int, sample: Boolean) {
            val level = v.coerceIn(0, 100)
            prefs().edit().putInt("vibe", level).apply()
            if (seek.progress != level) seek.progress = level
            if (box.text.toString() != level.toString()) box.setText(level.toString())
            if (sample) Haptics.buzz(this, level)
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) box.setText(p.toString())
            }
            override fun onStartTrackingTouch(s: SeekBar?) { }
            override fun onStopTrackingTouch(s: SeekBar?) { setLevel(s?.progress ?: 0, true) }
        })
        box.setOnEditorActionListener { _, _, _ ->
            setLevel(box.text.toString().toIntOrNull() ?: 0, true)
            true
        }
        box.setOnFocusChangeListener { _, has ->
            if (!has) setLevel(box.text.toString().toIntOrNull() ?: 0, false)
        }
        vibeRow.addView(seek)
        vibeRow.addView(box)
        root.addView(vibeRow)
        root.addView(label(if (Haptics.hasAmplitude(this))
            "Move the slider or type a number to feel it. Higher is stronger."
        else "This phone can't change vibration strength: any value above 0 gives its standard tick.",
            12f, Color.GRAY).apply { setPadding(0, dp(8), 0, 0) })

        val videoSwitch = Switch(this).apply {
            isChecked = prefs().getBoolean("ignoreVideo", false)
            setOnCheckedChangeListener { _, on -> prefs().edit().putBoolean("ignoreVideo", on).apply() }
        }
        if (L.isAr(this)) {
            // Arabic only: switch on the left, words on the right
            root.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(24), 0, dp(4))
                addView(videoSwitch)
                addView(label("Ignore video recording", 16f, Color.WHITE).apply {
                    textDirection = View.TEXT_DIRECTION_RTL
                    gravity = Gravity.RIGHT
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
            })
        } else {
            videoSwitch.apply {
                text = tr("Ignore video recording")
                textDirection = View.TEXT_DIRECTION_LTR
                setTextColor(Color.WHITE)
                textSize = 16f
                setPadding(0, dp(24), 0, dp(4))
            }
            root.addView(videoSwitch)
        }

        root.addView(button("Notification settings (turn on Minimize)") {
            try {
                startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, "mic3"))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        })
        root.addView(label("On the page that opens, switch on Minimize so the notification stays one line.",
            12f, Color.GRAY).apply { setPadding(dp(4), dp(8), dp(4), 0) })
        root.addView(button("Open phone's app settings") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        details = label("", 12f, Color.GRAY).apply {
            visibility = View.GONE
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(16), 0, 0)
            setTextIsSelectable(true)
        }
        root.addView(button("Show details") {
            details.visibility = if (details.visibility == View.GONE) View.VISIBLE else View.GONE
        })
        val copy = button("Copy log") { }
        copy.setOnClickListener {
            getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("EarMic log", describe()))
            copy.text = tr("Copied")
            ui.postDelayed({ copy.text = tr("Copy log") }, 1500)
        }
        root.addView(copy)
        root.addView(button("Check for updates") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ashes-remain/EarMic/releases")))
        })
        root.addView(details)
        setContentView(ScrollView(this).apply { setBackgroundColor(bg); addView(root) })
        tick.run()
    }

    // Language switch in the top bar, top right
    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menu.add(0, 1, 0, if (L.isAr(this)) "English" else "العربية")
            .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        if (item.itemId != 1) return super.onOptionsItemSelected(item)
        prefs().edit().putString("lang", if (L.isAr(this)) "en" else "ar").apply()
        try { restartService() } catch (e: Exception) { }
        MicTile.refresh(this)
        recreate()
        return true
    }

    // Tell a running service that a setting changed, so the notification and routing follow
    private fun pokeService() {
        try { if (MicService.running) startForegroundService(Intent(this, MicService::class.java)) }
        catch (e: Exception) { }
    }

    // Fresh start of the service so it picks up permissions and the connected earphones
    private fun restartService() {
        if (Mode.get(this) == Mode.OFF) return
        stopService(Intent(this, MicService::class.java))
        startForegroundService(Intent(this, MicService::class.java))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        try { if (hasBt()) restartService() } catch (e: Exception) { Diag.add(this, "restart failed: $e") }
        refresh()
    }

    private fun openHuaweiPower() {
        val pages = listOf(
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"))
        for (cn in pages) {
            try { startActivity(Intent().setComponent(cn)); return } catch (e: Exception) { }
        }
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        } catch (e: Exception) { }
    }

    private fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (e: Exception) { "?" }

    private fun hasBt() = Compat.hasBt(this)

    private fun askBt() {
        if (!Compat.legacy) requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
    }

    private fun choose(m: String) {
        if (m != Mode.OFF && !hasBt()) {
            askBt()
            return
        }
        Mode.set(this, m)
        refresh()
    }

    private fun setupItems(): List<Item> {
        val nm = getSystemService(NotificationManager::class.java)
        val pm = getSystemService(PowerManager::class.java)
        return listOf(
            Item("Bluetooth permission", hasBt(),
                { askBt() }),
            Item("Notifications", nm.areNotificationsEnabled(),
                { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }),
            Item("Status dot (display over other apps)", Settings.canDrawOverlays(this),
                { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }),
            Item("Keep running in the background", pm.isIgnoringBatteryOptimizations(packageName),
                {
                    try {
                        startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:$packageName")))
                    } catch (e: Exception) {
                        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                })
        )
    }

    private fun row(item: Item): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(8), 0, dp(8))
        addView(label(item.name, 15f, Color.WHITE).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        addView(if (item.done) label("\u2713", 20f, accent, true)
        else label("Allow", 14f, Color.WHITE, true).apply {
            background = shape(accent, dp(18))
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { item.action() }
        })
    }

    private fun rebuildSetup() {
        val items = setupItems()
        val sig = items.joinToString { it.done.toString() }
        if (sig == setupSig) return
        setupSig = sig
        setupCard.removeAllViews()
        if (items.all { it.done }) { setupCard.visibility = View.GONE; return }
        setupCard.visibility = View.VISIBLE
        setupCard.addView(label("Finish setup", 17f, Color.WHITE, true))
        items.forEach { setupCard.addView(row(it)) }
        setupCard.addView(label("Your phone may have its own battery switches too: in the app's settings (button below) " +
            "turn on Autostart and set Battery to No restrictions.", 12f, Color.GRAY)
            .apply { setPadding(0, dp(8), 0, 0) })
    }

    private fun bondedAudio(): List<BluetoothDevice> {
        if (!hasBt()) return emptyList()
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return adapter.bondedDevices.filter {
            it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
        }
    }

    // Every paired Bluetooth device (earphones and speakers first), so a PC or watch can be left out too
    private fun bondedEverything(): List<BluetoothDevice> {
        if (!hasBt()) return emptyList()
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return adapter.bondedDevices.sortedBy {
            if (it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO) 0 else 1
        }
    }

    private fun chooseDevices() {
        if (!hasBt()) {
            askBt()
            return
        }
        val list = bondedAudio()
        if (list.isEmpty()) {
            AlertDialog.Builder(this).setTitle(tr("No earphones found"))
                .setMessage(tr("Pair your earphones in Bluetooth settings first."))
                .setPositiveButton(tr("OK"), null).show()
            return
        }
        val chosen = Devices.selected(this)
        val checked = BooleanArray(list.size) { i -> chosen.any { it.equals(list[i].address, true) } }
        AlertDialog.Builder(this).setTitle(tr("Start EarMic for"))
            .setMultiChoiceItems(list.map { it.name ?: it.address }.toTypedArray(), checked) { _, i, on -> checked[i] = on }
            .setPositiveButton(tr("Save")) { _, _ ->
                val set = list.filterIndexed { i, _ -> checked[i] }.map { it.address }.toSet()
                prefs().edit().putStringSet("devices", set).apply(); pokeService()
                refresh()
            }
            .setNeutralButton(tr("Any sound device")) { _, _ ->
                prefs().edit().putStringSet("devices", emptySet()).apply()
                refresh()
            }
            .setNegativeButton(tr("Cancel"), null).show()
    }

    private fun radioRow(d: BluetoothDevice, on: Boolean, connected: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(10), 0, dp(10))
        addView(View(this@MainActivity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (on) accent else Color.TRANSPARENT)
                setStroke(dp(2), if (on) accent else Color.DKGRAY)
            }
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(14) }
        })
        addView(label(d.name ?: d.address, 16f, if (on) Color.WHITE else Color.LTGRAY).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (connected) addView(label("connected", 12f, Color.GRAY))
        setOnClickListener {
            prefs().edit().putString("preferred", d.address).apply(); pokeService()
            refresh()
        }
    }

    private fun checkRow(d: BluetoothDevice, on: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(10), 0, dp(10))
        addView(TextView(this@MainActivity).apply {
            text = if (on) "\u2713" else ""
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(6).toFloat()
                setColor(if (on) accent else Color.TRANSPARENT)
                setStroke(dp(2), if (on) accent else Color.DKGRAY)
            }
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(14) }
        })
        addView(label(d.name ?: d.address, 16f, if (on) Color.WHITE else Color.LTGRAY))
        setOnClickListener {
            val set = Devices.selected(this@MainActivity).toMutableSet()
            val has = set.any { it.equals(d.address, true) }
            if (has) set.removeAll { it.equals(d.address, true) } else set.add(d.address)
            prefs().edit().putStringSet("devices", set).apply(); pokeService()
            refresh()
        }
    }

    private fun chip(name: String, excluded: Boolean, onClick: () -> Unit): TextView = TextView(this).apply {
        text = name
        textSize = 14f
        setTypeface(null, Typeface.BOLD)
        textDirection = View.TEXT_DIRECTION_LTR
        val red = Color.rgb(239, 68, 68)
        setTextColor(if (excluded) red else Color.GRAY)
        background = GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            setColor(Color.TRANSPARENT)
            setStroke(dp(2), if (excluded) red else Color.DKGRAY)
        }
        if (excluded) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        setPadding(dp(16), dp(10), dp(16), dp(10))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8); topMargin = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun toggleExcluded(address: String) {
        val ex = Devices.excludedRaw(this).toMutableSet()
        if (ex.any { it.equals(address, true) }) {
            ex.removeAll { it.equals(address, true) }
        } else {
            ex.add(address)
            // One state only: an excluded device is never chosen or preferred
            val chosen = (prefs().getStringSet("devices", emptySet()) ?: emptySet()).toMutableSet()
            chosen.removeAll { it.equals(address, true) }
            val e = prefs().edit().putStringSet("devices", chosen)
            if (prefs().getString("preferred", null).equals(address, true)) e.remove("preferred")
            e.apply()
        }
        prefs().edit().putStringSet("excluded", ex).apply()
        pokeService()
        refresh()
    }

    private fun rebuildExcl() {
        val list = bondedEverything()
        val ex = Devices.excluded(this)
        val sig = list.joinToString { it.address } + "|" + ex.sorted().joinToString()
        if (sig == exclSig) return
        exclSig = sig
        exclBox.removeAllViews()
        if (list.isEmpty()) { exclBox.visibility = View.GONE; return }
        exclBox.visibility = View.VISIBLE
        exclBox.addView(label("Leave out these devices", 14f, Color.GRAY).apply { setPadding(0, dp(24), 0, dp(4)) })
        val flow = FlowLayout(this)
        for (d in list) {
            val name = d.name ?: d.address
            flow.addView(chip(name, Devices.isExcluded(this, d.address)) { toggleExcluded(d.address) })
        }
        exclBox.addView(flow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun rebuildDevices() {
        val restricted = Devices.restricted(this)
        val list = bondedAudio().filter { !Devices.isExcluded(this, it.address) }
        val sel = Devices.selected(this)
        val sig = restricted.toString() + Devices.excluded(this).sorted().joinToString() + list.joinToString { it.address } + sel.sorted().joinToString()
        if (sig == devSig) return
        devSig = sig
        devBox.removeAllViews()
        if (!restricted) { devBox.visibility = View.GONE; return }
        devBox.visibility = View.VISIBLE
        devBox.setPadding(0, dp(12), 0, 0)
        if (list.isEmpty()) {
            devBox.addView(label("Pair your earphones in Bluetooth settings first.", 13f, Color.GRAY))
            return
        }
        list.forEach { d -> devBox.addView(checkRow(d, sel.any { it.equals(d.address, true) })) }
        if (list.none { d -> sel.any { it.equals(d.address, true) } })
            devBox.addView(label("Tick at least one", 13f, Color.GRAY).apply { setPadding(0, dp(4), 0, 0) })
    }

    private fun eligibleSorted(): List<BluetoothDevice> {
        val ticked = bondedAudio().filter { d -> Devices.selected(this).any { it.equals(d.address, true) } }
        val base = (if (!Devices.restricted(this)) bondedAudio() else ticked)
            .filter { !Devices.isExcluded(this, it.address) }
        val ord = Devices.order(this)
        return base.sortedBy { Devices.rank(ord, it.address) }
    }

    private fun moveDevice(list: List<BluetoothDevice>, from: Int, to: Int) {
        if (from == to || from !in list.indices || to !in list.indices) return
        val addrs = list.map { it.address }.toMutableList()
        val item = addrs.removeAt(from)
        addrs.add(to, item)
        prefs().edit().putString("order", addrs.joinToString(",")).apply()
        pokeService()
        multiSig = ""
        refresh()
    }

    private fun arrowButton(sym: String, enabled: Boolean, onClick: () -> Unit): TextView = TextView(this).apply {
        text = sym
        textSize = 16f
        gravity = Gravity.CENTER
        setTextColor(Color.LTGRAY)
        background = shape(Color.TRANSPARENT, dp(10), Color.DKGRAY)
        alpha = if (enabled) 1f else 0.3f
        layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginStart = dp(6) }
        if (enabled) setOnClickListener { onClick() }
    }

    private fun priorityRow(list: List<BluetoothDevice>, i: Int): View {
        val d = list[i]
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        val handle = TextView(this).apply {
            text = "\u2261"
            textSize = 26f
            setTextColor(Color.GRAY)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(6) }
            var startY = 0f
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        startY = e.rawY
                        v.parent.requestDisallowInterceptTouchEvent(true)
                        row.elevation = dp(8).toFloat()
                        row.setBackgroundColor(Color.rgb(38, 42, 49))
                        true
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        row.translationY = e.rawY - startY
                        true
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        val dy = e.rawY - startY
                        row.translationY = 0f
                        row.elevation = 0f
                        row.setBackgroundColor(Color.TRANSPARENT)
                        if (e.actionMasked == android.view.MotionEvent.ACTION_UP && row.height > 0) {
                            val to = (i + Math.round(dy / row.height)).coerceIn(0, list.size - 1)
                            moveDevice(list, i, to)
                        }
                        true
                    }
                    else -> true
                }
            }
        }
        row.addView(handle)
        row.addView(label("${i + 1}", 16f, accent, true).apply {
            layoutParams = LinearLayout.LayoutParams(dp(28), ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        row.addView(label(d.name ?: d.address, 16f, Color.WHITE).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(arrowButton("\u25B2", i > 0) { moveDevice(list, i, i - 1) })
        row.addView(arrowButton("\u25BC", i < list.size - 1) { moveDevice(list, i, i + 1) })
        return row
    }

    private fun rebuildMulti() {
        val list = eligibleSorted()
        val sig = list.joinToString { it.address }
        if (sig == multiSig) return
        multiSig = sig
        multiBox.removeAllViews()
        if (list.size < 2) { multiBox.visibility = View.GONE; return }
        multiBox.visibility = View.VISIBLE
        multiBox.addView(label("Earphone priority", 14f, Color.GRAY)
            .apply { setPadding(0, dp(24), 0, dp(8)) })
        val cardBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(card, dp(20))
            setPadding(dp(14), dp(6), dp(14), dp(6))
        }
        list.indices.forEach { cardBox.addView(priorityRow(list, it)) }
        multiBox.addView(cardBox)
        multiBox.addView(label("Drag the handle on the left up or down, or press the arrows on the right. " +
            "The first one that is connected is used.", 12f, Color.GRAY).apply { setPadding(0, dp(8), 0, 0) })
    }

    private fun refresh() {
        val m = Mode.get(this)
        styleSegs(modeSegs, modes.map { it.first }, m)
        styleSegs(posSegs, positions.map { it.first }, prefs().getString("pos", "bottom") ?: "bottom")
        styleSegs(delaySegs, delays.map { it.first }, prefs().getLong("stopDelay", 500).toString())
        info.text = tr(when (m) {
            Mode.OFF -> "EarMic is off."
            Mode.AUTO -> "Waiting. Your earphone mic is used only while an app is recording."
            else -> "Your earphone mic stays on while your earphones are connected. Music sounds like a call."
        })
        val warn = when {
            m == Mode.OFF -> null
            !Settings.canDrawOverlays(this) -> "The dot can't show: allow display over other apps."
            !hasBt() -> "Bluetooth permission is off: EarMic can't see your earphones."
            !getSystemService(NotificationManager::class.java).areNotificationsEnabled() ->
                "Notifications are off: the notification can't show."
            else -> null
        }
        if (warn == null) warnLine.visibility = View.GONE
        else { warnLine.text = tr(warn); warnLine.visibility = View.VISIBLE }
        styleSegs(devSegs, listOf("any", "chosen"), if (Devices.restricted(this)) "chosen" else "any")
        rebuildDevices()
        rebuildExcl()
        rebuildMulti()
        rebuildSetup()
    }

    override fun onResume() {
        super.onResume()
        try {
            // Once, when the overlay permission has just been turned on: restart so the dot gets created
            // Once, when a permission has just been turned back on: restart so everything comes back
            val nm = getSystemService(NotificationManager::class.java)
            val now = mapOf("overlayWas" to Settings.canDrawOverlays(this), "btWas" to hasBt(),
                "notifWas" to nm.areNotificationsEnabled())
            var regained = false
            for ((k, v) in now) {
                val was = prefs().getBoolean(k, false)
                if (v != was) {
                    prefs().edit().putBoolean(k, v).apply()
                    if (v) regained = true
                }
            }
            if (regained) restartService()
            if (Mode.get(this) != Mode.OFF && !MicService.running)
                startForegroundService(Intent(this, MicService::class.java))
        } catch (e: Exception) { Diag.add(this, "start on resume failed: $e") }
    }

    private fun describe(): String {
        val am = getSystemService(AudioManager::class.java)
        return "Version ${versionName()}\nAndroid: ${Build.VERSION.SDK_INT} (${Build.MANUFACTURER})\nMode: ${Mode.get(this)}\nService running: ${MicService.running}\n" +
            "Stop delay: ${prefs().getLong("stopDelay", 500)} ms\n" +
            "Vibration: ${Haptics.level(this)} (strength control: ${Haptics.hasAmplitude(this)})\n" +
            "Priority: ${Devices.order(this)}\n" +
            "Dot permission: ${Settings.canDrawOverlays(this)}\nBluetooth permission: ${hasBt()}\n" +
            "Earphone device types: ${Compat.routes(am).map { it.type }}\n" +
            "Route addresses: ${Compat.routes(am).map { "${it.type}:${it.address}:${it.productName}" }}\n" +
            "Excluded: ${Devices.excluded(this)}\n" +
            "Connected earphones: ${Devices.connected.map { "${it.name}:${it.address}" }}\n" +
            "Dot: ${MicService.badgeInfo}\nLast switch: ${MicService.lastEngage}\n\nLog:\n" + Diag.read(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        ui.removeCallbacksAndMessages(null)
    }
}
